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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Handles Gemini App Actions and Deep Links:
 * vpnflow://rule?rule_name=<name>&action=enable|disable|toggle|connect|disconnect
 */
class CommandReceiverActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val data = intent?.data
        val ruleName = data?.getQueryParameter("rule_name")
            ?: intent?.getStringExtra("rule_name")
            ?: ""
        val action = (data?.getQueryParameter("action")
            ?: intent?.getStringExtra("action")
            ?: "").lowercase()

        if (ruleName.isBlank() || action !in setOf("enable", "disable", "toggle", "connect", "run", "disconnect")) {
            finish()
            return
        }
        // Every external invocation requires a visible user confirmation.
        AlertDialog.Builder(this)
            .setTitle("تأكيد تشغيل الاختصار / Confirm shortcut")
            .setMessage("${ruleName.take(100)} — $action")
            .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .setPositiveButton(android.R.string.ok) { _, _ -> execute(ruleName, action) }
            .show()
    }

    private fun execute(ruleName: String, action: String) {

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
                if (intent?.getBooleanExtra("open_ui", false) == true) {
                    startActivity(Intent(this@CommandReceiverActivity, MainActivity::class.java))
                }
                finish()
            }
        }
    }
}
