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
    val explanation: String
)

class AiAutomationRepository {

    companion object {
        private const val TAG = "AiAutomationRepository"
        const val MODEL_RULE_PARSER = "gemini-3.8-flash"
        const val MODEL_TRANSCRIBE = "gemini-3.5-transcribe"
        const val MODEL_TTS = "gemini-3.8-flash-tts"
        const val MODEL_LIVE = "gemini-3.8-live"
        const val MODEL_HIGH_THINKING = "gemini-4-carbon"
    }

    private val ruleSchema = Schema.obj(
        properties = mapOf(
            "ruleName" to Schema.string(description = "Concise automation rule name in the user's language"),
            "targetAppNamesOrPackages" to Schema.array(
                items = Schema.string(),
                description = "List of target app names or package names mentioned (e.g., Telegram, TikTok, Instagram)"
            ),
            "vpnAppNameOrPackage" to Schema.string(
                description = "VPN app name or package mentioned (e.g., WireGuard, ProtonVPN, Cloudflare WARP), or 'auto'"
            ),
            "connectOnOpen" to Schema.boolean(description = "Connect VPN when target app opens"),
            "disconnectOnClose" to Schema.boolean(description = "Disconnect VPN when leaving target app"),
            "autoReturnToTarget" to Schema.boolean(description = "Return user to target app after toggling VPN"),
            "delayMs" to Schema.integer(description = "Debounce delay in milliseconds before disconnect, e.g. 1500"),
            "strategy" to Schema.enumeration(
                values = listOf("SMART_UI_CLICK", "DIRECT_INTENT", "QUICK_SETTINGS_TILE"),
                description = "Execution strategy"
            ),
            "explanation" to Schema.string(description = "Short friendly confirmation summary in user's language")
        )
    )

    private val ruleCreatorModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_RULE_PARSER,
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

    // High-thinking model: gemini-4-carbon with ThinkingLevel.HIGH and NO maxOutputTokens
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
        val vpnHint = json.optString("vpnAppNameOrPackage", "auto")
        val connectOnOpen = json.optBoolean("connectOnOpen", true)
        val disconnectOnClose = json.optBoolean("disconnectOnClose", true)
        val autoReturn = json.optBoolean("autoReturnToTarget", true)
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
        val selectedVpn = if (vpnHint.equals("auto", ignoreCase = true) || vpnHint.isBlank()) {
            vpnCandidates.firstOrNull()
        } else {
            findBestAppMatch(vpnHint, vpnCandidates)
                ?: findBestAppMatch(vpnHint, installedApps)
                ?: vpnCandidates.firstOrNull()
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
            explanation = explanation
        )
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
                    "You are VpnFlow Voice Assistant. $langNote " +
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
