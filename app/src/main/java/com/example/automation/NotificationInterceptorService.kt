package com.example.automation

import android.app.Notification
import android.app.RemoteInput
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.widget.Toast
import com.example.ai.AiAutomationRepository
import com.example.data.local.AppDatabase
import com.example.data.local.ExecutionStatus
import com.example.data.local.NotificationRuleEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ExecutionLogRepository
import com.example.data.repository.NotificationRuleRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class NotificationInterceptorService : NotificationListenerService() {

    companion object {
        private const val TAG = "NotificationInterceptor"
        private val OTP_CONTEXT_HINTS = listOf(
            "otp", "code", "verification", "verify", "pin", "رمز", "التحقق", "كود", "تفعيل"
        )
        private val DEFAULT_OTP_REGEX = Regex("\\b(\\d{4,8})\\b")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var notificationRuleRepo: NotificationRuleRepository
    private lateinit var logRepo: ExecutionLogRepository
    private lateinit var prefsRepo: UserPreferencesRepository
    private val aiRepository = AiAutomationRepository()

    // Prevent reply loops on our own replies or rapid duplicate notifications
    private val recentlyProcessedKeys = ConcurrentHashMap<String, Long>()

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.getInstance(applicationContext)
        notificationRuleRepo = NotificationRuleRepository(db.notificationRuleDao())
        logRepo = ExecutionLogRepository(db.executionLogDao())
        prefsRepo = UserPreferencesRepository(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || pkg == "android" || pkg == "com.android.systemui") return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val fullBody = listOf(title, bigText.ifBlank { text }).filter { it.isNotBlank() }.joinToString(": ")
        if (fullBody.isBlank()) return

        val dedupKey = "${sbn.key}_${fullBody.hashCode()}"
        val now = System.currentTimeMillis()
        val prevTime = recentlyProcessedKeys[dedupKey]
        if (prevTime != null && now - prevTime < 5_000L) return
        recentlyProcessedKeys[dedupKey] = now

        scope.launch {
            if (!prefsRepo.isMasterEnabledSync()) return@launch
            val rules = notificationRuleRepo.getEnabledRulesSync()
            if (rules.isEmpty()) return@launch

            for (rule in rules) {
                if (!matchesSourceApp(rule, pkg)) continue
                if (!matchesKeywordOrRegex(rule, fullBody)) continue

                if (rule.extractOtpToClipboard) {
                    handleOtpExtraction(rule, fullBody)
                }
                if (rule.autoReplyEnabled) {
                    handleAutoReply(rule, notification, title, text.ifBlank { bigText })
                }
            }
        }
    }

    private fun matchesSourceApp(rule: NotificationRuleEntity, pkg: String): Boolean {
        val target = rule.sourceAppPackage.trim()
        return target == "*" || target.isEmpty() || pkg.equals(target, ignoreCase = true)
    }

    private fun matchesKeywordOrRegex(rule: NotificationRuleEntity, content: String): Boolean {
        val pattern = rule.keywordOrRegex.trim()
        if (pattern.isEmpty()) return true
        return runCatching {
            Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(content)
        }.getOrElse {
            content.contains(pattern, ignoreCase = true)
        }
    }

    private suspend fun handleOtpExtraction(rule: NotificationRuleEntity, content: String) {
        val hasOtpHint = OTP_CONTEXT_HINTS.any { content.contains(it, ignoreCase = true) }
        val customRegex = rule.keywordOrRegex.trim().takeIf { it.isNotEmpty() }
        val code = if (customRegex != null) {
            runCatching {
                Regex(customRegex).find(content)?.groupValues?.lastOrNull()
            }.getOrNull() ?: if (hasOtpHint) DEFAULT_OTP_REGEX.find(content)?.groupValues?.getOrNull(1) else null
        } else if (hasOtpHint) {
            DEFAULT_OTP_REGEX.find(content)?.groupValues?.getOrNull(1)
        } else {
            null
        } ?: return

        Handler(Looper.getMainLooper()).post {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("OTP Code", code))
            Toast.makeText(applicationContext, "OTP copied: $code", Toast.LENGTH_SHORT).show()
        }

        logRepo.log(
            workflowName = rule.ruleName,
            actionType = "OTP Extracted ($code)",
            status = ExecutionStatus.SUCCESS,
            detailMessage = "Copied verification code $code to clipboard."
        )
        AutomationRuntimeState.recordEvent("OTP Copied: $code")
    }

    private suspend fun handleAutoReply(
        rule: NotificationRuleEntity,
        notification: Notification,
        sender: String,
        messageText: String
    ) {
        val actions = notification.actions ?: return
        var replyAction: Notification.Action? = null
        var remoteInput: RemoteInput? = null

        for (action in actions) {
            val inputs = action.remoteInputs ?: continue
            if (inputs.isNotEmpty()) {
                replyAction = action
                remoteInput = inputs.first()
                break
            }
        }
        if (replyAction == null || remoteInput == null) return

        val replyBody = if (rule.useGeminiSmartReply) {
            aiRepository.generateSmartNotificationReply(
                senderName = sender,
                incomingMessage = messageText,
                fallbackTemplate = rule.staticReplyTemplate.ifBlank { "I'm busy right now, will reply soon." }
            )
        } else {
            rule.staticReplyTemplate.ifBlank { "I'm currently unavailable." }
        }

        try {
            val fillInIntent = Intent()
            val results = Bundle().apply {
                putCharSequence(remoteInput.resultKey, replyBody)
            }
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), fillInIntent, results)
            replyAction.actionIntent.send(this, 0, fillInIntent)

            logRepo.log(
                workflowName = rule.ruleName,
                actionType = "Auto-Reply to $sender",
                status = ExecutionStatus.SUCCESS,
                detailMessage = "Replied: \"$replyBody\""
            )
            AutomationRuntimeState.recordEvent("Replied to $sender")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send RemoteInput reply", e)
            logRepo.log(
                workflowName = rule.ruleName,
                actionType = "Auto-Reply Failed",
                status = ExecutionStatus.FAILED,
                detailMessage = e.localizedMessage ?: "Unable to dispatch RemoteInput reply."
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
