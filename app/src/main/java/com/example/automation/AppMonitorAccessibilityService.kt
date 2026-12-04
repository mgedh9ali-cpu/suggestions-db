package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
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
    private var lastObservedPackage: String? = null
    private var pendingDisconnectJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.getInstance(applicationContext)
        ruleRepository = AutomationRuleRepository(db.automationRuleDao())
        logRepository = ExecutionLogRepository(db.executionLogDao())
        preferencesRepository = UserPreferencesRepository(applicationContext)
        stateSnapshotManager = StateSnapshotManager(applicationContext, logRepository)
        ServiceRef.current = this
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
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

        if (rawPkg == lastObservedPackage) {
            return
        }
        lastObservedPackage = rawPkg
        AutomationRuntimeState.updateForegroundPackage(rawPkg)

        serviceScope.launch {
            handleForegroundPackageChange(rawPkg)
        }
    }

    private suspend fun handleForegroundPackageChange(foregroundPkg: String) {
        val masterEnabled = preferencesRepository.isMasterEnabledSync()
        if (!masterEnabled) {
            FloatingTriggerOverlayService.hide(applicationContext)
            return
        }

        val enabledRules = ruleRepository.getEnabledRulesSync()
        if (enabledRules.isEmpty()) {
            FloatingTriggerOverlayService.hide(applicationContext)
            return
        }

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
            if (currentActive != null && !isSameRuleActive && currentActive.autoRestoreState) {
                stateSnapshotManager.restoreSnapshotIfPresent(currentActive.id)
                if (currentActive.toggleFlashlightOnOpen) {
                    FlashlightHelper.setFlashlight(applicationContext, false)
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
            val alreadyConnectedSameVpn = currentActive != null &&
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

                    activeRule = null
                    AutomationRuntimeState.setActiveVpnRule(null, null)

                    // Auto-Restore previous system state (brightness / DND / volume / flashlight)
                    if (ruleToExit.autoRestoreState) {
                        stateSnapshotManager.restoreSnapshotIfPresent(ruleToExit.id)
                        if (ruleToExit.toggleFlashlightOnOpen && FlashlightHelper.isTorchOn()) {
                            FlashlightHelper.setFlashlight(applicationContext, false)
                        }
                    }

                    if (ruleToExit.disconnectOnClose && ruleToExit.vpnAppPackage.isNotBlank()) {
                        val ok = vpnExecutor.execute(
                            service = this@AppMonitorAccessibilityService,
                            rule = ruleToExit,
                            desiredState = VpnDesiredState.DISCONNECT,
                            returnToPackage = latestForeground.takeIf { it.isNotBlank() },
                            logRepository = logRepository
                        )
                        if (ok) {
                            preferencesRepository.setLastActionSummary(
                                "Disconnected ${ruleToExit.vpnAppLabel} (${ruleToExit.ruleName})"
                            )
                        }
                    }
                }
            }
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
        if (pkg == packageName) return true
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
        serviceScope.cancel()
    }

    object ServiceRef {
        @Volatile
        var current: AppMonitorAccessibilityService? = null
    }
}
