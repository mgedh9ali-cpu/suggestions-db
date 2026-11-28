package com.example.automation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class EngineStatusSnapshot(
    val isAccessibilityConnected: Boolean = false,
    val isForegroundServiceRunning: Boolean = false,
    val currentForegroundPackage: String = "",
    val activeVpnRuleId: Long? = null,
    val activeVpnPackage: String? = null,
    val lastEventMessage: String = "",
    val isExecutingVpnAction: Boolean = false
)

object AutomationRuntimeState {
    private val _status = MutableStateFlow(EngineStatusSnapshot())
    val status: StateFlow<EngineStatusSnapshot> = _status.asStateFlow()

    fun setAccessibilityConnected(connected: Boolean) {
        _status.update { it.copy(isAccessibilityConnected = connected) }
    }

    fun setForegroundServiceRunning(running: Boolean) {
        _status.update { it.copy(isForegroundServiceRunning = running) }
    }

    fun updateForegroundPackage(pkg: String) {
        _status.update { it.copy(currentForegroundPackage = pkg) }
    }

    fun setActiveVpnRule(ruleId: Long?, vpnPackage: String?) {
        _status.update {
            it.copy(activeVpnRuleId = ruleId, activeVpnPackage = vpnPackage)
        }
    }

    fun setExecutingVpnAction(executing: Boolean) {
        _status.update { it.copy(isExecutingVpnAction = executing) }
    }

    fun recordEvent(message: String) {
        _status.update { it.copy(lastEventMessage = message) }
    }
}
