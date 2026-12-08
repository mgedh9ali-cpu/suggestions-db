package com.example.routines

import android.content.Context
import com.example.automation.AppMonitorAccessibilityService
import com.example.automation.AutomationRuntimeState
import com.example.automation.FlashlightHelper
import com.example.automation.StateSnapshotManager
import com.example.automation.VpnDesiredState
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AutomationRuleRepository
import com.example.data.repository.ExecutionLogRepository

/** Connects the routines engine to the VPN rules, preferences and runtime log of this app. */
class AppRoutineHost(private val context: Context) : RoutineHost {

    private val app = context.applicationContext

    override suspend fun isEngineEnabled(): Boolean =
        UserPreferencesRepository(app).isMasterEnabledSync()

    override suspend fun runVpnRule(ruleName: String, connect: Boolean): String {
        val db = AppDatabase.getInstance(app)
        val repo = AutomationRuleRepository(db.automationRuleDao())
        val rule = repo.getRuleByNameIgnoreCase(ruleName.trim())
            ?: repo.getAllRulesSync().firstOrNull { it.ruleName.contains(ruleName.trim(), ignoreCase = true) }
            ?: return "rule_not_found"

        if (connect) {
            val logRepo = ExecutionLogRepository(db.executionLogDao())
            StateSnapshotManager(app, logRepo).applyAndSnapshotForRule(rule)
        }
        if (rule.vpnAppPackage.isBlank()) return "no_vpn_app"
        val service = AppMonitorAccessibilityService.ServiceRef.current ?: return "needs_accessibility"
        service.triggerManualExecution(rule, if (connect) VpnDesiredState.CONNECT else VpnDesiredState.DISCONNECT)
        return "ok"
    }

    override suspend fun protectedPackages(): Set<String> {
        val repo = AutomationRuleRepository(AppDatabase.getInstance(app).automationRuleDao())
        val result = HashSet<String>()
        for (rule in repo.getAllRulesSync()) {
            if (rule.vpnAppPackage.isNotBlank()) result += rule.vpnAppPackage
            result.addAll(rule.targetAppPackages)
        }
        return result
    }

    override fun setFlashlight(mode: Int): Boolean {
        val enable = when (mode) {
            0 -> false
            1 -> true
            else -> !FlashlightHelper.isTorchOn()
        }
        return FlashlightHelper.setFlashlight(app, enable)
    }

    override fun log(message: String) {
        AutomationRuntimeState.recordEvent(message)
    }
}
