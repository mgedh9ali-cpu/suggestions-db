package com.example.domain.usecase

import android.content.Context
import com.example.automation.AppMonitorAccessibilityService
import com.example.automation.AutomationRuntimeState
import com.example.automation.FlashlightHelper
import com.example.automation.FloatingTriggerOverlayService
import com.example.automation.VpnAutomationExecutor
import com.example.automation.VpnDesiredState
import com.example.automation.VpnMonitorForegroundService
import com.example.data.local.ExecutionStatus
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AutomationRuleRepository
import com.example.data.repository.ExecutionLogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PanicModeResult(
    val disabledRulesCount: Int,
    val vpnDisconnectTriggered: Boolean,
    val logsCleared: Boolean
)

class PanicModeUseCase(
    private val context: Context,
    private val ruleRepository: AutomationRuleRepository,
    private val logRepository: ExecutionLogRepository,
    private val preferencesRepository: UserPreferencesRepository
) {
    suspend operator fun invoke(
        clearSensitiveLogs: Boolean = false,
        isArabic: Boolean = true
    ): PanicModeResult = withContext(Dispatchers.IO) {
        val currentRules = ruleRepository.getAllRulesSync()
        val enabledRules = currentRules.filter { it.isEnabled }

        // 1. Immediately pause Master Engine and disable all rules
        preferencesRepository.setMasterEnabled(false)
        ruleRepository.setAllRulesEnabled(false)
        VpnMonitorForegroundService.stop(context)
        FloatingTriggerOverlayService.hide(context)
        if (FlashlightHelper.isTorchOn()) {
            FlashlightHelper.setFlashlight(context, false)
        }

        // 2. If VPN transport is active and Accessibility is running, trigger disconnect on first VPN rule
        var disconnectDispatched = false
        val service = AppMonitorAccessibilityService.ServiceRef.current
        if (service != null && VpnAutomationExecutor.isVpnTransportActive(context)) {
            val vpnRule = enabledRules.firstOrNull { it.vpnAppPackage.isNotBlank() }
                ?: currentRules.firstOrNull { it.vpnAppPackage.isNotBlank() }
            if (vpnRule != null) {
                service.triggerManualExecution(vpnRule, VpnDesiredState.DISCONNECT)
                disconnectDispatched = true
            }
        }

        // 3. Clear sensitive logs if requested, or record the emergency stop audit entry
        if (clearSensitiveLogs) {
            logRepository.clearLogs()
        } else {
            logRepository.log(
                workflowName = if (isArabic) "وضع الطوارئ" else "Panic Mode",
                actionType = if (disconnectDispatched) "Emergency Stop + VPN Disconnect" else "Emergency Stop",
                status = ExecutionStatus.RESTORED,
                detailMessage = if (isArabic) {
                    "تم إيقاف المحرك وتعطيل ${enabledRules.size} قواعد فوراً."
                } else {
                    "Paused automation engine and disabled ${enabledRules.size} active rule(s)."
                }
            )
        }

        val summary = if (isArabic) {
            "وضع الطوارئ: تم إيقاف الأتمتة فوراً"
        } else {
            "Panic Mode: All automation paused"
        }
        preferencesRepository.setLastActionSummary(summary)
        AutomationRuntimeState.recordEvent(summary)

        PanicModeResult(
            disabledRulesCount = enabledRules.size,
            vpnDisconnectTriggered = disconnectDispatched,
            logsCleared = clearSensitiveLogs
        )
    }
}
