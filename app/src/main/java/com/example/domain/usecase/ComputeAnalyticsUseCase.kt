package com.example.domain.usecase

import com.example.data.local.AutomationRule
import com.example.data.local.ExecutionLogEntity
import com.example.data.local.ExecutionStatus

data class TopWorkflowStat(
    val workflowName: String,
    val runCount: Int
)

data class VpnFlowAnalyticsSummary(
    val totalRules: Int = 0,
    val activeRules: Int = 0,
    val pausedRules: Int = 0,
    val autoRestoreRules: Int = 0,
    val totalRuns7d: Int = 0,
    val successCount7d: Int = 0,
    val restoredCount7d: Int = 0,
    val failedCount7d: Int = 0,
    val successRatePercent: Int = 100,
    val topWorkflows: List<TopWorkflowStat> = emptyList()
)

class ComputeAnalyticsUseCase {
    companion object {
        private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
    }

    operator fun invoke(
        rules: List<AutomationRule>,
        logs: List<ExecutionLogEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): VpnFlowAnalyticsSummary {
        val cutoff = nowMs - SEVEN_DAYS_MS
        val recentLogs = logs.filter { it.timestamp >= cutoff }

        var successCount = 0
        var restoredCount = 0
        var failedCount = 0
        val countsByWorkflow = linkedMapOf<String, Int>()

        for (log in recentLogs) {
            when (log.status) {
                ExecutionStatus.SUCCESS.name -> successCount++
                ExecutionStatus.RESTORED.name -> restoredCount++
                ExecutionStatus.FAILED.name -> failedCount++
            }
            val name = log.workflowName.trim()
            if (name.isNotEmpty()) {
                countsByWorkflow[name] = (countsByWorkflow[name] ?: 0) + 1
            }
        }

        val totalRuns = recentLogs.size
        val positiveRuns = successCount + restoredCount
        val successRate = if (totalRuns == 0) {
            100
        } else {
            ((positiveRuns.toDouble() / totalRuns.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        }

        val topWorkflows = countsByWorkflow.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { TopWorkflowStat(it.key, it.value) }

        val activeCount = rules.count { it.isEnabled }
        val autoRestoreCount = rules.count { it.autoRestoreState }

        return VpnFlowAnalyticsSummary(
            totalRules = rules.size,
            activeRules = activeCount,
            pausedRules = (rules.size - activeCount).coerceAtLeast(0),
            autoRestoreRules = autoRestoreCount,
            totalRuns7d = totalRuns,
            successCount7d = successCount,
            restoredCount7d = restoredCount,
            failedCount7d = failedCount,
            successRatePercent = successRate,
            topWorkflows = topWorkflows
        )
    }
}
