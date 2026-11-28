package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ExecutionStatus {
    SUCCESS,
    FAILED,
    RESTORED
}

enum class FailedReasonCode {
    NONE,
    ACCESSIBILITY_OFF,
    BATTERY_RESTRICTED,
    OVERLAY_OFF,
    NOTIFICATION_ACCESS_OFF,
    WRITE_SETTINGS_OFF,
    DND_POLICY_OFF,
    VPN_BUTTON_NOT_FOUND
}

@Entity(tableName = "execution_logs")
data class ExecutionLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val workflowName: String,
    val actionType: String,
    val status: String = ExecutionStatus.SUCCESS.name,
    val detailMessage: String,
    val failedReasonCode: String = FailedReasonCode.NONE.name
)
