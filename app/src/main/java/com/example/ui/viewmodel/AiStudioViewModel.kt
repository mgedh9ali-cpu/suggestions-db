package com.example.ui.viewmodel

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAutomationRepository
import com.example.ai.AudioRecorderHelper
import com.example.ai.GeneratedRuleDraft
import com.example.ai.LocalVpnRuleParser
import com.example.ai.PcmAudioPlayer
import com.example.automation.OemCompatibilityManager
import com.example.data.apps.InstalledAppInfo
import com.example.data.local.AutomationRule
import com.example.data.local.VpnExecutionStrategy
import com.example.data.repository.AutomationRuleRepository
import com.google.firebase.FirebaseApp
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
    data class Success(val draft: GeneratedRuleDraft, val saving: Boolean = false, val saveFailed: Boolean = false) : RuleAiState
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
    private val audioRecorder: AudioRecorderHelper,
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
                aiRepository.checkTextConnection()
                _geminiConnection.value = GeminiConnectionState.Ready
            } catch (_: TimeoutCancellationException) {
                _geminiConnection.value = GeminiConnectionState.Error(
                    if (isArabic) "انتهت مهلة الاتصال. تأكد من الإنترنت وحاول مجددًا."
                    else "Connection timed out. Check your internet connection and try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Gemini connection check failed: ${e.javaClass.simpleName}")
                _geminiConnection.value = GeminiConnectionState.Error(
                    if (isArabic) "تعذّر الاتصال بـ Gemini. تحقق من تفعيل Firebase AI Logic وإعداد App Check لهذا الإصدار."
                    else "Could not reach Gemini. Verify Firebase AI Logic and App Check for this build."
                )
            }
        }
    }

    private val _promptText = MutableStateFlow("")
    val promptText: StateFlow<String> = _promptText.asStateFlow()

    private val _ruleAiState = MutableStateFlow<RuleAiState>(RuleAiState.Idle)
    val ruleAiState: StateFlow<RuleAiState> = _ruleAiState.asStateFlow()

    private val _isRecordingMic = MutableStateFlow(false)
    val isRecordingMic: StateFlow<Boolean> = _isRecordingMic.asStateFlow()

    private val _isTranscribing = MutableStateFlow(false)
    val isTranscribing: StateFlow<Boolean> = _isTranscribing.asStateFlow()

    private val _transcriptionError = MutableStateFlow<String?>(null)
    val transcriptionError: StateFlow<String?> = _transcriptionError.asStateFlow()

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

    fun generateRule(installedApps: List<InstalledAppInfo>, isArabic: Boolean) {
        val input = _promptText.value.trim()
        if (input.isEmpty() || _ruleAiState.value == RuleAiState.Loading) return
        cachedInstalledApps = installedApps

        viewModelScope.launch {
            _ruleAiState.value = RuleAiState.Loading
            try {
                val draft = if (isGeminiConfigured) {
                    aiRepository.generateRuleFromNaturalLanguage(input, installedApps)
                } else {
                    LocalVpnRuleParser.parse(input, installedApps, isArabic)
                }
                _ruleAiState.value = if (draft != null) RuleAiState.Success(draft) else localPromptHelp(isArabic)
            } catch (e: CancellationException) {
                if (e !is TimeoutCancellationException) throw e
                _ruleAiState.value = localFallback(input, installedApps, isArabic)
            } catch (e: Exception) {
                Log.w(TAG, "Cloud rule generation unavailable", e)
                _ruleAiState.value = localFallback(input, installedApps, isArabic)
            }
        }
    }

    private fun localPromptHelp(arabic: Boolean): RuleAiState.Error = RuleAiState.Error(
        if (arabic) "اكتب مثلًا: شغّل VPN لما أفتح ChatGPT وافصله لما أطلع. للخيارات الأخرى استخدم إنشاء يدوي."
        else "Try: Connect VPN when I open ChatGPT and disconnect when I leave. Use the manual editor for other routines."
    )

    private fun localFallback(input: String, apps: List<InstalledAppInfo>, arabic: Boolean): RuleAiState =
        LocalVpnRuleParser.parse(input, apps, arabic)?.let { RuleAiState.Success(it) } ?: localPromptHelp(arabic)

    fun selectDraftVpn(app: InstalledAppInfo) {
        val state = _ruleAiState.value as? RuleAiState.Success ?: return
        if (!state.saving && app.isLikelyVpn) {
            _ruleAiState.value = state.copy(draft = state.draft.copy(selectedVpnApp = app), saveFailed = false)
        }
    }

    fun saveDraftRule(draft: GeneratedRuleDraft, onSaved: () -> Unit) {
        val state = _ruleAiState.value as? RuleAiState.Success ?: return
        if (state.saving || state.draft != draft) return
        val vpn = draft.selectedVpnApp ?: return
        val targets = draft.matchedTargetApps.map { it.packageName }
        if (targets.isEmpty()) return
        _ruleAiState.value = state.copy(saving = true, saveFailed = false)

        viewModelScope.launch {
            try {
                ruleRepository.saveRule(
                    AutomationRule(
                        ruleName = draft.ruleName,
                        targetAppPackages = targets,
                        vpnAppPackage = vpn.packageName,
                        vpnAppLabel = vpn.label,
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

    fun startVoiceDictation() {
        _transcriptionError.value = null
        val started = audioRecorder.startRecording()
        if (started) {
            _isRecordingMic.value = true
        } else {
            _transcriptionError.value = "Unable to initialize microphone recorder."
        }
    }

    fun stopAndTranscribe(isArabicPreferred: Boolean) {
        if (!_isRecordingMic.value) return
        _isRecordingMic.value = false
        viewModelScope.launch {
            _isTranscribing.value = true
            _transcriptionError.value = null
            try {
                val wavBytes = audioRecorder.stopAndGetWavBytes()
                if (wavBytes.size <= 44) {
                    _transcriptionError.value = "No audio captured. Please speak clearly and try again."
                } else {
                    val transcript = aiRepository.transcribeMicrophoneAudio(wavBytes, isArabicPreferred)
                    _promptText.value = transcript
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Audio transcription timed out", e)
                _transcriptionError.value = "Transcription timed out. Please try a shorter recording."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio transcription failed", e)
                _transcriptionError.value = e.localizedMessage ?: "Transcription failed."
            } finally {
                _isTranscribing.value = false
            }
        }
    }

    fun speakText(text: String) {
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
                _ttsError.value = "Speech synthesis timed out."
            } catch (e: CancellationException) {
                _isSpeakingTts.value = false
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "TTS failed", e)
                _isSpeakingTts.value = false
                _ttsError.value = e.localizedMessage ?: "Text-to-speech failed."
            }
        }
    }

    fun stopSpeaking() {
        pcmPlayer.stop()
        _isSpeakingTts.value = false
    }

    fun analyzeWithHighThinking(question: String) {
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
                _deepThinkState.value = DeepThinkUiState.Error("Analysis timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deep analysis failed", e)
                _deepThinkState.value = DeepThinkUiState.Error(e.localizedMessage ?: "Deep analysis failed.")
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
                _liveVoiceState.value = LiveVoiceUiState.Error(e.localizedMessage ?: "Failed to connect to Gemini Live.")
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
        if (_isRecordingMic.value) {
            _isRecordingMic.value = false
            audioRecorder.release()
        }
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
        audioRecorder.release()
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
