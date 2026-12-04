package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import com.example.ai.AiAutomationRepository
import com.example.data.local.AutomationRule
import com.example.data.local.ExecutionStatus
import com.example.data.local.FailedReasonCode
import com.example.data.local.VpnExecutionStrategy
import com.example.data.repository.ExecutionLogRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

enum class VpnDesiredState {
    CONNECT,
    DISCONNECT
}

class VpnAutomationExecutor(
    private val aiRepository: AiAutomationRepository = AiAutomationRepository()
) {
    companion object {
        private const val TAG = "VpnAutomationExecutor"
        private val vpnActions = Mutex()

        private val CONNECT_KEYWORDS = listOf(
            "connect", "اتصال", "توصيل", "تفعيل", "تشغيل", "start", "enable", "turn on", "activate"
        )

        private val DISCONNECT_KEYWORDS = listOf(
            "disconnect", "قطع الاتصال", "فصل", "إيقاف", "ايقاف", "stop", "disable", "turn off", "pause"
        )

        private val POWER_BUTTON_ID_HINTS = listOf(
            "connect", "power", "toggle", "switch", "btn_connect", "connect_button",
            "status_button", "vpn_button", "fab"
        )

        fun isVpnTransportActive(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }

        fun matchesKeywordsSafely(
            text: String,
            desc: String,
            viewId: String,
            keywords: List<String>,
            excludedKeywords: List<String>
        ): Boolean {
            val t = text.lowercase().trim()
            val d = desc.lowercase().trim()
            val v = viewId.lowercase()
            val isExcluded = excludedKeywords.any { ex ->
                val e = ex.lowercase()
                t.contains(e) || d.contains(e) || v.contains(e)
            }
            if (isExcluded) return false
            return keywords.any { kw ->
                val k = kw.lowercase()
                t == k || d == k || t.contains(k) || d.contains(k) || v.contains(k)
            }
        }
    }

    suspend fun execute(
        service: AccessibilityService,
        rule: AutomationRule,
        desiredState: VpnDesiredState,
        returnToPackage: String?,
        logRepository: ExecutionLogRepository? = null
    ): Boolean = vpnActions.withLock {
        if (rule.vpnAppPackage.isBlank()) return@withLock false
        AutomationRuntimeState.setExecutingVpnAction(true)
        try {
            val wasActive = isVpnTransportActive(service)
            val shouldConnect = desiredState == VpnDesiredState.CONNECT
            val sent = when (rule.strategy) {
                VpnExecutionStrategy.GEMINI_VISION_CLICK -> {
                    executeGeminiVisionClick(service, rule, desiredState, logRepository)
                }
                VpnExecutionStrategy.DIRECT_INTENT -> {
                    if (tryDirectIntent(service, rule, desiredState)) {
                        if (awaitVpnState(service, shouldConnect)) true
                        else executeSmartUiClick(service, rule, desiredState)
                    } else executeSmartUiClick(service, rule, desiredState)
                }
                VpnExecutionStrategy.QUICK_SETTINGS_TILE -> {
                    if (wasActive == shouldConnect) true else executeQuickSettingsTile(service, rule)
                }
                VpnExecutionStrategy.SMART_UI_CLICK -> {
                    executeSmartUiClick(service, rule, desiredState)
                }
            }

            val result = sent && awaitVpnState(service, shouldConnect)
            if (rule.autoReturnToTarget && !returnToPackage.isNullOrBlank()) {
                delay(450L)
                returnToTargetApp(service, returnToPackage)
            }

            val actionLabel = if (desiredState == VpnDesiredState.CONNECT) "Connect" else "Disconnect"
            AutomationRuntimeState.recordEvent(
                "${rule.ruleName}: $actionLabel ${rule.vpnAppLabel} (${if (result) "OK" else "Pending"})"
            )
            logRepository?.log(
                workflowName = rule.ruleName,
                actionType = "$actionLabel ${rule.vpnAppLabel} (${rule.strategy.name})",
                status = if (result) ExecutionStatus.SUCCESS else ExecutionStatus.FAILED,
                detailMessage = when {
                    result -> "Android reports the requested VPN connection state."
                    sent -> "The VPN action was sent, but Android did not confirm the connection state."
                    else -> "The VPN control did not respond. Check the selected VPN app and method."
                },
                failedReasonCode = if (result) FailedReasonCode.NONE else FailedReasonCode.VPN_BUTTON_NOT_FOUND
            )
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Execution error for ${rule.ruleName}", e)
            logRepository?.log(
                workflowName = rule.ruleName,
                actionType = "VPN Execution",
                status = ExecutionStatus.FAILED,
                detailMessage = e.localizedMessage ?: "Execution error",
                failedReasonCode = FailedReasonCode.VPN_BUTTON_NOT_FOUND
            )
            false
        } finally {
            AutomationRuntimeState.setExecutingVpnAction(false)
        }
    }

    suspend fun executeVisionTapOnCurrentScreen(
        service: AccessibilityService,
        targetDescription: String,
        logRepository: ExecutionLogRepository? = null,
        expectedPackage: String? = service.rootInActiveWindow?.packageName?.toString()
    ): Boolean {
        if (expectedPackage == null || service.rootInActiveWindow?.packageName?.toString() != expectedPackage) return false
        val screenshot = captureScreenBitmap(service) ?: return false
        return try {
            if (service.rootInActiveWindow?.packageName?.toString() != expectedPackage) return false
            val target = aiRepository.findButtonViaVision(screenshot, targetDescription)
            if (target.found && service.rootInActiveWindow?.packageName?.toString() == expectedPackage) {
                val tapped = dispatchNormalizedTap(service, target.normalizedX, target.normalizedY)
                logRepository?.log(
                    workflowName = "Gemini Vision Tap",
                    actionType = "Smart Vision (${target.buttonLabel})",
                    status = if (tapped) ExecutionStatus.SUCCESS else ExecutionStatus.FAILED,
                    detailMessage = "Located '${target.buttonLabel}' at (${(target.normalizedX * 100).toInt()}%, ${(target.normalizedY * 100).toInt()}%)"
                )
                tapped
            } else {
                logRepository?.log(
                    workflowName = "Gemini Vision Tap",
                    actionType = "Smart Vision",
                    status = ExecutionStatus.FAILED,
                    detailMessage = "Gemini Vision could not find '$targetDescription' on screen.",
                    failedReasonCode = FailedReasonCode.VPN_BUTTON_NOT_FOUND
                )
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Gemini Vision tap failed", e)
            false
        } finally {
            screenshot.recycle()
        }
    }

    private suspend fun executeGeminiVisionClick(
        service: AccessibilityService,
        rule: AutomationRule,
        desiredState: VpnDesiredState,
        logRepository: ExecutionLogRepository?
    ): Boolean {
        val launchIntent = service.packageManager.getLaunchIntentForPackage(rule.vpnAppPackage)
            ?: return false
        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        )
        service.startActivity(launchIntent)
        delay(1000L)

        val desiredDesc = if (desiredState == VpnDesiredState.CONNECT) {
            "Connect VPN / Power On"
        } else {
            "Disconnect VPN / Power Off"
        }

        val visionSuccess = executeVisionTapOnCurrentScreen(service, desiredDesc, logRepository, rule.vpnAppPackage)
        if (visionSuccess) return true

        // Graceful fallback to standard node tree search or calibrated coordinates
        return executeSmartUiClick(service, rule, desiredState)
    }

    private suspend fun captureScreenBitmap(service: AccessibilityService): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { cont ->
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        val buffer = screenshot.hardwareBuffer
                        val colorSpace = screenshot.colorSpace
                        val hwBitmap = Bitmap.wrapHardwareBuffer(buffer, colorSpace)
                        buffer.close()
                        if (hwBitmap == null) {
                            if (cont.isActive) cont.resume(null)
                            return
                        }
                        val swBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                        hwBitmap.recycle()
                        // Scale down to <= 960px max dimension to keep Gemini Vision payload fast and light
                        val scaled = scaleBitmapDown(swBitmap, 960)
                        if (scaled !== swBitmap) swBitmap.recycle()
                        if (cont.isActive) cont.resume(scaled)
                    }

                    override fun onFailure(errorCode: Int) {
                        Log.w(TAG, "takeScreenshot failed with code $errorCode")
                        if (cont.isActive) cont.resume(null)
                    }
                }
            )
        }
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun tryDirectIntent(
        context: Context,
        rule: AutomationRule,
        desiredState: VpnDesiredState
    ): Boolean {
        val pkg = rule.vpnAppPackage.lowercase()
        return try {
            when {
                pkg.contains("wireguard") -> {
                    val action = if (desiredState == VpnDesiredState.CONNECT) {
                        "com.wireguard.android.action.SET_TUNNEL_UP"
                    } else {
                        "com.wireguard.android.action.SET_TUNNEL_DOWN"
                    }
                    val intent = Intent(action).apply {
                        setPackage(rule.vpnAppPackage)
                        if (!rule.wireGuardTunnelName.isNullOrBlank()) {
                            putExtra("tunnel", rule.wireGuardTunnelName)
                        }
                    }
                    context.sendBroadcast(intent)
                    true
                }
                pkg.contains("openvpn") -> {
                    val action = if (desiredState == VpnDesiredState.CONNECT) {
                        "de.blinkt.openvpn.api.ConnectVPN"
                    } else {
                        "de.blinkt.openvpn.api.DisconnectVPN"
                    }
                    val intent = Intent(action).apply {
                        setPackage(rule.vpnAppPackage)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    true
                }
                else -> false
            }
        } catch (e: Exception) {
            Log.w(TAG, "Direct intent failed, falling back to Smart UI Click", e)
            false
        }
    }

    private suspend fun executeSmartUiClick(
        service: AccessibilityService,
        rule: AutomationRule,
        desiredState: VpnDesiredState
    ): Boolean {
        val launchIntent = service.packageManager.getLaunchIntentForPackage(rule.vpnAppPackage)
            ?: return false
        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        )
        service.startActivity(launchIntent)

        var windowReady = false
        for (attempt in 0 until 8) {
            delay(320L)
            val rootPkg = service.rootInActiveWindow?.packageName?.toString()
            if (rootPkg == rule.vpnAppPackage) {
                windowReady = true
                break
            }
        }
        if (!windowReady) return false

        val root = service.rootInActiveWindow ?: return false
        if (root.packageName?.toString() != rule.vpnAppPackage) return false

        val targetKeywords = if (desiredState == VpnDesiredState.CONNECT) CONNECT_KEYWORDS else DISCONNECT_KEYWORDS
        val oppositeKeywords = if (desiredState == VpnDesiredState.CONNECT) DISCONNECT_KEYWORDS else CONNECT_KEYWORDS
        val targetNode = findNodeByKeywords(root, targetKeywords, oppositeKeywords)
        val oppositeNode = findNodeByKeywords(root, oppositeKeywords, targetKeywords)
        if (targetNode == null && oppositeNode != null) return true

        val control = targetNode ?: findLikelyPowerButtonNode(root)
        if (control != null && performClickableAction(service, control)) return true

        val tapX = rule.recordedTapX
        val tapY = rule.recordedTapY
        if (tapX != null && tapY != null &&
            service.rootInActiveWindow?.packageName?.toString() == rule.vpnAppPackage
        ) {
            return dispatchNormalizedTap(service, tapX, tapY)
        }

        return false
    }

    private suspend fun awaitVpnState(context: Context, connected: Boolean): Boolean {
        repeat(12) {
            if (isVpnTransportActive(context) == connected) return true
            delay(250L)
        }
        return isVpnTransportActive(context) == connected
    }

    private suspend fun executeQuickSettingsTile(
        service: AccessibilityService,
        rule: AutomationRule
    ): Boolean {
        val expanded = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
        if (!expanded) return false
        delay(550L)

        val root = service.rootInActiveWindow ?: return false
        val tileNode = findNodeByKeywords(
            root,
            listOf(rule.vpnAppLabel.trim()).filter { it.isNotEmpty() }
        )
        val clicked = if (tileNode != null) {
            performClickableAction(service, tileNode)
        } else {
            false
        }
        delay(350L)
        if (service.rootInActiveWindow?.packageName?.toString() == root.packageName?.toString()) {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
        return clicked
    }

    private fun findNodeByKeywords(
        node: AccessibilityNodeInfo,
        keywords: List<String>,
        excludedKeywords: List<String> = emptyList()
    ): AccessibilityNodeInfo? {
        val text = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        val viewId = node.viewIdResourceName.orEmpty()

        val matches = matchesKeywordsSafely(text, desc, viewId, keywords, excludedKeywords)
        if (matches && (node.isClickable || findClickableAncestor(node) != null)) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNodeByKeywords(child, keywords, excludedKeywords)
            if (found != null) return found
        }
        return null
    }

    private fun findLikelyPowerButtonNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val viewId = node.viewIdResourceName?.lowercase().orEmpty()
        val className = node.className?.toString()?.lowercase().orEmpty()
        val isSwitchOrToggle = className.contains("switch") || className.contains("togglebutton")
        val hasPowerHint = POWER_BUTTON_ID_HINTS.any { viewId.contains(it) }
        if ((isSwitchOrToggle || hasPowerHint) && node.isClickable) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findLikelyPowerButtonNode(child)
            if (found != null) return found
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node.parent
        var depth = 0
        while (current != null && depth < 5) {
            if (current.isClickable) return current
            current = current.parent
            depth++
        }
        return null
    }

    private fun performClickableAction(
        service: AccessibilityService,
        node: AccessibilityNodeInfo
    ): Boolean {
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val ancestor = findClickableAncestor(node)
        if (ancestor != null && ancestor.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (!bounds.isEmpty) {
            return dispatchRawTap(service, bounds.exactCenterX(), bounds.exactCenterY())
        }
        return false
    }

    private fun dispatchNormalizedTap(
        service: AccessibilityService,
        normX: Float,
        normY: Float
    ): Boolean {
        val metrics = service.resources.displayMetrics
        val x = (normX.coerceIn(0.02f, 0.98f)) * metrics.widthPixels
        val y = (normY.coerceIn(0.02f, 0.98f)) * metrics.heightPixels
        return dispatchRawTap(service, x, y)
    }

    private fun dispatchRawTap(
        service: AccessibilityService,
        x: Float,
        y: Float
    ): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .build()
        return service.dispatchGesture(gesture, null, null)
    }

    private fun returnToTargetApp(service: AccessibilityService, targetPackage: String) {
        val intent = service.packageManager.getLaunchIntentForPackage(targetPackage)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            service.startActivity(intent)
        } else {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
    }
}
