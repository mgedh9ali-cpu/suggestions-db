package com.example.automation

import android.content.Context
import com.example.data.local.AutomationRule
import com.example.data.local.ExecutionStatus
import com.example.data.local.FailedReasonCode
import com.example.data.repository.ExecutionLogRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoutineRunner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val snapshots: StateSnapshotManager,
    private val logs: ExecutionLogRepository
) {
    private val lock = Mutex()

    fun hasSnapshot(ruleId: Long): Boolean = snapshots.hasSnapshot(ruleId)

    suspend fun run(
        rule: AutomationRule,
        desiredState: VpnDesiredState,
        source: String,
        automatic: Boolean = false,
        isCurrent: () -> Boolean = { true }
    ): Boolean = lock.withLock {
        if (!isCurrent()) return@withLock false
        val starting = desiredState == VpnDesiredState.CONNECT
        val hasSettings = rule.targetBrightnessPercent != null ||
            rule.targetMediaVolumePercent != null || rule.enableDndOnOpen
        var success = true
        if (starting && hasSettings) {
            success = snapshots.applyAndSnapshotForRule(
                if (automatic) rule.copy(autoRestoreState = false) else rule
            )
        }
        val restoring = !starting && snapshots.hasSnapshot(rule.id)
        if (restoring) success = snapshots.restoreSnapshotIfPresent(rule.id) && success
        if (rule.toggleFlashlightOnOpen) {
            success = FlashlightHelper.setFlashlight(context, starting) && success
        }
        val wantsVpn = rule.vpnAppPackage.isNotBlank() && (!automatic || rule.connectOnOpen)
        val needsAccessibility = wantsVpn && AppMonitorAccessibilityService.ServiceRef.current == null
        if (wantsVpn) {
            val service = AppMonitorAccessibilityService.ServiceRef.current
            success = (service?.triggerManualExecution(rule, desiredState) == true) && success
        }
        val hasActions = wantsVpn || rule.toggleFlashlightOnOpen || restoring || (starting && hasSettings)
        logs.log(
            workflowName = rule.ruleName,
            actionType = source,
            status = if (success && hasActions) ExecutionStatus.SUCCESS else ExecutionStatus.FAILED,
            detailMessage = when {
                !hasActions -> "No action configured for this trigger."
                needsAccessibility -> "Accessibility service is required for the VPN action."
                !success -> "One or more actions failed. See the action log for details."
                else -> "Routine actions completed."
            },
            failedReasonCode = if (needsAccessibility) FailedReasonCode.ACCESSIBILITY_OFF else FailedReasonCode.NONE
        )
        success && hasActions
    }
}
