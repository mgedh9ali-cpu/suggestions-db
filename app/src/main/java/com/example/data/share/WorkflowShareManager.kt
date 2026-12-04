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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

object WorkflowShareManager {
    private const val SCHEMA_VERSION = 1
    const val MAX_RULE_NAME_LENGTH = 120
    const val MAX_IMPORT_CHARS = 64 * 1024

    private val prettyJson = Json { prettyPrint = true }
    private val compactJsonFormat = Json { prettyPrint = false }

    private fun buildRuleJsonObject(rule: AutomationRule): JsonObject = buildJsonObject {
        put("schema", "vpnflow_workflow_v$SCHEMA_VERSION")
        put("ruleName", rule.ruleName)
        put("triggerType", rule.triggerType)
        put("scheduledHour", rule.scheduledHour)
        put("scheduledMinute", rule.scheduledMinute)
        put(
            "targetAppPackages",
            buildJsonArray {
                rule.targetAppPackages.forEach { add(it) }
            }
        )
        put("vpnAppPackage", rule.vpnAppPackage)
        put("vpnAppLabel", rule.vpnAppLabel)
        put("connectOnOpen", rule.connectOnOpen)
        put("disconnectOnClose", rule.disconnectOnClose)
        put("autoReturnToTarget", rule.autoReturnToTarget)
        put("delayMs", rule.delayMs)
        put("strategy", rule.strategy.key)
        val tapX = rule.recordedTapX.validCoordinate()
        val tapY = rule.recordedTapY.validCoordinate()
        if (tapX != null && tapY != null) {
            put("recordedTapX", tapX)
            put("recordedTapY", tapY)
        }
        if (rule.wireGuardTunnelName != null) put("wireGuardTunnelName", rule.wireGuardTunnelName)
        else put("wireGuardTunnelName", JsonNull)
        put("autoRestoreState", rule.autoRestoreState)
        if (rule.targetBrightnessPercent != null) put("targetBrightnessPercent", rule.targetBrightnessPercent)
        else put("targetBrightnessPercent", JsonNull)
        put("enableDndOnOpen", rule.enableDndOnOpen)
        if (rule.targetMediaVolumePercent != null) put("targetMediaVolumePercent", rule.targetMediaVolumePercent)
        else put("targetMediaVolumePercent", JsonNull)
        put("toggleFlashlightOnOpen", rule.toggleFlashlightOnOpen)
        put("showFloatingBubble", rule.showFloatingBubble)
        if (rule.floatingQuickReplyText != null) put("floatingQuickReplyText", rule.floatingQuickReplyText)
        else put("floatingQuickReplyText", JsonNull)
    }

    fun exportRuleToJson(rule: AutomationRule): String {
        return prettyJson.encodeToString(JsonObject.serializer(), buildRuleJsonObject(rule))
    }

    fun exportRuleCompactJson(rule: AutomationRule): String {
        return compactJsonFormat.encodeToString(JsonObject.serializer(), buildRuleJsonObject(rule))
    }

    fun exportEncryptedRuleJson(rule: AutomationRule, password: String): Result<String> {
        val compact = exportRuleCompactJson(rule)
        return RuleBackupCrypto.encrypt(compact, password).mapCatching { envelope ->
            require(envelope.length <= MAX_IMPORT_CHARS) { "Encrypted workflow is too large." }
            envelope
        }
    }

    fun isEncryptedPayload(raw: String): Boolean =
        raw.length <= MAX_IMPORT_CHARS && RuleBackupCrypto.isEncryptedPayload(raw)

    fun importRuleFromJson(rawJson: String, password: String? = null): Result<AutomationRule> {
        return runCatching {
            require(rawJson.length <= MAX_IMPORT_CHARS) { "Workflow is too large." }
            val resolvedJson = if (RuleBackupCrypto.isEncryptedPayload(rawJson)) {
                val pwd = password?.takeIf { it.isNotEmpty() }
                    ?: throw IllegalArgumentException("Password required for encrypted backup.")
                RuleBackupCrypto.decrypt(rawJson, pwd).getOrThrow()
            } else {
                rawJson.trim()
            }
            val json = Json.parseToJsonElement(resolvedJson).jsonObject
            require(json["schema"]?.jsonPrimitive?.contentOrNull == "vpnflow_workflow_v$SCHEMA_VERSION") {
                "Unsupported workflow schema."
            }
            val targets = json["targetAppPackages"]
                ?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: emptyList()
            val ruleName = json["ruleName"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Imported Workflow" }
                ?: throw IllegalArgumentException("Missing ruleName")
            require(ruleName.length <= MAX_RULE_NAME_LENGTH) { "Workflow name is too long." }
            val vpnPkg = json["vpnAppPackage"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val vpnLabel = json["vpnAppLabel"]?.jsonPrimitive?.contentOrNull?.ifBlank { null }
                ?: vpnPkg.ifBlank { "VPN" }

            val tapX = json["recordedTapX"]?.jsonPrimitive?.floatOrNull.validCoordinate()
            val tapY = json["recordedTapY"]?.jsonPrimitive?.floatOrNull.validCoordinate()

            AutomationRule(
                ruleName = ruleName,
                triggerType = TriggerType.fromKey(json["triggerType"]?.jsonPrimitive?.contentOrNull).key,
                scheduledHour = (json["scheduledHour"]?.jsonPrimitive?.intOrNull ?: 22).coerceIn(0, 23),
                scheduledMinute = (json["scheduledMinute"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, 59),
                targetAppPackages = targets,
                vpnAppPackage = vpnPkg,
                vpnAppLabel = vpnLabel,
                connectOnOpen = json["connectOnOpen"]?.jsonPrimitive?.booleanOrNull ?: true,
                disconnectOnClose = json["disconnectOnClose"]?.jsonPrimitive?.booleanOrNull ?: true,
                autoReturnToTarget = json["autoReturnToTarget"]?.jsonPrimitive?.booleanOrNull ?: true,
                isEnabled = false,
                delayMs = (json["delayMs"]?.jsonPrimitive?.longOrNull ?: 1500L).coerceIn(300L, 10_000L),
                strategy = VpnExecutionStrategy.fromKey(json["strategy"]?.jsonPrimitive?.contentOrNull),
                recordedTapX = tapX.takeIf { tapY != null },
                recordedTapY = tapY.takeIf { tapX != null },
                wireGuardTunnelName = json["wireGuardTunnelName"]
                    ?.takeIf { it !is JsonNull }
                    ?.jsonPrimitive
                    ?.contentOrNull
                    ?.takeIf { it.isNotBlank() && it != "null" },
                autoRestoreState = json["autoRestoreState"]?.jsonPrimitive?.booleanOrNull ?: true,
                targetBrightnessPercent = json["targetBrightnessPercent"]
                    ?.takeIf { it !is JsonNull }
                    ?.jsonPrimitive
                    ?.intOrNull
                    ?.coerceIn(5, 100),
                enableDndOnOpen = json["enableDndOnOpen"]?.jsonPrimitive?.booleanOrNull ?: false,
                targetMediaVolumePercent = json["targetMediaVolumePercent"]
                    ?.takeIf { it !is JsonNull }
                    ?.jsonPrimitive
                    ?.intOrNull
                    ?.coerceIn(0, 100),
                toggleFlashlightOnOpen = json["toggleFlashlightOnOpen"]?.jsonPrimitive?.booleanOrNull ?: false,
                showFloatingBubble = json["showFloatingBubble"]?.jsonPrimitive?.booleanOrNull ?: false,
                floatingQuickReplyText = json["floatingQuickReplyText"]
                    ?.takeIf { it !is JsonNull }
                    ?.jsonPrimitive
                    ?.contentOrNull
                    ?.takeIf { it.isNotBlank() && it != "null" }
            )
        }
    }

    private fun Float?.validCoordinate(): Float? = this?.takeIf { it.isFinite() && it in 0f..1f }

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
