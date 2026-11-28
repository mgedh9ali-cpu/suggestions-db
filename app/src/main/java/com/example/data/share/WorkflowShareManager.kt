package com.example.data.share

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.data.local.AutomationRule
import com.example.data.local.TriggerType
import com.example.data.local.VpnExecutionStrategy
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONArray
import org.json.JSONObject

object WorkflowShareManager {
    private const val SCHEMA_VERSION = 1

    fun exportRuleToJson(rule: AutomationRule): String {
        val json = JSONObject().apply {
            put("schema", "vpnflow_workflow_v$SCHEMA_VERSION")
            put("ruleName", rule.ruleName)
            put("triggerType", rule.triggerType)
            put("scheduledHour", rule.scheduledHour)
            put("scheduledMinute", rule.scheduledMinute)
            put("targetAppPackages", JSONArray(rule.targetAppPackages))
            put("vpnAppPackage", rule.vpnAppPackage)
            put("vpnAppLabel", rule.vpnAppLabel)
            put("connectOnOpen", rule.connectOnOpen)
            put("disconnectOnClose", rule.disconnectOnClose)
            put("autoReturnToTarget", rule.autoReturnToTarget)
            put("delayMs", rule.delayMs)
            put("strategy", rule.strategy.key)
            put("wireGuardTunnelName", rule.wireGuardTunnelName ?: JSONObject.NULL)
            put("autoRestoreState", rule.autoRestoreState)
            put("targetBrightnessPercent", rule.targetBrightnessPercent ?: JSONObject.NULL)
            put("enableDndOnOpen", rule.enableDndOnOpen)
            put("targetMediaVolumePercent", rule.targetMediaVolumePercent ?: JSONObject.NULL)
            put("toggleFlashlightOnOpen", rule.toggleFlashlightOnOpen)
            put("showFloatingBubble", rule.showFloatingBubble)
            put("floatingQuickReplyText", rule.floatingQuickReplyText ?: JSONObject.NULL)
        }
        return json.toString(2)
    }

    fun exportRuleCompactJson(rule: AutomationRule): String {
        return JSONObject(exportRuleToJson(rule)).toString()
    }

    fun importRuleFromJson(rawJson: String): Result<AutomationRule> {
        return runCatching {
            val json = JSONObject(rawJson.trim())
            val targetsArr = json.optJSONArray("targetAppPackages") ?: JSONArray()
            val targets = buildList {
                for (i in 0 until targetsArr.length()) {
                    val pkg = targetsArr.optString(i).trim()
                    if (pkg.isNotEmpty()) add(pkg)
                }
            }
            val ruleName = json.getString("ruleName").ifBlank { "Imported Workflow" }
            val vpnPkg = json.optString("vpnAppPackage", "")
            val vpnLabel = json.optString("vpnAppLabel", vpnPkg.ifBlank { "VPN" })

            AutomationRule(
                ruleName = ruleName,
                triggerType = TriggerType.fromKey(json.optString("triggerType")).key,
                scheduledHour = json.optInt("scheduledHour", 22).coerceIn(0, 23),
                scheduledMinute = json.optInt("scheduledMinute", 0).coerceIn(0, 59),
                targetAppPackages = targets,
                vpnAppPackage = vpnPkg,
                vpnAppLabel = vpnLabel,
                connectOnOpen = json.optBoolean("connectOnOpen", true),
                disconnectOnClose = json.optBoolean("disconnectOnClose", true),
                autoReturnToTarget = json.optBoolean("autoReturnToTarget", true),
                isEnabled = true,
                delayMs = json.optLong("delayMs", 1500L).coerceIn(300L, 10_000L),
                strategy = VpnExecutionStrategy.fromKey(json.optString("strategy")),
                wireGuardTunnelName = json.optString("wireGuardTunnelName").takeIf {
                    it.isNotBlank() && it != "null"
                },
                autoRestoreState = json.optBoolean("autoRestoreState", true),
                targetBrightnessPercent = if (json.isNull("targetBrightnessPercent")) null
                else json.optInt("targetBrightnessPercent").coerceIn(5, 100),
                enableDndOnOpen = json.optBoolean("enableDndOnOpen", false),
                targetMediaVolumePercent = if (json.isNull("targetMediaVolumePercent")) null
                else json.optInt("targetMediaVolumePercent").coerceIn(0, 100),
                toggleFlashlightOnOpen = json.optBoolean("toggleFlashlightOnOpen", false),
                showFloatingBubble = json.optBoolean("showFloatingBubble", false),
                floatingQuickReplyText = json.optString("floatingQuickReplyText").takeIf {
                    it.isNotBlank() && it != "null"
                }
            )
        }
    }

    fun generateQrCodeBitmap(content: String, sizePx: Int = 512): ImageBitmap? {
        return runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 2
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bitmap.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
                }
            }
            bitmap.asImageBitmap()
        }.getOrNull()
    }
}
