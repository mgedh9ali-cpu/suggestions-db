package com.example.data.repository

import com.example.data.local.ExecutionLogDao
import com.example.data.local.ExecutionLogEntity
import com.example.data.local.ExecutionStatus
import com.example.data.local.FailedReasonCode
import com.example.data.local.NotificationRuleDao
import com.example.data.local.NotificationRuleEntity
import kotlinx.coroutines.flow.Flow

class ExecutionLogRepository(private val dao: ExecutionLogDao) {
    val recentLogs: Flow<List<ExecutionLogEntity>> = dao.observeRecentLogs()
    fun observeReportLogs(): Flow<List<ExecutionLogEntity>> = dao.observeRetainedLogs()

    suspend fun log(
        workflowName: String,
        actionType: String,
        status: ExecutionStatus,
        detailMessage: String,
        failedReasonCode: FailedReasonCode = FailedReasonCode.NONE
    ) {
        dao.insertAndPrune(
            ExecutionLogEntity(
                workflowName = workflowName,
                actionType = actionType,
                status = status.name,
                detailMessage = detailMessage,
                failedReasonCode = failedReasonCode.name
            )
        )
    }

    suspend fun clearLogs() = dao.clearAllLogs()
}

class NotificationRuleRepository(private val dao: NotificationRuleDao) {
    val allRules: Flow<List<NotificationRuleEntity>> = dao.observeAllNotificationRules()

    suspend fun getEnabledRulesSync(): List<NotificationRuleEntity> =
        dao.getEnabledNotificationRulesSync()

    suspend fun saveRule(rule: NotificationRuleEntity): Long {
        return if (rule.id == 0L) dao.insertRule(rule)
        else {
            dao.updateRule(rule)
            rule.id
        }
    }

    suspend fun deleteRule(rule: NotificationRuleEntity) = dao.deleteRule(rule)

    suspend fun setRuleEnabled(id: Long, enabled: Boolean) = dao.setRuleEnabled(id, enabled)
}
