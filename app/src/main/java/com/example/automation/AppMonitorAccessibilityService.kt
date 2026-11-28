package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import com.example.data.local.AppDatabase
import com.example.data.local.AutomationRule
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AutomationRuleRepository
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

        // Transient system UI, notification shade, permission dialogs, and volume overlays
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
    private lateinit var preferencesRepository: UserPreferencesRepository
    private val vpnExecutor = VpnAutomationExecutor()

    private var activeRule: AutomationRule? = null
    private var activeTargetPackage: String? = null
    private var lastObservedPackage: String? = null
    private var pendingDisconnectJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.getInstance(applicationContext)
        ruleRepository = AutomationRuleRepository(db.automationRuleDao())
        preferencesRepository = UserPreferencesRepository(applicationContext)
        instance = this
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
        if (!masterEnabled) return

        val enabledRules = ruleRepository.getEnabledRulesSync()
        if (enabledRules.isEmpty()) return

        // Ignore switching into the active VPN app itself during automation
        val currentActive = activeRule
        if (currentActive != null && foregroundPkg == currentActive.vpnAppPackage) {
            return
        }

        // Check if foreground app matches any enabled rule
        val matchedRule = enabledRules.firstOrNull { rule ->
            rule.targetAppPackages.contains(foregroundPkg)
        }

        if (matchedRule != null) {
            // Cancel any pending disconnect debounce if user returned to a covered app
            pendingDisconnectJob?.cancel()
            pendingDisconnectJob = null

            val alreadyConnectedForSameVpn = currentActive != null &&
                currentActive.vpnAppPackage == matchedRule.vpnAppPackage

            activeRule = matchedRule
            activeTargetPackage = foregroundPkg
            AutomationRuntimeState.setActiveVpnRule(matchedRule.id, matchedRule.vpnAppPackage)

            if (matchedRule.connectOnOpen && !alreadyConnectedForSameVpn) {
                val ok = vpnExecutor.execute(
                    service = this,
                    rule = matchedRule,
                    desiredState = VpnDesiredState.CONNECT,
                    returnToPackage = foregroundPkg
                )
                if (ok) {
                    preferencesRepository.setLastActionSummary(
                        "Connected ${matchedRule.vpnAppLabel} for ${matchedRule.ruleName}"
                    )
                }
            }
        } else if (currentActive != null && currentActive.disconnectOnClose) {
            // Schedule debounced disconnect so notification pulls or brief popups don't cut VPN
            pendingDisconnectJob?.cancel()
            val ruleToDisconnect = currentActive
            pendingDisconnectJob = serviceScope.launch {
                delay(ruleToDisconnect.delayMs.coerceAtLeast(300L))
                val latestForeground = AutomationRuntimeState.status.value.currentForegroundPackage
                if (ruleToDisconnect.targetAppPackages.contains(latestForeground) ||
                    latestForeground == ruleToDisconnect.vpnAppPackage
                ) {
                    return@launch
                }

                activeRule = null
                activeTargetPackage = null
                AutomationRuntimeState.setActiveVpnRule(null, null)

                val ok = vpnExecutor.execute(
                    service = this@AppMonitorAccessibilityService,
                    rule = ruleToDisconnect,
                    desiredState = VpnDesiredState.DISCONNECT,
                    returnToPackage = latestForeground.takeIf { it.isNotBlank() }
                )
                if (ok) {
                    preferencesRepository.setLastActionSummary(
                        "Disconnected ${ruleToDisconnect.vpnAppLabel} (${ruleToDisconnect.ruleName})"
                    )
                }
            }
        }
    }

    suspend fun triggerManualExecution(rule: AutomationRule, desiredState: VpnDesiredState): Boolean {
        return vpnExecutor.execute(
            service = this,
            rule = rule,
            desiredState = desiredState,
            returnToPackage = packageName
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
        AutomationRuntimeState.setAccessibilityConnected(false)
        instance = null
        serviceScope.cancel()
    }

    object ServiceRef {
        @Volatile
        var current: AppMonitorAccessibilityService? = null
    }
}

private var instance: AppMonitorAccessibilityService?
    get() = AppMonitorAccessibilityService.ServiceRef.current
    set(value) {
        AppMonitorAccessibilityService.ServiceRef.current = value
    }
