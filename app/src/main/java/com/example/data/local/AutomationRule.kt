package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "automation_rules")
data class AutomationRule(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val ruleName: String,
    val targetAppPackages: List<String>,
    val vpnAppPackage: String,
    val vpnAppLabel: String,
    val connectOnOpen: Boolean = true,
    val disconnectOnClose: Boolean = true,
    val autoReturnToTarget: Boolean = true,
    val isEnabled: Boolean = true,
    val delayMs: Long = 1500L,
    val strategy: VpnExecutionStrategy = VpnExecutionStrategy.SMART_UI_CLICK,
    val recordedTapX: Float? = null,
    val recordedTapY: Float? = null,
    val wireGuardTunnelName: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
