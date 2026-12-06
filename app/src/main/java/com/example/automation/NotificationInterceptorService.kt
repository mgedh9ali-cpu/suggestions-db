package com.example.automation

import android.app.Notification
import android.app.RemoteInput
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.ai.AiAutomationRepository
import com.google.re2j.Pattern
import com.google.re2j.PatternSyntaxException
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull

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
    private val workSlots = Semaphore(4)

    // Prevent reply loops on our own replies or rapid duplicate notifications
    private val recentlyProcessedKeys = object : LinkedHashMap<String, Long>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > 256
    }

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
        val fullBody = listOf(title, bigText.ifBlank { text }).filter { it.isNotBlank() }.joinToString(": ").take(4096)
        if (fullBody.isBlank()) return

        val dedupKey = "${sbn.key}_${fullBody.hashCode()}"
        val now = SystemClock.elapsedRealtime()
        val prevTime = recentlyProcessedKeys[dedupKey]
        if (prevTime != null && now - prevTime < 5_000L) return
        if (!workSlots.tryAcquire()) return
        recentlyProcessedKeys[dedupKey] = now

        scope.launch {
            try {
                if (!prefsRepo.isMasterEnabledSync()) return@launch
                val rules = notificationRuleRepo.getEnabledRulesSync()
                val sensitive = isSensitiveNotification(fullBody)
                var copiedOtp = false
                for (rule in rules) {
                    if (!matchesSourceApp(rule, pkg)) continue
                    val expression = rule.keywordOrRegex.trim()
                    val match = matchExpression(expression, fullBody)
                    if (expression.isNotEmpty() && match == null) continue
                    if (rule.extractOtpToClipboard && sensitive && !copiedOtp) {
                        copiedOtp = handleOtpExtraction(fullBody, match)
                    }
                    if (rule.autoReplyEnabled && !sensitive && handleAutoReply(
                            rule, sbn, title.take(256), bigText.ifBlank { text }.take(4096)
                        )) break
                }
            } finally {
                workSlots.release()
            }
        }
    }

    private fun matchesSourceApp(rule: NotificationRuleEntity, pkg: String): Boolean {
        val target = rule.sourceAppPackage.trim()
        return target == "*" || target.isEmpty() || pkg.equals(target, ignoreCase = true)
    }

    private fun matchExpression(expression: String, content: String): String? {
        if (expression.isEmpty()) return null
        if (expression.length > 512) return expression.takeIf { content.contains(it, ignoreCase = true) }
        return try {
            val matcher = Pattern.compile(expression, Pattern.CASE_INSENSITIVE).matcher(content)
            if (matcher.find()) matcher.group(matcher.groupCount()).orEmpty() else null
        } catch (_: PatternSyntaxException) {
            expression.takeIf { content.contains(it, ignoreCase = true) }
        }
    }

    private fun isSensitiveNotification(content: String): Boolean =
        OTP_CONTEXT_HINTS.any { content.contains(it, ignoreCase = true) } &&
            DEFAULT_OTP_REGEX.containsMatchIn(content)

    private fun handleOtpExtraction(content: String, match: String?): Boolean {
        val code = match?.takeIf(DEFAULT_OTP_REGEX::matches)
            ?: DEFAULT_OTP_REGEX.find(content)?.groupValues?.getOrNull(1)
            ?: return false

        Handler(Looper.getMainLooper()).post {
            val clipboard = getSystemService(ClipboardManager::class.java) ?: return@post
            val clip = ClipData.newPlainText("Verification code", code)
            clip.description.extras = PersistableBundle().apply {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
            runCatching { clipboard.setPrimaryClip(clip) }
        }
        return true
    }

    private suspend fun handleAutoReply(
        rule: NotificationRuleEntity,
        posted: StatusBarNotification,
        sender: String,
        messageText: String
    ): Boolean {
        if (rule.useGeminiSmartReply && rule.sourceAppPackage.trim() in setOf("", "*")) return false
        val actions = posted.notification.actions ?: return false
        val reply = actions.firstNotNullOfOrNull { action ->
            val intent = action.actionIntent ?: return@firstNotNullOfOrNull null
            if (intent.creatorPackage != posted.packageName) return@firstNotNullOfOrNull null
            if (Build.VERSION.SDK_INT >= 28 &&
                action.semanticAction !in setOf(Notification.Action.SEMANTIC_ACTION_NONE, Notification.Action.SEMANTIC_ACTION_REPLY)
            ) return@firstNotNullOfOrNull null
            val input = action.remoteInputs?.firstOrNull { it.allowFreeFormInput } ?: return@firstNotNullOfOrNull null
            intent to input
        } ?: return false

        val fallback = rule.staticReplyTemplate.ifBlank { "I'm currently unavailable." }
        val replyBody = if (rule.useGeminiSmartReply) {
            withTimeoutOrNull(15_000L) {
                aiRepository.generateSmartNotificationReply(sender, messageText, fallback)
            } ?: fallback
        } else fallback

        if (!prefsRepo.isMasterEnabledSync() || notificationRuleRepo.getEnabledRulesSync().none { it == rule }) return false
        val (replyIntent, remoteInput) = reply
        try {
            val fillInIntent = Intent()
            val results = Bundle().apply {
                putCharSequence(remoteInput.resultKey, replyBody)
            }
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), fillInIntent, results)
            replyIntent.send(this, 0, fillInIntent)

            logRepo.log(
                workflowName = rule.ruleName,
                actionType = "Notification Auto-Reply",
                status = ExecutionStatus.SUCCESS,
                detailMessage = "Reply sent."
            )
            AutomationRuntimeState.recordEvent("Notification reply sent")
        } catch (e: android.app.PendingIntent.CanceledException) {
            Log.w(TAG, "Notification reply is no longer available", e)
            logRepo.log(
                workflowName = rule.ruleName,
                actionType = "Auto-Reply Failed",
                status = ExecutionStatus.FAILED,
                detailMessage = "The notification reply is no longer available."
            )
        }
        return true
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
