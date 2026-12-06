package com.example.ai

import android.util.Log
import com.example.data.apps.InstalledAppInfo
import com.example.data.local.AutomationRule
import com.example.data.local.VpnExecutionStrategy
import com.google.firebase.Firebase
import com.google.firebase.ai.LiveGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.liveGenerationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class GeneratedRuleDraft(
    val ruleName: String,
    val matchedTargetApps: List<InstalledAppInfo>,
    val unmatchedTargetHints: List<String>,
    val selectedVpnApp: InstalledAppInfo?,
    val connectOnOpen: Boolean,
    val disconnectOnClose: Boolean,
    val autoReturnToTarget: Boolean,
    val delayMs: Long,
    val strategy: VpnExecutionStrategy,
    val explanation: String,
    val brightnessPercent: Int? = null,
    val mediaVolumePercent: Int? = null,
    val enableDnd: Boolean = false,
    val requiresVpn: Boolean = true
) {
    val canSave: Boolean
        get() = matchedTargetApps.isNotEmpty() &&
            if (requiresVpn) selectedVpnApp != null && (connectOnOpen || disconnectOnClose)
            else brightnessPercent != null || mediaVolumePercent != null || enableDnd
}

enum class VoiceCommandIntentType {
    TRIGGER_RULE,
    CREATE_RULE,
    UNSUPPORTED
}

enum class VoiceRuleAction {
    ENABLE,
    DISABLE,
    TOGGLE,
    CONNECT,
    DISCONNECT
}

data class VoiceAutomationInterpretation(
    val intentType: VoiceCommandIntentType,
    val matchedRuleName: String,
    val ruleAction: VoiceRuleAction,
    val newRuleDraft: GeneratedRuleDraft?,
    val autoRestoreState: Boolean,
    val enableDndOnOpen: Boolean,
    val targetBrightnessPercent: Int?,
    val assistantMessage: String
)

class AiAutomationRepository {

    companion object {
        private const val TAG = "AiAutomationRepository"
        const val MODEL_RULE_PARSER = "gemini-3.8-flash"
        const val MODEL_TRANSCRIBE = MODEL_RULE_PARSER
        const val MODEL_TTS = "gemini-3.8-flash-tts"
        const val MODEL_LIVE = "gemini-3.1-flash-live-preview"
        const val MODEL_HIGH_THINKING = "gemini-4-hydrogen"
    }

    private val ruleSchema = Schema.obj(
        properties = mapOf(
            "ruleName" to Schema.string(description = "Concise automation rule name in the user's language"),
            "targetAppNamesOrPackages" to Schema.array(
                items = Schema.string(),
                description = "List of target app names or package names mentioned (e.g., Telegram, TikTok, Instagram)"
            ),
            "vpnAppNameOrPackage" to Schema.string(
                description = "VPN app name, 'auto' if the user requests VPN without naming a client, or 'none' if VPN was not requested"
            ),
            "connectOnOpen" to Schema.boolean(description = "Connect VPN when target app opens"),
            "disconnectOnClose" to Schema.boolean(description = "Disconnect VPN when leaving target app"),
            "autoReturnToTarget" to Schema.boolean(description = "Return user to target app after toggling VPN"),
            "delayMs" to Schema.integer(description = "Debounce delay in milliseconds before disconnect, e.g. 1500"),
            "strategy" to Schema.enumeration(
                values = listOf("SMART_UI_CLICK", "DIRECT_INTENT", "QUICK_SETTINGS_TILE"),
                description = "Execution strategy"
            ),
            "brightnessPercent" to Schema.integer(description = "Explicit display brightness from 0 to 100, or -1 if absent"),
            "mediaVolumePercent" to Schema.integer(description = "Explicit media volume from 0 to 100, or -1 if absent"),
            "enableDnd" to Schema.boolean(description = "True only if the user explicitly asks to enable Do Not Disturb"),
            "explanation" to Schema.string(description = "Short confirmation summary in user's language")
        )
    )

    private val ruleCreatorModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_HIGH_THINKING,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = ruleSchema
            },
            systemInstruction = content {
                text(
                    "You are an Android VPN Automation assistant. Convert natural Arabic or English " +
                        "automation requests into structured JSON matching the schema. " +
                        "Map Arabic app names like تيليغرام/تليجرام to Telegram, تيك توك to TikTok, " +
                        "انستقرام to Instagram, يوتيوب to YouTube, واتساب to WhatsApp, وايرغارد to WireGuard. " +
                        "Only create app-open routines. Include only explicitly requested actions. " +
                        "For a device-settings-only routine use 'none' as VPN and both VPN toggles false. " +
                        "If the request is unsupported or ambiguous, return no actions and explain. " +
                        "Always respond with valid JSON matching the schema."
                )
            }
        )
    }

    private val transcribeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_TRANSCRIBE
        )
    }

    @OptIn(PublicPreviewAPI::class)
    private val ttsModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_TTS,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice("Kore"))
            }
        )
    }

    private val highThinkingModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_HIGH_THINKING,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            },
            systemInstruction = content {
                text(
                    "You are a Senior Android System & Networking Engineer specializing in OEM background " +
                        "process management (Xiaomi HyperOS/MIUI, Samsung OneUI, Oppo/Realme ColorOS, Vivo FuntouchOS, Huawei EMUI) " +
                        "and Android AccessibilityService/VPN automation. Give concrete, actionable, accurate steps in the user's language."
                )
            }
        )
    }

    private val visionClickSchema = Schema.obj(
        properties = mapOf(
            "found" to Schema.boolean(description = "Whether the requested button is visible on screen"),
            "normalizedX" to Schema.double(description = "Normalized horizontal center coordinate from 0.0 (left) to 1.0 (right)"),
            "normalizedY" to Schema.double(description = "Normalized vertical center coordinate from 0.0 (top) to 1.0 (bottom)"),
            "buttonLabel" to Schema.string(description = "Short label or description of the located button")
        )
    )

    private val visionClickModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_RULE_PARSER,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = visionClickSchema
            }
        )
    }

    private val smartReplyModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_RULE_PARSER,
            systemInstruction = content {
                text(
                    "You generate very short, natural, polite auto-reply messages (1 sentence max) " +
                        "in the same language as the incoming message (Arabic or English). " +
                        "Do not include quotes or markdown."
                )
            }
        )
    }

    private val voiceCommandSchema = Schema.obj(
        properties = mapOf(
            "intentType" to Schema.enumeration(
                values = listOf("TRIGGER_RULE", "CREATE_RULE", "UNSUPPORTED"),
                description = "Whether the user wants to trigger/toggle/run an existing rule, create a new automation rule, or something else"
            ),
            "matchedRuleName" to Schema.string(
                description = "Exact or closest name of an existing rule when intentType is TRIGGER_RULE, otherwise empty string"
            ),
            "ruleAction" to Schema.enumeration(
                values = listOf("ENABLE", "DISABLE", "TOGGLE", "CONNECT", "DISCONNECT"),
                description = "Action to run on existing rule when intentType is TRIGGER_RULE"
            ),
            "ruleName" to Schema.string(
                description = "Concise rule name when intentType is CREATE_RULE"
            ),
            "targetAppNamesOrPackages" to Schema.array(
                items = Schema.string(),
                description = "Target app names or package names when intentType is CREATE_RULE"
            ),
            "vpnAppNameOrPackage" to Schema.string(
                description = "VPN app name or package mentioned, or 'auto', or 'none' if purely device settings"
            ),
            "connectOnOpen" to Schema.boolean(description = "Connect VPN when target app opens"),
            "disconnectOnClose" to Schema.boolean(description = "Disconnect VPN when exiting target app"),
            "autoReturnToTarget" to Schema.boolean(description = "Return user to target app after toggling VPN"),
            "autoRestoreState" to Schema.boolean(description = "Revert settings on exit"),
            "enableDndOnOpen" to Schema.boolean(description = "Enable Do Not Disturb when target app opens"),
            "targetBrightnessPercent" to Schema.integer(description = "Optional brightness percent 0..100, or -1 if unchanged"),
            "delayMs" to Schema.integer(description = "Debounce delay in ms, e.g. 1500"),
            "strategy" to Schema.enumeration(
                values = listOf("SMART_UI_CLICK", "DIRECT_INTENT", "QUICK_SETTINGS_TILE"),
                description = "VPN execution strategy"
            ),
            "assistantMessage" to Schema.string(
                description = "Short confirmation message in the user's language (Arabic or English)"
            )
        )
    )

    private val voiceCommandModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_RULE_PARSER,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = voiceCommandSchema
            },
            systemInstruction = content {
                text(
                    "You are Madar's voice command router for Android VPN & app automation. " +
                        "Given a spoken command (Arabic or English), the user's saved rules, and installed apps: " +
                        "1) Choose TRIGGER_RULE if the user asks to run, start, connect, stop, disconnect, enable, disable, or toggle an existing rule (e.g., 'شغّل اختصار تيليغرام', 'activate Telegram VPN', 'stop reading rule'). Pick the closest existing rule name in matchedRuleName and choose CONNECT/DISCONNECT/ENABLE/DISABLE/TOGGLE. " +
                        "2) Choose CREATE_RULE if the user describes a new automation (e.g., 'لما افتح تيك توك شغل وايرغارد', 'create a rule for YouTube with ProtonVPN'). Map Arabic app names to standard names. " +
                        "3) Choose UNSUPPORTED only if the request has nothing to do with automation rules."
                )
            }
        )
    }

    data class VisionTapTarget(
        val found: Boolean,
        val normalizedX: Float,
        val normalizedY: Float,
        val buttonLabel: String
    )

    suspend fun findButtonViaVision(
        screenshot: android.graphics.Bitmap,
        targetDescription: String
    ): VisionTapTarget {
        val prompt = content {
            image(screenshot)
            text(
                "Locate the exact UI button to '$targetDescription' (e.g. Connect, Disconnect, Confirm, Power, Start, Stop, OK) " +
                    "in this Android screenshot. Return normalized coordinates (0.0 to 1.0) for its center."
            )
        }
        val response = withTimeout(30_000L) {
            visionClickModel.generateContent(prompt)
        }
        val json = JSONObject(response.text ?: throw IllegalStateException("Empty Vision response"))
        return VisionTapTarget(
            found = json.optBoolean("found", false),
            normalizedX = json.optDouble("normalizedX", 0.5).toFloat().coerceIn(0.02f, 0.98f),
            normalizedY = json.optDouble("normalizedY", 0.5).toFloat().coerceIn(0.02f, 0.98f),
            buttonLabel = json.optString("buttonLabel", "Button")
        )
    }

    suspend fun generateSmartNotificationReply(
        senderName: String,
        incomingMessage: String,
        fallbackTemplate: String
    ): String {
        return try {
            val prompt = "Sender: $senderName\nMessage: $incomingMessage\nContext: User is busy/driving/studying. " +
                "Reference hint: $fallbackTemplate. Write a brief polite reply."
            val response = withTimeout(15_000L) {
                smartReplyModel.generateContent(prompt)
            }
            response.text?.trim()?.takeIf { it.isNotBlank() } ?: fallbackTemplate
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Smart reply fallback used", e)
            fallbackTemplate
        }
    }

    suspend fun generateRuleFromNaturalLanguage(
        userPrompt: String,
        installedApps: List<InstalledAppInfo>
    ): GeneratedRuleDraft {
        val availableAppsSummary = installedApps.take(60).joinToString(", ") {
            "${it.label} (${it.packageName}${if (it.isLikelyVpn) " [VPN]" else ""})"
        }
        val prompt = buildString {
            appendLine("User request: $userPrompt")
            appendLine("Installed apps on device: $availableAppsSummary")
        }

        val response = withTimeout(60_000L) {
            ruleCreatorModel.generateContent(prompt)
        }
        val jsonText = response.text ?: throw IllegalStateException("Empty AI response")
        val json = JSONObject(jsonText)

        val ruleName = json.optString("ruleName").ifBlank { "Smart VPN Rule" }
        val rawTargets = json.optJSONArray("targetAppNamesOrPackages")
        val targetHints = buildList {
            if (rawTargets != null) {
                for (i in 0 until rawTargets.length()) {
                    val item = rawTargets.optString(i).trim()
                    if (item.isNotBlank()) add(item)
                }
            }
        }
        val vpnHint = json.optString("vpnAppNameOrPackage", "none").trim()
        val requiresVpn = vpnHint.isNotBlank() && !vpnHint.equals("none", ignoreCase = true)
        val connectOnOpen = requiresVpn && json.optBoolean("connectOnOpen")
        val disconnectOnClose = requiresVpn && json.optBoolean("disconnectOnClose")
        val autoReturn = requiresVpn && json.optBoolean("autoReturnToTarget", true)
        val delayMs = json.optLong("delayMs", 1500L).coerceIn(300L, 10_000L)
        val strategy = VpnExecutionStrategy.fromKey(json.optString("strategy"))
        val explanation = json.optString("explanation")

        val matchedTargets = mutableListOf<InstalledAppInfo>()
        val unmatchedHints = mutableListOf<String>()
        for (hint in targetHints) {
            val match = findBestAppMatch(hint, installedApps.filter { !it.isLikelyVpn })
                ?: findBestAppMatch(hint, installedApps)
            if (match != null) {
                if (matchedTargets.none { it.packageName == match.packageName }) {
                    matchedTargets.add(match)
                }
            } else {
                unmatchedHints.add(hint)
            }
        }

        val vpnCandidates = installedApps.filter { it.isLikelyVpn }
        val selectedVpn = when {
            !requiresVpn -> null
            vpnHint.equals("auto", ignoreCase = true) -> vpnCandidates.singleOrNull()
            else -> findBestAppMatch(vpnHint, vpnCandidates)
        }

        return GeneratedRuleDraft(
            ruleName = ruleName,
            matchedTargetApps = matchedTargets,
            unmatchedTargetHints = unmatchedHints,
            selectedVpnApp = selectedVpn,
            connectOnOpen = connectOnOpen,
            disconnectOnClose = disconnectOnClose,
            autoReturnToTarget = autoReturn,
            delayMs = delayMs,
            strategy = strategy,
            explanation = explanation,
            brightnessPercent = json.optInt("brightnessPercent", -1).takeIf { it in 0..100 },
            mediaVolumePercent = json.optInt("mediaVolumePercent", -1).takeIf { it in 0..100 },
            enableDnd = json.optBoolean("enableDnd"),
            requiresVpn = requiresVpn
        )
    }

    suspend fun interpretVoiceCommand(
        transcript: String,
        existingRules: List<AutomationRule>,
        installedApps: List<InstalledAppInfo>
    ): VoiceAutomationInterpretation {
        val rulesSummary = if (existingRules.isEmpty()) {
            "None"
        } else {
            existingRules.joinToString("; ") {
                "\"${it.ruleName}\" (enabled=${it.isEnabled}, vpn=${it.vpnAppLabel})"
            }
        }
        val appsSummary = installedApps.take(60).joinToString(", ") {
            "${it.label} (${it.packageName}${if (it.isLikelyVpn) " [VPN]" else ""})"
        }
        val prompt = buildString {
            appendLine("Voice transcript: $transcript")
            appendLine("Existing saved rules: $rulesSummary")
            appendLine("Installed apps: $appsSummary")
        }

        val response = withTimeout(60_000L) {
            voiceCommandModel.generateContent(prompt)
        }
        val jsonText = response.text ?: throw IllegalStateException("Empty voice interpretation response")
        val json = JSONObject(jsonText)

        val intentType = when (json.optString("intentType").uppercase()) {
            "TRIGGER_RULE" -> VoiceCommandIntentType.TRIGGER_RULE
            "CREATE_RULE" -> VoiceCommandIntentType.CREATE_RULE
            else -> VoiceCommandIntentType.UNSUPPORTED
        }
        val matchedRuleName = json.optString("matchedRuleName").trim()
        val ruleAction = when (json.optString("ruleAction").uppercase()) {
            "ENABLE" -> VoiceRuleAction.ENABLE
            "DISABLE" -> VoiceRuleAction.DISABLE
            "CONNECT" -> VoiceRuleAction.CONNECT
            "DISCONNECT" -> VoiceRuleAction.DISCONNECT
            else -> VoiceRuleAction.TOGGLE
        }
        val assistantMessage = json.optString("assistantMessage").trim()
        val autoRestore = json.optBoolean("autoRestoreState", true)
        val enableDnd = json.optBoolean("enableDndOnOpen", false)
        val rawBrightness = json.optInt("targetBrightnessPercent", -1)
        val brightnessPercent = if (rawBrightness in 0..100) rawBrightness else null

        val draft = if (intentType == VoiceCommandIntentType.CREATE_RULE) {
            val ruleName = json.optString("ruleName").ifBlank { "Voice Shortcut" }
            val rawTargets = json.optJSONArray("targetAppNamesOrPackages")
            val targetHints = buildList {
                if (rawTargets != null) {
                    for (i in 0 until rawTargets.length()) {
                        val item = rawTargets.optString(i).trim()
                        if (item.isNotBlank()) add(item)
                    }
                }
            }
            val matchedTargets = mutableListOf<InstalledAppInfo>()
            val unmatchedHints = mutableListOf<String>()
            for (hint in targetHints) {
                val match = findBestAppMatch(hint, installedApps.filter { !it.isLikelyVpn })
                    ?: findBestAppMatch(hint, installedApps)
                if (match != null) {
                    if (matchedTargets.none { it.packageName == match.packageName }) {
                        matchedTargets.add(match)
                    }
                } else {
                    unmatchedHints.add(hint)
                }
            }
            val vpnHint = json.optString("vpnAppNameOrPackage", "auto").trim()
            val vpnCandidates = installedApps.filter { it.isLikelyVpn }
            val selectedVpn = when {
                vpnHint.equals("none", ignoreCase = true) -> null
                vpnHint.equals("auto", ignoreCase = true) || vpnHint.isBlank() -> vpnCandidates.firstOrNull()
                else -> findBestAppMatch(vpnHint, vpnCandidates)
                    ?: findBestAppMatch(vpnHint, installedApps)
                    ?: vpnCandidates.firstOrNull()
            }
            GeneratedRuleDraft(
                ruleName = ruleName,
                matchedTargetApps = matchedTargets,
                unmatchedTargetHints = unmatchedHints,
                selectedVpnApp = selectedVpn,
                connectOnOpen = json.optBoolean("connectOnOpen", true),
                disconnectOnClose = json.optBoolean("disconnectOnClose", true),
                autoReturnToTarget = json.optBoolean("autoReturnToTarget", true),
                delayMs = json.optLong("delayMs", 1500L).coerceIn(300L, 10_000L),
                strategy = VpnExecutionStrategy.fromKey(json.optString("strategy")),
                explanation = assistantMessage
            )
        } else {
            null
        }

        return VoiceAutomationInterpretation(
            intentType = intentType,
            matchedRuleName = matchedRuleName,
            ruleAction = ruleAction,
            newRuleDraft = draft,
            autoRestoreState = autoRestore,
            enableDndOnOpen = enableDnd,
            targetBrightnessPercent = brightnessPercent,
            assistantMessage = assistantMessage
        )
    }

    fun findMatchingExistingRule(hint: String, rules: List<AutomationRule>): AutomationRule? {
        val cleaned = hint.trim().lowercase()
        if (cleaned.isEmpty() || rules.isEmpty()) return null

        return rules.firstOrNull { it.ruleName.trim().equals(cleaned, ignoreCase = true) }
            ?: rules.firstOrNull {
                val name = it.ruleName.trim().lowercase()
                name.contains(cleaned) || cleaned.contains(name)
            }
            ?: rules.firstOrNull { rule ->
                val tokens = cleaned.split(Regex("\\s+")).filter { it.length >= 2 }
                tokens.any { token -> rule.ruleName.lowercase().contains(token) }
            }
    }

    suspend fun checkTextConnection() = withTimeout(15_000L) {
        val response = transcribeModel.generateContent("Reply with the single word OK.")
        check(!response.text.isNullOrBlank()) { "Gemini returned no text." }
    }

    suspend fun transcribeMicrophoneAudio(wavBytes: ByteArray, isArabicPreferred: Boolean): String {
        val instruction = if (isArabicPreferred) {
            "Transcribe this audio accurately in the spoken language (Arabic or English). Output only the transcription text."
        } else {
            "Transcribe this audio accurately. Output only the spoken words."
        }
        val prompt = content {
            inlineData(wavBytes, "audio/wav")
            text(instruction)
        }
        val response = withTimeout(60_000L) {
            transcribeModel.generateContent(prompt)
        }
        return response.text?.trim()?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Transcription returned empty text.")
    }

    suspend fun synthesizeSpeechPcm(textToSpeak: String): ByteArray {
        val response = withTimeout(60_000L) {
            ttsModel.generateContent("Read the following clearly and naturally: $textToSpeak")
        }
        val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
        val audioPart = parts.filterIsInstance<InlineDataPart>().firstOrNull()
            ?: throw IllegalStateException("TTS model did not return audio data.")
        return audioPart.inlineData
    }

    fun streamDeepCompatibilityAnalysis(
        userQuestion: String,
        deviceContextSummary: String
    ): Flow<String> = flow {
        val fullPrompt = buildString {
            appendLine("Device Context: $deviceContextSummary")
            appendLine("Question: $userQuestion")
        }
        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                highThinkingModel.generateContentStream(fullPrompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("Deep analysis returned empty content.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "High thinking analysis failed", e)
            throw e
        }
    }

    @OptIn(PublicPreviewAPI::class)
    fun createLiveModel(existingRules: List<AutomationRule>, isArabic: Boolean): LiveGenerativeModel {
        val rulesSummary = if (existingRules.isEmpty()) {
            "No rules configured yet."
        } else {
            existingRules.joinToString("; ") {
                "${it.ruleName} (enabled=${it.isEnabled}, vpn=${it.vpnAppLabel})"
            }
        }

        val createRuleDecl = FunctionDeclaration(
            name = "create_automation_rule",
            description = "Creates a new VPN automation rule for a target app name.",
            parameters = mapOf(
                "rule_name" to Schema.string(description = "Short rule name"),
                "target_app" to Schema.string(description = "Target app name such as Telegram or TikTok"),
                "vpn_app" to Schema.string(description = "Preferred VPN app name or 'auto'")
            )
        )

        val toggleRuleDecl = FunctionDeclaration(
            name = "toggle_rule",
            description = "Enables or disables an existing automation rule by name.",
            parameters = mapOf(
                "rule_name" to Schema.string(description = "Name of the rule to toggle"),
                "enabled" to Schema.boolean(description = "True to enable, false to disable")
            )
        )

        val checkHealthDecl = FunctionDeclaration(
            name = "check_device_health",
            description = "Checks Accessibility Service and battery optimization status on the device.",
            parameters = emptyMap()
        )

        val langNote = if (isArabic) {
            "Speak primarily in clear, friendly Arabic unless the user speaks English."
        } else {
            "Speak in clear, concise English unless the user speaks Arabic."
        }

        return Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
            modelName = MODEL_LIVE,
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice("FENRIR"))
            },
            tools = listOf(
                Tool.functionDeclarations(
                    listOf(createRuleDecl, toggleRuleDecl, checkHealthDecl)
                )
            ),
            systemInstruction = content {
                text(
                    "You are Madar Voice Assistant. $langNote " +
                        "Help the user automate VPN apps when opening/closing apps and diagnose OEM battery issues. " +
                        "Current saved rules: $rulesSummary"
                )
            }
        )
    }

    fun findBestAppMatch(hint: String, candidates: List<InstalledAppInfo>): InstalledAppInfo? {
        val normalized = hint.trim().lowercase()
        if (normalized.isEmpty()) return null

        val aliasMap = mapOf(
            "تيليغرام" to "telegram",
            "تليجرام" to "telegram",
            "تلجرام" to "telegram",
            "تيك توك" to "tiktok",
            "تيكتوك" to "tiktok",
            "انستقرام" to "instagram",
            "انستغرام" to "instagram",
            "واتساب" to "whatsapp",
            "يوتيوب" to "youtube",
            "تويتر" to "twitter",
            "فيسبوك" to "facebook",
            "وايرغارد" to "wireguard",
            "بروتون" to "proton",
            "أوبن في بي إن" to "openvpn"
        )
        val resolvedHint = aliasMap[normalized] ?: normalized

        return candidates.firstOrNull {
            it.packageName.equals(resolvedHint, ignoreCase = true) ||
                it.label.equals(resolvedHint, ignoreCase = true)
        } ?: candidates.firstOrNull {
            it.label.lowercase().contains(resolvedHint) ||
                it.packageName.lowercase().contains(resolvedHint)
        }
    }
}
