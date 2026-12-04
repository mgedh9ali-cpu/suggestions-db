package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAutomationRepository
import com.example.ai.AudioRecorderHelper
import com.example.ai.VoiceCommandIntentType
import com.example.ai.VoiceRuleAction
import com.example.automation.AppMonitorAccessibilityService
import com.example.automation.AutomationRuntimeState
import com.example.automation.BatteryHealthMonitor
import com.example.automation.BatterySettingsAction
import com.example.automation.DeviceHealthStatus
import com.example.automation.EngineStatusSnapshot
import com.example.automation.OemCompatibilityManager
import com.example.automation.PinnedShortcutHelper
import com.example.automation.RoutineRunner
import com.example.automation.SystemBatteryTelemetry
import com.example.automation.VpnDesiredState
import com.example.automation.VpnMonitorForegroundService
import com.example.data.apps.InstalledAppInfo
import com.example.data.apps.InstalledAppsProvider
import com.example.data.local.AppDatabase
import com.example.data.local.AutomationRule
import com.example.data.local.ExecutionLogEntity
import com.example.data.local.ExecutionStatus
import com.example.data.local.FailedReasonCode
import com.example.data.local.NotificationRuleEntity
import com.example.data.local.TriggerType
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AutomationRuleRepository
import com.example.data.repository.ExecutionLogRepository
import com.example.data.repository.NotificationRuleRepository
import com.example.data.share.WorkflowShareManager
import com.example.data.templates.StarterTemplateItem
import com.example.domain.usecase.ComputeAnalyticsUseCase
import com.example.domain.usecase.PanicModeResult
import com.example.domain.usecase.PanicModeUseCase
import com.example.domain.usecase.VpnFlowAnalyticsSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class HomeVoiceProcessingStage {
    TRANSCRIBING,
    INTERPRETING
}

sealed interface HomeVoiceUiState {
    data object Idle : HomeVoiceUiState
    data object Recording : HomeVoiceUiState
    data class Processing(
        val stage: HomeVoiceProcessingStage,
        val transcript: String = ""
    ) : HomeVoiceUiState
    data class Success(
        val transcript: String,
        val summary: String
    ) : HomeVoiceUiState
    data class Error(
        val message: String,
        val transcript: String = ""
    ) : HomeVoiceUiState
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    val ruleRepository: AutomationRuleRepository,
    val logRepository: ExecutionLogRepository,
    val notificationRuleRepository: NotificationRuleRepository,
    val preferencesRepository: UserPreferencesRepository,
    private val appsProvider: InstalledAppsProvider,
    val oemManager: OemCompatibilityManager,
    val batteryHealthMonitor: BatteryHealthMonitor,
    private val routineRunner: RoutineRunner,
    private val aiRepository: AiAutomationRepository,
    private val audioRecorder: AudioRecorderHelper,
    private val computeAnalyticsUseCase: ComputeAnalyticsUseCase,
    private val panicModeUseCase: PanicModeUseCase
) : ViewModel() {

    companion object {
        private const val TAG = "DashboardViewModel"
    }

    private val _isLoadingRules = MutableStateFlow(true)
    val isLoadingRules: StateFlow<Boolean> = _isLoadingRules.asStateFlow()

    val rules: StateFlow<List<AutomationRule>> = ruleRepository.allRules
        .onEach { _isLoadingRules.value = false }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val executionLogs: StateFlow<List<ExecutionLogEntity>> = logRepository.recentLogs
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val analyticsSummary: StateFlow<VpnFlowAnalyticsSummary> =
        combine(rules, executionLogs) { currentRules, currentLogs ->
            computeAnalyticsUseCase(currentRules, currentLogs)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = VpnFlowAnalyticsSummary()
            )

    val notificationRules: StateFlow<List<NotificationRuleEntity>> = notificationRuleRepository.allRules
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

    private val _batteryTelemetry = MutableStateFlow(batteryHealthMonitor.inspect())
    val batteryTelemetry: StateFlow<SystemBatteryTelemetry> = _batteryTelemetry.asStateFlow()

    private val _homeVoiceState = MutableStateFlow<HomeVoiceUiState>(HomeVoiceUiState.Idle)
    val homeVoiceState: StateFlow<HomeVoiceUiState> = _homeVoiceState.asStateFlow()

    init {
        refreshInstalledApps()
        refreshDeviceHealth()
        syncForegroundService()
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _isLoadingApps.value = true
            _installedApps.value = withContext(Dispatchers.IO) {
                appsProvider.loadLaunchableApps()
            }
            _isLoadingApps.value = false
        }
    }

    fun refreshDeviceHealth() {
        _deviceHealth.value = oemManager.inspectDeviceHealth()
        _batteryTelemetry.value = batteryHealthMonitor.inspect()
    }

    fun refreshBatteryTelemetry() {
        _batteryTelemetry.value = batteryHealthMonitor.inspect()
        _deviceHealth.value = oemManager.inspectDeviceHealth()
    }

    fun executeBatteryAction(action: BatterySettingsAction): Boolean {
        return batteryHealthMonitor.executeAction(action)
    }

    fun syncForegroundService() {
        viewModelScope.launch {
            combine(ruleRepository.allRules, preferencesRepository.preferencesFlow) { rules, prefs ->
                prefs.masterAutomationEnabled && rules.any { VpnMonitorForegroundService.needsBackgroundMonitor(it) }
            }.distinctUntilChanged().collect { needed ->
                if (needed) VpnMonitorForegroundService.startIfNeeded(appContext)
            }
        }
    }

    fun toggleMasterAutomation(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setMasterEnabled(enabled)
            if (enabled) {
                VpnMonitorForegroundService.startIfNeeded(appContext)
            } else {
                VpnMonitorForegroundService.stop(appContext)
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

    fun saveRule(rule: AutomationRule, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                ruleRepository.saveRule(rule)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Unable to save routine", e)
                onResult(false)
                return@launch
            }
            onResult(true)
        }
    }

    fun deleteRule(rule: AutomationRule) {
        viewModelScope.launch {
            ruleRepository.deleteRule(rule)
        }
    }

    fun deleteRulesByIds(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ruleRepository.deleteRulesByIds(ids.toList())
            logRepository.log(
                workflowName = "Bulk Delete",
                actionType = "Deleted ${ids.size} rule(s)",
                status = ExecutionStatus.SUCCESS,
                detailMessage = "Deleted ${ids.size} selected automation rule(s)."
            )
        }
    }

    suspend fun getRuleById(id: Long): AutomationRule? = ruleRepository.getRuleById(id)

    private val _runningRuleId = MutableStateFlow<Long?>(null)
    val runningRuleId = _runningRuleId.asStateFlow()
    private val _restorableRuleId = MutableStateFlow<Long?>(null)
    val restorableRuleId = _restorableRuleId.asStateFlow()

    fun retryBackgroundMonitor() {
        viewModelScope.launch { VpnMonitorForegroundService.startIfNeeded(appContext) }
    }

    fun setDarkThemeOverride(dark: Boolean?) {
        viewModelScope.launch { preferencesRepository.setDarkThemeOverride(dark) }
    }

    fun testRuleExecution(
        rule: AutomationRule,
        desiredState: VpnDesiredState,
        onResult: (String, Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val arabic = preferences.value.isArabic
            val (message, canFix) = executeManualRule(rule, desiredState, arabic)
            onResult(message, canFix)
        }
    }

    private data class ManualRunResult(val message: String, val canFix: Boolean, val succeeded: Boolean)

    private suspend fun executeManualRule(
        rule: AutomationRule,
        desiredState: VpnDesiredState,
        arabic: Boolean
    ): ManualRunResult {
        if (!_runningRuleId.compareAndSet(null, rule.id)) {
            return ManualRunResult(if (arabic) "يوجد روتين قيد التنفيذ." else "A routine is already running.", false, false)
        }
        try {
            val needsAccess = rule.vpnAppPackage.isNotBlank() &&
                AppMonitorAccessibilityService.ServiceRef.current == null
            val needsBrightness = desiredState == VpnDesiredState.CONNECT &&
                rule.targetBrightnessPercent != null && !oemManager.isWriteSettingsGranted()
            val needsDnd = desiredState == VpnDesiredState.CONNECT &&
                rule.enableDndOnOpen && !oemManager.isDndPolicyGranted()
            val success = if (needsAccess || needsBrightness || needsDnd) false else {
                routineRunner.run(rule, desiredState, "Manual Shortcut")
            }
            val message = when {
                needsAccess -> if (arabic) "فعّل إذن إمكانية الوصول لتشغيل VPN." else "Enable Accessibility to run the VPN action."
                needsBrightness -> if (arabic) "امنح إذن تعديل إعدادات النظام لتغيير السطوع." else "Allow modifying system settings to change brightness."
                needsDnd -> if (arabic) "امنح إذن عدم الإزعاج لتشغيل الروتين." else "Allow Do Not Disturb access to run this routine."
                !success -> if (arabic) "تعذّر إكمال «${rule.ruleName}». راجع سجل التنفيذ." else "Could not complete ${rule.ruleName}. Check the execution log."
                desiredState == VpnDesiredState.DISCONNECT -> if (arabic) "تم إيقاف «${rule.ruleName}»." else "${rule.ruleName} stopped."
                else -> if (arabic) "تم تشغيل «${rule.ruleName}»." else "${rule.ruleName} ran."
            }
            preferencesRepository.setLastActionSummary(message)
            return ManualRunResult(message, needsAccess || needsBrightness || needsDnd, success)
        } finally {
            if (routineRunner.hasSnapshot(rule.id)) _restorableRuleId.value = rule.id
            else if (_restorableRuleId.value == rule.id) _restorableRuleId.value = null
            _runningRuleId.value = null
        }
    }

    fun installStarterTemplate(
        template: StarterTemplateItem,
        isArabic: Boolean,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            if (template.isNotificationTemplate) {
                template.buildNotificationRule()?.let { notifRule ->
                    notificationRuleRepository.saveRule(notifRule)
                    logRepository.log(
                        workflowName = notifRule.ruleName,
                        actionType = "Template Installed",
                        status = ExecutionStatus.SUCCESS,
                        detailMessage = "Installed notification template: ${notifRule.ruleName}"
                    )
                }
            } else {
                val apps = _installedApps.value
                val matchedTargets = apps.filter { app ->
                    val hay = "${app.label} ${app.packageName}".lowercase()
                    template.appHints.any { hint -> hay.contains(hint.lowercase()) }
                }.map { it.packageName }
                val vpnApp = apps.firstOrNull { it.isLikelyVpn }
                template.buildAutomationRule(matchedTargets, vpnApp)?.let { rule ->
                    val localizedRule = rule.copy(
                        ruleName = if (isArabic) template.titleAr else template.titleEn
                    )
                    ruleRepository.saveRule(localizedRule)
                    logRepository.log(
                        workflowName = localizedRule.ruleName,
                        actionType = "Template Installed",
                        status = ExecutionStatus.SUCCESS,
                        detailMessage = "Installed automation template: ${localizedRule.ruleName}"
                    )
                }
            }
            onDone()
        }
    }

    fun activatePanicMode(
        clearSensitiveLogs: Boolean,
        isArabic: Boolean,
        onDone: (PanicModeResult) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = panicModeUseCase(clearSensitiveLogs = clearSensitiveLogs, isArabic = isArabic)
            onDone(result)
        }
    }

    fun importWorkflowJson(
        rawJson: String,
        password: String? = null,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.Default) {
                WorkflowShareManager.importRuleFromJson(rawJson, password)
            }
            parsed.onSuccess { rule ->
                ruleRepository.saveRule(rule)
                logRepository.log(
                    workflowName = rule.ruleName,
                    actionType = "JSON Imported",
                    status = ExecutionStatus.SUCCESS,
                    detailMessage = "Imported workflow '${rule.ruleName}'."
                )
                onResult(true)
            }.onFailure {
                onResult(false)
            }
        }
    }

    fun exportWorkflowJson(rule: AutomationRule): String = WorkflowShareManager.exportRuleToJson(rule)

    fun exportWorkflowCompactJson(rule: AutomationRule): String = WorkflowShareManager.exportRuleCompactJson(rule)

    fun saveNotificationRule(rule: NotificationRuleEntity) {
        viewModelScope.launch {
            notificationRuleRepository.saveRule(rule)
        }
    }

    fun deleteNotificationRule(rule: NotificationRuleEntity) {
        viewModelScope.launch {
            notificationRuleRepository.deleteRule(rule)
        }
    }

    fun toggleNotificationRule(rule: NotificationRuleEntity, enabled: Boolean) {
        viewModelScope.launch {
            notificationRuleRepository.setRuleEnabled(rule.id, enabled)
        }
    }

    fun clearExecutionLogs() {
        viewModelScope.launch {
            logRepository.clearLogs()
        }
    }

    fun fixPermission(reasonCode: FailedReasonCode): Boolean {
        return oemManager.fixPermissionByReasonCode(reasonCode)
    }

    fun pinShortcut(rule: AutomationRule): Boolean {
        return PinnedShortcutHelper.pinRuleToHomeScreen(appContext, rule)
    }

    fun resolveAppLabel(pkg: String): String {
        if (pkg.isBlank()) return ""
        return _installedApps.value.firstOrNull { it.packageName == pkg }?.label
            ?: appsProvider.getAppLabel(pkg)
    }

    fun startHomeVoiceCommand() {
        val started = audioRecorder.startRecording()
        _homeVoiceState.value = if (started) {
            HomeVoiceUiState.Recording
        } else {
            HomeVoiceUiState.Error("Unable to initialize microphone recorder.")
        }
    }

    fun stopRecordingOnBackground() {
        if (_homeVoiceState.value is HomeVoiceUiState.Recording) cancelHomeVoiceCommand()
    }

    fun cancelHomeVoiceCommand() {
        audioRecorder.release()
        _homeVoiceState.value = HomeVoiceUiState.Idle
    }

    fun dismissHomeVoiceState() {
        if (_homeVoiceState.value !is HomeVoiceUiState.Recording &&
            _homeVoiceState.value !is HomeVoiceUiState.Processing
        ) {
            _homeVoiceState.value = HomeVoiceUiState.Idle
        }
    }

    fun stopAndExecuteHomeVoiceCommand(
        isArabic: Boolean,
        onAccessibilityNeeded: () -> Unit = {}
    ) {
        if (_homeVoiceState.value !is HomeVoiceUiState.Recording) return
        viewModelScope.launch {
            _homeVoiceState.value = HomeVoiceUiState.Processing(HomeVoiceProcessingStage.TRANSCRIBING)
            try {
                val wavBytes = audioRecorder.stopAndGetWavBytes()
                if (wavBytes.size <= 44) {
                    _homeVoiceState.value = HomeVoiceUiState.Error(
                        if (isArabic) "لم يتم التقاط صوت واضح. حاول مجدداً."
                        else "No clear audio captured. Please try again."
                    )
                    return@launch
                }

                val transcript = aiRepository.transcribeMicrophoneAudio(wavBytes, isArabic)
                _homeVoiceState.value = HomeVoiceUiState.Processing(
                    stage = HomeVoiceProcessingStage.INTERPRETING,
                    transcript = transcript
                )

                val currentRules = ruleRepository.getAllRulesSync()
                val apps = _installedApps.value.ifEmpty { appsProvider.loadLaunchableApps() }
                val interpretation = aiRepository.interpretVoiceCommand(
                    transcript = transcript,
                    existingRules = currentRules,
                    installedApps = apps
                )

                when (interpretation.intentType) {
                    VoiceCommandIntentType.TRIGGER_RULE -> {
                        val targetRule = aiRepository.findMatchingExistingRule(
                            interpretation.matchedRuleName,
                            currentRules
                        )
                        if (targetRule == null) {
                            _homeVoiceState.value = HomeVoiceUiState.Error(
                                message = if (isArabic) {
                                    "لم يتم العثور على اختصار مطابق لـ «${interpretation.matchedRuleName.ifBlank { transcript }}»."
                                } else {
                                    "No saved shortcut matched '${interpretation.matchedRuleName.ifBlank { transcript }}'."
                                },
                                transcript = transcript
                            )
                            return@launch
                        }

                        executeVoiceRuleAction(
                            rule = targetRule,
                            action = interpretation.ruleAction,
                            transcript = transcript,
                            isArabic = isArabic,
                            onAccessibilityNeeded = onAccessibilityNeeded
                        )
                    }

                    VoiceCommandIntentType.CREATE_RULE -> {
                        val draft = interpretation.newRuleDraft
                        if (draft == null) {
                            _homeVoiceState.value = HomeVoiceUiState.Error(
                                message = if (isArabic) "تعذر استخراج تفاصيل الاختصار الجديد." else "Could not build the new shortcut.",
                                transcript = transcript
                            )
                            return@launch
                        }

                        val targetPackages = draft.matchedTargetApps.map { it.packageName }
                        val vpnPkg = draft.selectedVpnApp?.packageName.orEmpty()
                        val vpnLabel = draft.selectedVpnApp?.label.orEmpty()
                        val triggerType = if (targetPackages.isNotEmpty()) {
                            TriggerType.APP_OPEN_CLOSE.key
                        } else {
                            TriggerType.MANUAL_SHORTCUT.key
                        }

                        val newRule = AutomationRule(
                            ruleName = draft.ruleName,
                            triggerType = triggerType,
                            targetAppPackages = targetPackages,
                            vpnAppPackage = vpnPkg,
                            vpnAppLabel = vpnLabel,
                            connectOnOpen = draft.connectOnOpen,
                            disconnectOnClose = draft.disconnectOnClose,
                            autoReturnToTarget = draft.autoReturnToTarget,
                            isEnabled = true,
                            delayMs = draft.delayMs,
                            strategy = draft.strategy,
                            autoRestoreState = interpretation.autoRestoreState,
                            enableDndOnOpen = interpretation.enableDndOnOpen,
                            targetBrightnessPercent = interpretation.targetBrightnessPercent
                        )

                        ruleRepository.saveRule(newRule)
                        logRepository.log(
                            workflowName = newRule.ruleName,
                            actionType = "Voice Rule Created",
                            status = ExecutionStatus.SUCCESS,
                            detailMessage = "Created via Gemini Voice: \"$transcript\""
                        )
                        val summary = interpretation.assistantMessage.ifBlank {
                            if (isArabic) "تم إنشاء وتفعيل الاختصار: ${newRule.ruleName}"
                            else "Created & activated shortcut: ${newRule.ruleName}"
                        }
                        _homeVoiceState.value = HomeVoiceUiState.Success(
                            transcript = transcript,
                            summary = summary
                        )
                    }

                    VoiceCommandIntentType.UNSUPPORTED -> {
                        _homeVoiceState.value = HomeVoiceUiState.Error(
                            message = interpretation.assistantMessage.ifBlank {
                                if (isArabic) "جرّب أن تقول: شغّل اختصار تيليغرام، أو أنشئ اختصار VPN لتيك توك."
                                else "Try saying: Run Telegram rule, or Create a VPN rule for TikTok."
                            },
                            transcript = transcript
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice command timed out", e)
                _homeVoiceState.value = HomeVoiceUiState.Error(
                    if (isArabic) "انتهت مهلة معالجة الصوت. حاول مجدداً."
                    else "Voice command timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice command failed", e)
                _homeVoiceState.value = HomeVoiceUiState.Error(
                    e.localizedMessage ?: if (isArabic) "حدث خطأ أثناء معالجة الأمر الصوتي." else "Failed to process voice command."
                )
            }
        }
    }

    private suspend fun executeVoiceRuleAction(
        rule: AutomationRule,
        action: VoiceRuleAction,
        transcript: String,
        isArabic: Boolean,
        onAccessibilityNeeded: () -> Unit
    ) {
        val executeState = when (action) {
            VoiceRuleAction.CONNECT -> VpnDesiredState.CONNECT
            VoiceRuleAction.DISCONNECT -> VpnDesiredState.DISCONNECT
            else -> null
        }
        if (executeState != null) {
            val (message, canFix, succeeded) = executeManualRule(rule, executeState, isArabic)
            if (canFix) onAccessibilityNeeded()
            _homeVoiceState.value = if (succeeded) {
                HomeVoiceUiState.Success(transcript, message)
            } else {
                HomeVoiceUiState.Error(message, transcript)
            }
            return
        }
        val enabled = action == VoiceRuleAction.ENABLE ||
            (action == VoiceRuleAction.TOGGLE && !rule.isEnabled)
        ruleRepository.setRuleEnabled(rule.id, enabled)
        val summary = if (enabled) {
            if (isArabic) "تم تفعيل «${rule.ruleName}»." else "${rule.ruleName} enabled."
        } else {
            if (isArabic) "تم تعطيل «${rule.ruleName}»." else "${rule.ruleName} disabled."
        }
        _homeVoiceState.value = HomeVoiceUiState.Success(transcript, summary)
    }

    override fun onCleared() {
        super.onCleared()
        audioRecorder.release()
    }
}
