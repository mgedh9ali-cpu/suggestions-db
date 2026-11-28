package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.local.AutomationRule
import com.example.data.local.VpnExecutionStrategy
import kotlinx.coroutines.delay

enum class VpnDesiredState {
    CONNECT,
    DISCONNECT
}

class VpnAutomationExecutor {
    companion object {
        private const val TAG = "VpnAutomationExecutor"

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
    }

    suspend fun execute(
        service: AccessibilityService,
        rule: AutomationRule,
        desiredState: VpnDesiredState,
        returnToPackage: String?
    ): Boolean {
        AutomationRuntimeState.setExecutingVpnAction(true)
        return try {
            val result = when (rule.strategy) {
                VpnExecutionStrategy.DIRECT_INTENT -> {
                    val sent = tryDirectIntent(service, rule, desiredState)
                    if (!sent) {
                        executeSmartUiClick(service, rule, desiredState)
                    } else {
                        true
                    }
                }
                VpnExecutionStrategy.QUICK_SETTINGS_TILE -> {
                    executeQuickSettingsTile(service, rule)
                }
                VpnExecutionStrategy.SMART_UI_CLICK -> {
                    executeSmartUiClick(service, rule, desiredState)
                }
            }

            if (result && rule.autoReturnToTarget && !returnToPackage.isNullOrBlank()) {
                delay(450L)
                returnToTargetApp(service, returnToPackage)
            }

            val actionLabel = if (desiredState == VpnDesiredState.CONNECT) "Connect" else "Disconnect"
            AutomationRuntimeState.recordEvent(
                "${rule.ruleName}: $actionLabel ${rule.vpnAppLabel} (${if (result) "OK" else "Pending"})"
            )
            result
        } catch (e: Exception) {
            Log.e(TAG, "Execution error for ${rule.ruleName}", e)
            false
        } finally {
            delay(650L)
            AutomationRuntimeState.setExecutingVpnAction(false)
        }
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

        // Wait for VPN app window to settle
        var windowReady = false
        for (attempt in 0 until 8) {
            delay(320L)
            val rootPkg = service.rootInActiveWindow?.packageName?.toString()
            if (rootPkg == rule.vpnAppPackage) {
                windowReady = true
                break
            }
        }
        if (!windowReady) {
            delay(400L)
        }

        val root = service.rootInActiveWindow
        if (root != null) {
            val targetKeywords = if (desiredState == VpnDesiredState.CONNECT) {
                CONNECT_KEYWORDS
            } else {
                DISCONNECT_KEYWORDS
            }

            // If opposite state button is already visible, avoid accidental toggle
            val oppositeKeywords = if (desiredState == VpnDesiredState.CONNECT) {
                DISCONNECT_KEYWORDS
            } else {
                CONNECT_KEYWORDS
            }

            val alreadyInDesiredState = findNodeByKeywords(root, oppositeKeywords) != null &&
                findNodeByKeywords(root, targetKeywords) == null
            if (alreadyInDesiredState) {
                return true
            }

            val targetNode = findNodeByKeywords(root, targetKeywords)
                ?: findLikelyPowerButtonNode(root)

            if (targetNode != null && performClickableAction(service, targetNode)) {
                return true
            }
        }

        // Fallback: use user-calibrated tap coordinates (normalized 0f..1f)
        val tapX = rule.recordedTapX
        val tapY = rule.recordedTapY
        if (tapX != null && tapY != null) {
            return dispatchNormalizedTap(service, tapX, tapY)
        }

        return false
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
            listOf(rule.vpnAppLabel, "VPN", "الشبكة الافتراضية")
        )
        val clicked = if (tileNode != null) {
            performClickableAction(service, tileNode)
        } else {
            false
        }
        delay(350L)
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        delay(200L)
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        return clicked
    }

    private fun findNodeByKeywords(
        node: AccessibilityNodeInfo,
        keywords: List<String>
    ): AccessibilityNodeInfo? {
        val text = node.text?.toString()?.lowercase()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase()?.trim().orEmpty()
        val viewId = node.viewIdResourceName?.lowercase().orEmpty()

        val matches = keywords.any { kw ->
            val k = kw.lowercase()
            text == k || desc == k || text.contains(k) || desc.contains(k) || viewId.contains(k)
        }
        if (matches && (node.isClickable || findClickableAncestor(node) != null)) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNodeByKeywords(child, keywords)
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
