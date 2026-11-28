package com.example.domain.usecase

import com.example.data.local.AutomationRule
import com.example.data.local.ExecutionLogEntity
import com.example.data.local.ExecutionStatus

enum class RuleFilterCategory {
    ALL,
    ACTIVE,
    PAUSED,
    VPN_ONLY,
    AUTO_RESTORE
}

enum class LogFilterCategory {
    ALL,
    SUCCESS,
    RESTORED,
    FAILED
}

fun filterAutomationRules(
    rules: List<AutomationRule>,
    category: RuleFilterCategory
): List<AutomationRule> {
    return when (category) {
        RuleFilterCategory.ALL -> rules
        RuleFilterCategory.ACTIVE -> rules.filter { it.isEnabled }
        RuleFilterCategory.PAUSED -> rules.filter { !it.isEnabled }
        RuleFilterCategory.VPN_ONLY -> rules.filter { it.vpnAppPackage.isNotBlank() }
        RuleFilterCategory.AUTO_RESTORE -> rules.filter {
            it.autoRestoreState && (
                it.targetBrightnessPercent != null ||
                    it.enableDndOnOpen ||
                    it.targetMediaVolumePercent != null ||
                    it.toggleFlashlightOnOpen
                )
        }
    }
}

fun filterExecutionLogs(
    logs: List<ExecutionLogEntity>,
    category: LogFilterCategory
): List<ExecutionLogEntity> {
    return when (category) {
        LogFilterCategory.ALL -> logs
        LogFilterCategory.SUCCESS -> logs.filter { it.status == ExecutionStatus.SUCCESS.name }
        LogFilterCategory.RESTORED -> logs.filter { it.status == ExecutionStatus.RESTORED.name }
        LogFilterCategory.FAILED -> logs.filter { it.status == ExecutionStatus.FAILED.name }
    }
}
