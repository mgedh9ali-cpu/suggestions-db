package com.example.ui.viewmodel

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAutomationRepository
import com.example.ai.GeneratedRuleDraft
import com.example.ai.LocalVpnRuleParser
import com.example.ai.PcmAudioPlayer
import com.example.automation.OemCompatibilityManager
import com.example.data.apps.InstalledAppInfo
import com.example.data.local.AutomationRule
import com.example.data.local.VpnExecutionStrategy
import com.example.data.repository.AutomationRuleRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject

sealed interface RuleAiState {
    data object Idle : RuleAiState
    data object Loading : RuleAiState
    data class Success(
        val draft: GeneratedRuleDraft,
        val isLocal: Boolean = false,
        val saving: Boolean = false,
        val saveFailed: Boolean = false
    ) : RuleAiState
    data class Error(val message: String) : RuleAiState
}

sealed interface DeepThinkUiState {
    data object Idle : DeepThinkUiState
    data object Loading : DeepThinkUiState
    data class Streaming(val text: String) : DeepThinkUiState
    data class Success(val text: String) : DeepThinkUiState
    data class Error(val message: String) : DeepThinkUiState
}

sealed interface GeminiConnectionState {
    data object Idle : GeminiConnectionState
    data object Checking : GeminiConnectionState
    data object Ready : GeminiConnectionState
    data class Error(val message: String) : GeminiConnectionState
}

sealed interface LiveVoiceUiState {
    data object Disconnected : LiveVoiceUiState
    data object Connecting : LiveVoiceUiState
    data class Connected(val lastToolEvent: String = "") : LiveVoiceUiState
    data class Error(val message: String) : LiveVoiceUiState
}

@HiltViewModel
class AiStudioViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val aiRepository: AiAutomationRepository,
    private val ruleRepository: AutomationRuleRepository,
    private val oemManager: OemCompatibilityManager,
    private val pcmPlayer: PcmAudioPlayer
) : ViewModel() {

    companion object {
        private const val TAG = "AiStudioViewModel"
    }

    val isGeminiConfigured = FirebaseApp.getApps(appContext).any { it.name == FirebaseApp.DEFAULT_APP_NAME }

    private val _geminiConnection = MutableStateFlow<GeminiConnectionState>(GeminiConnectionState.Idle)
    val geminiConnection = _geminiConnection.asStateFlow()

    fun checkGeminiConnection(isArabic: Boolean) {
        if (!isGeminiConfigured || _geminiConnection.value == GeminiConnectionState.Checking) return
        _geminiConnection.value = GeminiConnectionState.Checking
        viewModelScope.launch {
            try {
                withTimeout(15_000L) { FirebaseAppCheck.getInstance().getAppCheckToken(true).await() }
            } catch (e: CancellationException) {
                if (e !is TimeoutCancellationException) throw e
                _geminiConnection.value = GeminiConnectionState.Error(appCheckMessage(isArabic))
                return@launch
            } catch (e: Exception) {
                Log.w(TAG, "App Check did not issue a token: ${e.javaClass.simpleName}")
                _geminiConnection.value = GeminiConnectionState.Error(appCheckMessage(isArabic))
                return@launch
            }
            try {
                aiRepository.checkTextConnection()
                _geminiConnection.value = GeminiConnectionState.Ready
            } catch (e: CancellationException) {
                if (e !is TimeoutCancellationException) throw e
                _geminiConnection.value = GeminiConnectionState.Error(
                    if (isArabic) "انتهت مهلة الاتصال بـ Gemini. جرّب مجددًا."
                    else "Gemini timed out. Try again."
                )
            } catch (e: Exception) {
                Log.w(TAG, "Gemini connection check failed: ${e.javaClass.simpleName}")
                _geminiConnection.value = GeminiConnectionState.Error(cloudError(e, isArabic))
            }
        }
    }

    private fun appCheckMessage(arabic: Boolean) = if (arabic) {
        "تعذّر التحقق من نسخة مدار لدى Firebase."
    } else {
        "Firebase could not verify this build of Madar."
    }

    private fun cloudError(error: Exception, arabic: Boolean): String {
        val rejected = generateSequence<Throwable>(error) { it.cause }
            .take(8)
            .any { it.message?.let { msg ->
                msg.contains("App Check", ignoreCase = true) || msg.contains("AppCheck", ignoreCase = true)
            } == true }
        return if (rejected) appCheckMessage(arabic)
        else if (arabic) "تعذّر الاتصال بـ Gemini. جرّب فحص الاتصال من المساعد."
        else "Could not reach Gemini. Run the connection check in the assistant."
    }

    private val _promptText = MutableStateFlow("")
    val promptText: StateFlow<String> = _promptText.asStateFlow()

    private val _ruleAiState = MutableStateFlow<RuleAiState>(RuleAiState.Idle)
    val ruleAiState: StateFlow<RuleAiState> = _ruleAiState.asStateFlow()

    private val _isSpeakingTts = MutableStateFlow(false)
    val isSpeakingTts: StateFlow<Boolean> = _isSpeakingTts.asStateFlow()

    private val _ttsError = MutableStateFlow<String?>(null)
    val ttsError: StateFlow<String?> = _ttsError.asStateFlow()

    private val _deepThinkState = MutableStateFlow<DeepThinkUiState>(DeepThinkUiState.Idle)
    val deepThinkState: StateFlow<DeepThinkUiState> = _deepThinkState.asStateFlow()

    private val _liveVoiceState = MutableStateFlow<LiveVoiceUiState>(LiveVoiceUiState.Disconnected)
    val liveVoiceState: StateFlow<LiveVoiceUiState> = _liveVoiceState.asStateFlow()

    private var deepThinkJob: Job? = null
    private var liveConnectJob: Job? = null

    @OptIn(PublicPreviewAPI::class)
    private var liveSession: LiveSession? = null
    private var cachedInstalledApps: List<InstalledAppInfo> = emptyList()

    fun updatePromptText(text: String) {
        _promptText.value = text
    }

    fun updateInstalledApps(apps: List<InstalledAppInfo>) {
        cachedInstalledApps = apps
    }

    fun generateRule(installedApps: List<InstalledAppInfo>, isArabic: Boolean, useGemini: Boolean) {
        val input = _promptText.value.trim()
        if (input.isEmpty() || _ruleAiState.value == RuleAiState.Loading) return
        cachedInstalledApps = installedApps

        _ruleAiState.value = RuleAiState.Loading
        viewModelScope.launch {
            if (!isGeminiConfigured || !useGemini) {
                _ruleAiState.value = localFallback(input, installedApps, isArabic)
                return@launch
            }

            try {
                withTimeout(7_000L) { FirebaseAppCheck.getInstance().getAppCheckToken(false).await() }
            } catch (e: CancellationException) {
                if (e !is TimeoutCancellationException) throw e
                fallBackFromGemini(input, installedApps, isArabic, appCheckMessage(isArabic))
                return@launch
            } catch (e: Exception) {
                Log.w(TAG, "Gemini verification unavailable: ${e.javaClass.simpleName}")
                fallBackFromGemini(input, installedApps, isArabic, appCheckMessage(isArabic))
                return@launch
            }

            try {
                _ruleAiState.value = RuleAiState.Success(aiRepository.generateRuleFromNaturalLanguage(input, installedApps))
                _geminiConnection.value = GeminiConnectionState.Ready
            } catch (e: CancellationException) {
                if (e !is TimeoutCancellationException) throw e
                val message = if (isArabic) "تأخّر رد Gemini." else "Gemini took too long."
                fallBackFromGemini(input, installedApps, isArabic, message)
            } catch (e: Exception) {
                Log.w(TAG, "Cloud rule generation unavailable: ${e.javaClass.simpleName}")
                fallBackFromGemini(input, installedApps, isArabic, cloudError(e, isArabic))
            }
        }
    }

    private fun fallBackFromGemini(input: String, apps: List<InstalledAppInfo>, arabic: Boolean, message: String) {
        _geminiConnection.value = GeminiConnectionState.Error(message)
        _ruleAiState.value = when (val local = localFallback(input, apps, arabic)) {
            is RuleAiState.Error -> RuleAiState.Error("$message ${local.message}")
            else -> local
        }
    }

    private fun localPromptHelp(arabic: Boolean): RuleAiState.Error = RuleAiState.Error(
        if (arabic) "جرّب: لما أفتح ChatGPT، خلّي السطوع ٤٠٪. اكتب النسبة بوضوح أو استخدم الإنشاء اليدوي."
        else "Try: Set brightness to 40% when I open ChatGPT. Enter an explicit percentage or use the manual editor."
    )

    private fun localFallback(input: String, apps: List<InstalledAppInfo>, arabic: Boolean): RuleAiState =
        LocalVpnRuleParser.parse(input, apps, arabic)
            ?.let { RuleAiState.Success(draft = it, isLocal = true) } ?: localPromptHelp(arabic)

    fun selectDraftVpn(app: InstalledAppInfo) {
        val state = _ruleAiState.value as? RuleAiState.Success ?: return
        if (!state.saving && app.isLikelyVpn) {
            _ruleAiState.value = state.copy(draft = state.draft.copy(selectedVpnApp = app), saveFailed = false)
        }
    }

    fun saveDraftRule(draft: GeneratedRuleDraft, onSaved: () -> Unit) {
        val state = _ruleAiState.value as? RuleAiState.Success ?: return
        if (state.saving || state.draft != draft || !draft.canSave) return
        val vpn = draft.selectedVpnApp
        val targets = draft.matchedTargetApps.map { it.packageName }
        _ruleAiState.value = state.copy(saving = true, saveFailed = false)

        viewModelScope.launch {
            try {
                ruleRepository.saveRule(
                    AutomationRule(
                        ruleName = draft.ruleName,
                        targetAppPackages = targets,
                        vpnAppPackage = vpn?.packageName.orEmpty(),
                        vpnAppLabel = vpn?.label.orEmpty(),
                        targetBrightnessPercent = draft.brightnessPercent,
                        targetMediaVolumePercent = draft.mediaVolumePercent,
                        enableDndOnOpen = draft.enableDnd,
                        connectOnOpen = draft.connectOnOpen,
                        disconnectOnClose = draft.disconnectOnClose,
                        autoReturnToTarget = draft.autoReturnToTarget,
                        isEnabled = true,
                        delayMs = draft.delayMs,
                        strategy = draft.strategy
                    )
                )
                _ruleAiState.value = RuleAiState.Idle
                _promptText.value = ""
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not save routine draft", e)
                _ruleAiState.value = state.copy(saveFailed = true)
            }
        }
    }

    fun speakText(text: String, isArabic: Boolean) {
        if (text.isBlank()) return
        viewModelScope.launch {
            _ttsError.value = null
            _isSpeakingTts.value = true
            try {
                val pcmData = aiRepository.synthesizeSpeechPcm(text)
                pcmPlayer.playPcm(pcmData) {
                    _isSpeakingTts.value = false
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "TTS timed out", e)
                _isSpeakingTts.value = false
                _ttsError.value = if (isArabic) "انتهت مهلة القراءة الصوتية." else "Speech synthesis timed out."
            } catch (e: CancellationException) {
                _isSpeakingTts.value = false
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "TTS failed", e)
                _isSpeakingTts.value = false
                _ttsError.value = cloudError(e, isArabic)
            }
        }
    }

    fun stopSpeaking() {
        pcmPlayer.stop()
        _isSpeakingTts.value = false
    }

    fun analyzeWithHighThinking(question: String, isArabic: Boolean) {
        if (question.isBlank()) return
        deepThinkJob?.cancel()
        deepThinkJob = viewModelScope.launch {
            _deepThinkState.value = DeepThinkUiState.Loading
            val health = oemManager.inspectDeviceHealth()
            val contextSummary = "Manufacturer=${health.manufacturer}, Model=${health.model}, " +
                "SDK=${health.androidVersion}, OEM=${health.oemFamily}, " +
                "Accessibility=${health.isAccessibilityEnabled}, " +
                "IgnoreBatteryOpt=${health.isIgnoringBatteryOptimization}, " +
                "Notifications=${health.isNotificationsGranted}"
            var lastText = ""
            try {
                aiRepository.streamDeepCompatibilityAnalysis(question, contextSummary).collect { partial ->
                    lastText = partial
                    _deepThinkState.value = DeepThinkUiState.Streaming(partial)
                }
                _deepThinkState.value = DeepThinkUiState.Success(lastText)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Deep analysis timed out", e)
                _deepThinkState.value = DeepThinkUiState.Error(if (isArabic) "انتهت مهلة التحليل." else "Analysis timed out.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deep analysis failed", e)
                _deepThinkState.value = DeepThinkUiState.Error(cloudError(e, isArabic))
            }
        }
    }

    @OptIn(PublicPreviewAPI::class)
    fun startLiveConversation(installedApps: List<InstalledAppInfo>, isArabic: Boolean) {
        if (liveConnectJob?.isActive == true || liveSession != null) return
        cachedInstalledApps = installedApps
        _liveVoiceState.value = LiveVoiceUiState.Connecting
        liveConnectJob = viewModelScope.launch {
            var opened: LiveSession? = null
            try {
                val rules = ruleRepository.getAllRulesSync()
                val session = aiRepository.createLiveModel(rules, isArabic).connect()
                opened = session
                if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    throw SecurityException("Microphone permission is required.")
                }
                session.startAudioConversation(::handleLiveFunctionCall)
                liveSession = session
                _liveVoiceState.value = LiveVoiceUiState.Connected()
            } catch (e: CancellationException) {
                throw e
            } catch (_: SecurityException) {
                _liveVoiceState.value = LiveVoiceUiState.Error(
                    if (isArabic) "اسمح بالميكروفون لبدء المحادثة." else "Allow microphone access to start the conversation."
                )
            } catch (e: Exception) {
                Log.e(TAG, "Live API connection failed", e)
                _liveVoiceState.value = LiveVoiceUiState.Error(cloudError(e, isArabic))
            } finally {
                val failedSession = opened
                if (failedSession != null && liveSession !== failedSession) {
                    withContext(NonCancellable) { runCatching { failedSession.close() } }
                }
            }
        }
    }

    @OptIn(PublicPreviewAPI::class)
    fun stopLiveConversation() {
        liveConnectJob?.cancel()
        val session = liveSession
        liveSession = null
        _liveVoiceState.value = LiveVoiceUiState.Disconnected
        if (session != null) viewModelScope.launch {
            withContext(NonCancellable) {
                runCatching { session.stopAudioConversation() }
                runCatching { session.close() }
            }
        }
    }

    fun stopMicrophone() {
        if (_liveVoiceState.value == LiveVoiceUiState.Connecting || _liveVoiceState.value is LiveVoiceUiState.Connected) {
            stopLiveConversation()
        }
    }

    private fun handleLiveFunctionCall(functionCall: FunctionCallPart): FunctionResponsePart {
        return when (functionCall.name) {
            "create_automation_rule" -> {
                val ruleName = functionCall.args["rule_name"]?.jsonPrimitive?.contentOrNull
                    ?: "Voice VPN Rule"
                val targetAppHint = functionCall.args["target_app"]?.jsonPrimitive?.contentOrNull
                    .orEmpty()
                val vpnHint = functionCall.args["vpn_app"]?.jsonPrimitive?.contentOrNull
                    ?: "auto"

                val matchedTarget = aiRepository.findBestAppMatch(
                    targetAppHint,
                    cachedInstalledApps.filter { !it.isLikelyVpn }
                )
                val vpnApps = cachedInstalledApps.filter { it.isLikelyVpn }
                val matchedVpn = if (vpnHint.equals("auto", ignoreCase = true)) {
                    vpnApps.firstOrNull()
                } else {
                    aiRepository.findBestAppMatch(vpnHint, vpnApps) ?: vpnApps.firstOrNull()
                }

                if (matchedTarget != null && matchedVpn != null) {
                    runBlocking {
                        ruleRepository.saveRule(
                            AutomationRule(
                                ruleName = ruleName,
                                targetAppPackages = listOf(matchedTarget.packageName),
                                vpnAppPackage = matchedVpn.packageName,
                                vpnAppLabel = matchedVpn.label,
                                strategy = VpnExecutionStrategy.SMART_UI_CLICK
                            )
                        )
                    }
                    _liveVoiceState.value = LiveVoiceUiState.Connected(
                        "Created rule '$ruleName' (${matchedTarget.label} -> ${matchedVpn.label})"
                    )
                    FunctionResponsePart(
                        functionCall.name,
                        JsonObject(
                            mapOf(
                                "success" to JsonPrimitive(true),
                                "message" to JsonPrimitive("Saved rule $ruleName for ${matchedTarget.label}")
                            )
                        )
                    )
                } else {
                    FunctionResponsePart(
                        functionCall.name,
                        JsonObject(
                            mapOf(
                                "success" to JsonPrimitive(false),
                                "message" to JsonPrimitive("Could not match installed target or VPN app on this device.")
                            )
                        )
                    )
                }
            }

            "toggle_rule" -> {
                val ruleName = functionCall.args["rule_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val enabled = functionCall.args["enabled"]?.jsonPrimitive?.booleanOrNull ?: true
                val updatedName = runBlocking {
                    val rule = ruleRepository.getRuleByNameIgnoreCase(ruleName)
                        ?: ruleRepository.getAllRulesSync().firstOrNull {
                            it.ruleName.contains(ruleName, ignoreCase = true)
                        }
                    if (rule != null) {
                        ruleRepository.setRuleEnabled(rule.id, enabled)
                        rule.ruleName
                    } else {
                        null
                    }
                }
                if (updatedName != null) {
                    _liveVoiceState.value = LiveVoiceUiState.Connected(
                        "${if (enabled) "Enabled" else "Disabled"} '$updatedName'"
                    )
                    FunctionResponsePart(
                        functionCall.name,
                        JsonObject(
                            mapOf(
                                "success" to JsonPrimitive(true),
                                "ruleName" to JsonPrimitive(updatedName),
                                "enabled" to JsonPrimitive(enabled)
                            )
                        )
                    )
                } else {
                    FunctionResponsePart(
                        functionCall.name,
                        JsonObject(mapOf("success" to JsonPrimitive(false)))
                    )
                }
            }

            "check_device_health" -> {
                val h = oemManager.inspectDeviceHealth()
                _liveVoiceState.value = LiveVoiceUiState.Connected(
                    "Checked ${h.manufacturer}: Accessibility=${h.isAccessibilityEnabled}, BatteryUnrestricted=${h.isIgnoringBatteryOptimization}"
                )
                FunctionResponsePart(
                    functionCall.name,
                    JsonObject(
                        mapOf(
                            "manufacturer" to JsonPrimitive(h.manufacturer),
                            "accessibilityEnabled" to JsonPrimitive(h.isAccessibilityEnabled),
                            "batteryOptimizationIgnored" to JsonPrimitive(h.isIgnoringBatteryOptimization),
                            "notificationsGranted" to JsonPrimitive(h.isNotificationsGranted)
                        )
                    )
                )
            }

            else -> FunctionResponsePart(
                functionCall.name,
                JsonObject(mapOf("error" to JsonPrimitive("Unknown tool")))
            )
        }
    }

    @OptIn(PublicPreviewAPI::class)
    override fun onCleared() {
        super.onCleared()
        pcmPlayer.stop()
        val session = liveSession
        liveSession = null
        if (session != null) {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                runCatching { session.close() }
            }
        }
    }
}
