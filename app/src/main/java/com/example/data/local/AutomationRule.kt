package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class TriggerType(val key: String) {
    APP_OPEN_CLOSE("APP_OPEN_CLOSE"),
    WIFI_CONNECTED("WIFI_CONNECTED"),
    POWER_CONNECTED("POWER_CONNECTED"),
    SCHEDULED_TIME("SCHEDULED_TIME"),
    MANUAL_SHORTCUT("MANUAL_SHORTCUT");

    companion object {
        fun fromKey(key: String?): TriggerType =
            entries.firstOrNull { it.key == key } ?: APP_OPEN_CLOSE
    }
}

@Entity(tableName = "automation_rules")
data class AutomationRule(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val ruleName: String,
    val triggerType: String = TriggerType.APP_OPEN_CLOSE.key,
    val scheduledHour: Int = 22,
    val scheduledMinute: Int = 0,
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
    // Auto-Restore State & Contextual Floating Bubble & Flashlight
    val autoRestoreState: Boolean = true,
    val targetBrightnessPercent: Int? = null,
    val enableDndOnOpen: Boolean = false,
    val targetMediaVolumePercent: Int? = null,
    val toggleFlashlightOnOpen: Boolean = false,
    val showFloatingBubble: Boolean = false,
    val floatingQuickReplyText: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
