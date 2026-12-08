package com.example.automation

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.example.MainActivity
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AutomationRuleRepository
import com.example.data.repository.ExecutionLogRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Handles Gemini App Actions and deep links:
 * vpnflow://rule?rule_name=<n>&action=enable|disable|toggle|connect|disconnect[&token=<secret>]
 *
 * Low-impact commands that carry the per-install token run right away. All other commands ask the user to
 * confirm first, and the dialog displays the reported source, so a malicious link cannot
 * silently change automation state.
 */
class CommandReceiverActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var dialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val data = intent?.data
        val ruleName = (data?.getQueryParameter("rule_name")
            ?: intent?.getStringExtra("rule_name")
            ?: "").take(MAX_FIELD_LENGTH)
        val action = (data?.getQueryParameter("action")
            ?: intent?.getStringExtra("action")
            ?: "").lowercase(Locale.ROOT)
        val token = data?.getQueryParameter("token") ?: intent?.getStringExtra("token")
        val openUi = intent?.getBooleanExtra("open_ui", false) == true
        if (ruleName.isBlank() || action !in setOf("enable", "disable", "toggle", "connect", "run", "disconnect") ||
            (ruleName.equals("all", ignoreCase = true) && action !in setOf("enable", "disable", "toggle"))) {
            finish()
            return
        }


        if (!ExternalCommandGuard.isHighImpact(ruleName, action) && ExternalCommandGuard.isTokenValid(this, token)) {
            runCommand(ruleName, action, openUi)
        } else {
            askBeforeRunning(ruleName, action, openUi)
        }
    }

    private fun askBeforeRunning(ruleName: String, action: String, openUi: Boolean) {
        val arabic = Locale.getDefault().language == "ar"
        val caller = referrer?.host?.takeIf { it.isNotBlank() }
            ?: if (arabic) "مصدر غير معروف" else "an unknown source"
        val target = when {
            ruleName.isBlank() || ruleName.equals("all", ignoreCase = true) ->
                if (arabic) "كل القواعد" else "all rules"
            else -> "\"$ruleName\""
        }
        val highImpact = ExternalCommandGuard.isHighImpact(ruleName, action)

        val title = if (arabic) "طلب تشغيل من تطبيق آخر" else "Another app wants to run a command"
        val message = if (arabic) {
            "المصدر: $caller\nالأمر: $action\nالهدف: $target" +
                if (highImpact) "\n\nهذا الأمر يؤثر على أكثر من قاعدة أو ينفذ إجراءً على الجهاز." else ""
        } else {
            "From: $caller\nCommand: $action\nTarget: $target" +
                if (highImpact) "\n\nThis command affects several rules or acts on the device." else ""
        }

        val built = AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setCancelable(true)
            .setPositiveButton(if (arabic) "السماح مرة واحدة" else "Allow once") { _, _ ->
                runCommand(ruleName, action, openUi)
            }
            .setNegativeButton(if (arabic) "رفض" else "Deny") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .create()
        dialog = built
        built.show()
        // Ignore taps while another window is drawn over the dialog (tapjacking protection).
        built.window?.decorView?.filterTouchesWhenObscured = true
        built.getButton(AlertDialog.BUTTON_POSITIVE)?.filterTouchesWhenObscured = true
    }

    private fun runCommand(ruleName: String, action: String, openUi: Boolean) {
        scope.launch {
            val db = AppDatabase.getInstance(applicationContext)
            val repo = AutomationRuleRepository(db.automationRuleDao())
            val prefs = UserPreferencesRepository(applicationContext)

            val message: String = if (ruleName.equals("all", ignoreCase = true)) {
                val all = repo.getAllRulesSync()
                when (action) {
                    "enable" -> {
                        repo.setAllRulesEnabled(true)
                        prefs.setMasterEnabled(true)
                        "Enabled all ${all.size} automation rules"
                    }
                    "disable" -> {
                        repo.setAllRulesEnabled(false)
                        "Disabled all automation rules"
                    }
                    else -> {
                        val currentMaster = prefs.isMasterEnabledSync()
                        prefs.setMasterEnabled(!currentMaster)
                        if (!currentMaster) "Automation Engine Enabled" else "Automation Engine Paused"
                    }
                }
            } else {
                val matched = repo.getRuleByNameIgnoreCase(ruleName.trim())


                if (matched == null) {
                    "Rule '$ruleName' not found"
                } else {
                    when (action) {
                        "enable" -> {
                            repo.setRuleEnabled(matched.id, true)
                            prefs.setMasterEnabled(true)
                            "Enabled rule: ${matched.ruleName}"
                        }
                        "disable" -> {
                            repo.setRuleEnabled(matched.id, false)
                            "Disabled rule: ${matched.ruleName}"
                        }
                        "connect", "run" -> {
                            repo.setRuleEnabled(matched.id, true)
                            val logRepo = ExecutionLogRepository(db.executionLogDao())
                            val snapshotMgr = StateSnapshotManager(applicationContext, logRepo)
                            snapshotMgr.applyAndSnapshotForRule(matched)
                            if (matched.toggleFlashlightOnOpen) {
                                FlashlightHelper.setFlashlight(applicationContext, !FlashlightHelper.isTorchOn())
                            }
                            if (matched.vpnAppPackage.isNotBlank()) {
                                val service = AppMonitorAccessibilityService.ServiceRef.current
                                if (service != null) {
                                    service.triggerManualExecution(matched, VpnDesiredState.CONNECT)
                                    "Triggered ${matched.ruleName}"
                                } else {
                                    "Enable Accessibility Service to auto-connect ${matched.ruleName}"
                                }
                            } else {
                                "Executed shortcut: ${matched.ruleName}"
                            }
                        }
                        "disconnect" -> {
                            if (matched.toggleFlashlightOnOpen && FlashlightHelper.isTorchOn()) {
                                FlashlightHelper.setFlashlight(applicationContext, false)
                            }
                            if (matched.vpnAppPackage.isNotBlank()) {
                                val service = AppMonitorAccessibilityService.ServiceRef.current
                                if (service != null) {
                                    service.triggerManualExecution(matched, VpnDesiredState.DISCONNECT)
                                    "Triggered VPN disconnect for ${matched.ruleName}"
                                } else {
                                    "Enable Accessibility Service to auto-disconnect ${matched.ruleName}"
                                }
                            } else {
                                "Stopped shortcut: ${matched.ruleName}"
                            }
                        }
                        else -> {
                            val newState = !matched.isEnabled
                            repo.setRuleEnabled(matched.id, newState)
                            if (newState) "Enabled rule: ${matched.ruleName}"
                            else "Disabled rule: ${matched.ruleName}"
                        }
                    }
                }
            }

            prefs.setLastActionSummary(message)
            AutomationRuntimeState.recordEvent(message)

            withContext(Dispatchers.Main) {
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
                if (openUi) {
                    startActivity(Intent(this@CommandReceiverActivity, MainActivity::class.java))
                }
                finish()
            }
        }
    }

    override fun onDestroy() {
        dialog?.dismiss()
        dialog = null
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val MAX_FIELD_LENGTH = 120
    }
}
