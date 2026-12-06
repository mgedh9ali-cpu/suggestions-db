package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import com.example.MainActivity
import com.example.data.local.AppDatabase
import com.example.data.local.AutomationRule
import com.example.data.local.ExecutionStatus
import com.example.data.local.TriggerType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AutomationRuleRepository
import com.example.data.repository.ExecutionLogRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class AppMonitorAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "AppMonitorService"

        private val IGNORED_SYSTEM_PACKAGES = setOf(
            "com.android.systemui",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.miui.securitycenter",
            "com.samsung.android.app.cocktailbarservice",
            "com.android.incallui",
            "com.google.android.dialer",
            "android"
        )

        private val KNOWN_IME_HINTS = listOf(
            "inputmethod", "keyboard", "gboard", "swiftkey", "honeyboard", "fleksy"
        )

        private val IGNORED_OVERLAY_CLASSES = listOf(
            "VolumeDialog", "InputMethod", "PopupWindow", "Toast", "SystemUIDialog",
            "StatusBar", "NotificationShade", "Keyguard"
        )
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var ruleRepository: AutomationRuleRepository
    private lateinit var logRepository: ExecutionLogRepository
    private lateinit var preferencesRepository: UserPreferencesRepository
    private lateinit var stateSnapshotManager: StateSnapshotManager
    private val vpnExecutor = VpnAutomationExecutor()

    private var activeRule: AutomationRule? = null
    private val observedPackage = MutableStateFlow("")
    private var foregroundJob: Job? = null
    private var pendingDisconnectJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.getInstance(applicationContext)
        ruleRepository = AutomationRuleRepository(db.automationRuleDao())
        logRepository = ExecutionLogRepository(db.executionLogDao())
        preferencesRepository = UserPreferencesRepository(applicationContext)
        stateSnapshotManager = StateSnapshotManager(applicationContext, logRepository)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        ServiceRef.current = this
        foregroundJob?.cancel()
        foregroundJob = serviceScope.launch {
            combine(
                observedPackage,
                ruleRepository.allRules.map { rules ->
                    rules.filter { it.isEnabled && it.triggerType == TriggerType.APP_OPEN_CLOSE.key }
                }.distinctUntilChanged(),
                preferencesRepository.preferencesFlow.map { it.masterAutomationEnabled }.distinctUntilChanged()
            ) { pkg, rules, enabled -> Triple(pkg, rules, enabled) }
                .conflate()
                .collect { (pkg, rules, enabled) ->
                    val active = activeRule
                    if (!enabled || (active != null && active !in rules)) {
                        clearActiveRule()
                    }
                    if (enabled && pkg.isNotEmpty()) handleForegroundPackageChange(pkg, rules)
                }
        }
        AutomationRuntimeState.setAccessibilityConnected(true)
        Log.i(TAG, "Accessibility service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val rawPkg = event.packageName?.toString()?.takeIf { it.isNotBlank() }
            ?: rootInActiveWindow?.packageName?.toString()
            ?: return
        val className = event.className?.toString().orEmpty()

        if (shouldIgnorePackageOrOverlay(rawPkg, className)) {
            return
        }

        if (AutomationRuntimeState.status.value.isExecutingVpnAction) {
            return
        }

        if (rawPkg == observedPackage.value) return
        observedPackage.value = rawPkg
        AutomationRuntimeState.updateForegroundPackage(rawPkg)
    }

    private suspend fun handleForegroundPackageChange(foregroundPkg: String, enabledRules: List<AutomationRule>) {
        if (foregroundPkg != observedPackage.value) return
        val currentActive = activeRule
        if (currentActive != null && foregroundPkg == currentActive.vpnAppPackage &&
            currentActive.vpnAppPackage.isNotBlank()
        ) {
            return
        }

        val matchedRule = enabledRules.firstOrNull { rule ->
            rule.triggerType == TriggerType.APP_OPEN_CLOSE.key &&
                rule.targetAppPackages.contains(foregroundPkg)
        }

        if (matchedRule != null) {
            pendingDisconnectJob?.cancel()
            pendingDisconnectJob = null

            val isSameRuleActive = currentActive?.id == matchedRule.id
            if (currentActive != null && !isSameRuleActive) {
                restoreDeviceSettings(currentActive)
                if (currentActive.vpnAppPackage != matchedRule.vpnAppPackage || !matchedRule.connectOnOpen) {
                    disconnectOnExit(currentActive, foregroundPkg)
                }
                if (foregroundPkg != observedPackage.value || !preferencesRepository.isMasterEnabledSync()) {
                    activeRule = null
                    AutomationRuntimeState.setActiveVpnRule(null, null)
                    return
                }
            }
            activeRule = matchedRule
            AutomationRuntimeState.setActiveVpnRule(matchedRule.id, matchedRule.vpnAppPackage)

            // 1. Contextual Floating Bubble (appears ONLY when matching app is in foreground)
            if (matchedRule.showFloatingBubble) {
                FloatingTriggerOverlayService.showForRule(
                    context = applicationContext,
                    ruleId = matchedRule.id,
                    ruleName = matchedRule.ruleName,
                    quickReply = matchedRule.floatingQuickReplyText
                )
            } else {
                FloatingTriggerOverlayService.hide(applicationContext)
            }

            // 2. Auto-Restore State Engine (snapshot & apply brightness / DND / media volume) + Flashlight
            if (!isSameRuleActive) {
                stateSnapshotManager.applyAndSnapshotForRule(matchedRule)
                if (matchedRule.toggleFlashlightOnOpen) {
                    val torchOk = FlashlightHelper.setFlashlight(applicationContext, true)
                    logRepository.log(
                        workflowName = matchedRule.ruleName,
                        actionType = "Flashlight ON",
                        status = if (torchOk) ExecutionStatus.SUCCESS else ExecutionStatus.FAILED,
                        detailMessage = if (torchOk) "Turned on flashlight for ${matchedRule.ruleName}" else "Flashlight unavailable on this device"
                    )
                }
            }

            // 3. VPN Connect on Open
            val alreadyConnectedSameVpn = VpnAutomationExecutor.isVpnTransportActive(this) && currentActive != null &&
                currentActive.vpnAppPackage == matchedRule.vpnAppPackage &&
                matchedRule.vpnAppPackage.isNotBlank()

            if (matchedRule.connectOnOpen && !alreadyConnectedSameVpn && matchedRule.vpnAppPackage.isNotBlank()) {
                val ok = vpnExecutor.execute(
                    service = this,
                    rule = matchedRule,
                    desiredState = VpnDesiredState.CONNECT,
                    returnToPackage = foregroundPkg,
                    logRepository = logRepository
                )
                if (ok) {
                    preferencesRepository.setLastActionSummary(
                        "Connected ${matchedRule.vpnAppLabel} for ${matchedRule.ruleName}"
                    )
                }
            }
        } else {
            FloatingTriggerOverlayService.hide(applicationContext)

            if (currentActive != null) {
                pendingDisconnectJob?.cancel()
                val ruleToExit = currentActive
                pendingDisconnectJob = serviceScope.launch {
                    delay(ruleToExit.delayMs.coerceAtLeast(300L))
                    val latestForeground = AutomationRuntimeState.status.value.currentForegroundPackage
                    if (ruleToExit.targetAppPackages.contains(latestForeground) ||
                        (ruleToExit.vpnAppPackage.isNotBlank() && latestForeground == ruleToExit.vpnAppPackage)
                    ) {
                        return@launch
                    }

                    if (activeRule != ruleToExit) return@launch
                    activeRule = null
                    AutomationRuntimeState.setActiveVpnRule(null, null)
                    restoreDeviceSettings(ruleToExit)
                    disconnectOnExit(ruleToExit, latestForeground)
                }
            }
        }
    }

    private suspend fun clearActiveRule() {
        pendingDisconnectJob?.cancel()
        pendingDisconnectJob = null
        FloatingTriggerOverlayService.hide(applicationContext)
        val rule = activeRule
        activeRule = null
        AutomationRuntimeState.setActiveVpnRule(null, null)
        if (rule != null) restoreDeviceSettings(rule)
    }

    private suspend fun restoreDeviceSettings(rule: AutomationRule) {
        if (!rule.autoRestoreState) return
        stateSnapshotManager.restoreSnapshotIfPresent(rule.id)
        if (rule.toggleFlashlightOnOpen && FlashlightHelper.isTorchOn()) {
            FlashlightHelper.setFlashlight(applicationContext, false)
        }
    }

    private suspend fun disconnectOnExit(rule: AutomationRule, returnTo: String) {
        if (!rule.disconnectOnClose || rule.vpnAppPackage.isBlank() ||
            !preferencesRepository.isMasterEnabledSync()
        ) return
        if (vpnExecutor.execute(this, rule, VpnDesiredState.DISCONNECT, returnTo.ifBlank { null }, logRepository)) {
            preferencesRepository.setLastActionSummary("Disconnected ${rule.vpnAppLabel} (${rule.ruleName})")
        }
    }

    suspend fun triggerManualExecution(rule: AutomationRule, desiredState: VpnDesiredState): Boolean {
        return vpnExecutor.execute(
            service = this,
            rule = rule,
            desiredState = desiredState,
            returnToPackage = packageName,
            logRepository = logRepository
        )
    }

    suspend fun triggerVisionClickOnCurrentScreen(description: String): Boolean {
        return vpnExecutor.executeVisionTapOnCurrentScreen(
            service = this,
            targetDescription = description,
            logRepository = logRepository
        )
    }

    private fun shouldIgnorePackageOrOverlay(pkg: String, className: String): Boolean {
        if (pkg == packageName) return className != MainActivity::class.java.name
        if (IGNORED_SYSTEM_PACKAGES.contains(pkg)) return true
        val lowerPkg = pkg.lowercase()
        if (KNOWN_IME_HINTS.any { lowerPkg.contains(it) }) return true
        if (IGNORED_OVERLAY_CLASSES.any { className.contains(it, ignoreCase = true) }) return true
        if (isActiveInputMethod(pkg)) return true
        return false
    }

    private fun isActiveInputMethod(pkg: String): Boolean {
        return try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.any { it.packageName == pkg } == true
        } catch (_: Exception) {
            false
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "Accessibility service interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        FloatingTriggerOverlayService.hide(applicationContext)
        AutomationRuntimeState.setAccessibilityConnected(false)
        ServiceRef.current = null
        val rule = activeRule
        serviceScope.cancel()
        activeRule = null
        AutomationRuntimeState.setActiveVpnRule(null, null)
        if (rule != null) CoroutineScope(Dispatchers.Main.immediate).launch { restoreDeviceSettings(rule) }
    }

    object ServiceRef {
        @Volatile
        var current: AppMonitorAccessibilityService? = null
    }
}
