package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.automation.AppMonitorAccessibilityService
import com.example.automation.AutomationRuntimeState
import com.example.automation.DeviceHealthStatus
import com.example.automation.EngineStatusSnapshot
import com.example.automation.OemCompatibilityManager
import com.example.automation.VpnDesiredState
import com.example.automation.VpnMonitorForegroundService
import com.example.data.apps.InstalledAppInfo
import com.example.data.apps.InstalledAppsProvider
import com.example.data.local.AppDatabase
import com.example.data.local.AutomationRule
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AutomationRuleRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    val ruleRepository = AutomationRuleRepository(db.automationRuleDao())
    val preferencesRepository = UserPreferencesRepository(application)
    private val appsProvider = InstalledAppsProvider(application)
    val oemManager = OemCompatibilityManager(application)

    val rules: StateFlow<List<AutomationRule>> = ruleRepository.allRules
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserPreferences()
        )

    val engineStatus: StateFlow<EngineStatusSnapshot> = AutomationRuntimeState.status

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    private val _deviceHealth = MutableStateFlow(oemManager.inspectDeviceHealth())
    val deviceHealth: StateFlow<DeviceHealthStatus> = _deviceHealth.asStateFlow()

    init {
        refreshInstalledApps()
        refreshDeviceHealth()
        syncForegroundService()
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _isLoadingApps.value = true
            _installedApps.value = appsProvider.loadLaunchableApps()
            _isLoadingApps.value = false
        }
    }

    fun refreshDeviceHealth() {
        _deviceHealth.value = oemManager.inspectDeviceHealth()
    }

    fun syncForegroundService() {
        viewModelScope.launch {
            val master = preferencesRepository.isMasterEnabledSync()
            if (master) {
                VpnMonitorForegroundService.start(getApplication())
            }
        }
    }

    fun toggleMasterAutomation(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setMasterEnabled(enabled)
            if (enabled) {
                VpnMonitorForegroundService.start(getApplication())
            } else {
                VpnMonitorForegroundService.stop(getApplication())
            }
        }
    }

    fun toggleLanguage() {
        viewModelScope.launch {
            val current = preferences.value.isArabic
            preferencesRepository.setIsArabic(!current)
        }
    }

    fun toggleRuleEnabled(rule: AutomationRule, enabled: Boolean) {
        viewModelScope.launch {
            ruleRepository.setRuleEnabled(rule.id, enabled)
        }
    }

    fun saveRule(rule: AutomationRule, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            ruleRepository.saveRule(rule)
            onSaved()
        }
    }

    fun deleteRule(rule: AutomationRule) {
        viewModelScope.launch {
            ruleRepository.deleteRule(rule)
        }
    }

    suspend fun getRuleById(id: Long): AutomationRule? = ruleRepository.getRuleById(id)

    fun testRuleExecution(rule: AutomationRule, desiredState: VpnDesiredState, onUnavailable: () -> Unit) {
        val service = AppMonitorAccessibilityService.ServiceRef.current
        if (service == null) {
            onUnavailable()
            return
        }
        viewModelScope.launch {
            service.triggerManualExecution(rule, desiredState)
        }
    }

    fun resolveAppLabel(pkg: String): String {
        return _installedApps.value.firstOrNull { it.packageName == pkg }?.label
            ?: appsProvider.getAppLabel(pkg)
    }
}
