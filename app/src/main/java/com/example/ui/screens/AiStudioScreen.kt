package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.apps.InstalledAppInfo
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.StatusConnected
import com.example.ui.viewmodel.AiStudioViewModel
import com.example.ui.viewmodel.DeepThinkUiState
import com.example.ui.viewmodel.GeminiConnectionState
import com.example.ui.viewmodel.LiveVoiceUiState
import com.example.ui.viewmodel.RuleAiState
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiStudioScreen(
    viewModel: AiStudioViewModel,
    installedApps: List<InstalledAppInfo>,
    isLoadingApps: Boolean,
    onOpenManualEditor: () -> Unit,
    onRuleSaved: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val cloudAvailable = viewModel.isGeminiConfigured
    val currentTab = if (cloudAvailable) selectedTab else 0

    val promptText by viewModel.promptText.collectAsStateWithLifecycle()
    val ruleAiState by viewModel.ruleAiState.collectAsStateWithLifecycle()
    val isRecordingMic by viewModel.isRecordingMic.collectAsStateWithLifecycle()
    val isTranscribing by viewModel.isTranscribing.collectAsStateWithLifecycle()
    val transcriptionError by viewModel.transcriptionError.collectAsStateWithLifecycle()
    val isSpeakingTts by viewModel.isSpeakingTts.collectAsStateWithLifecycle()
    val ttsError by viewModel.ttsError.collectAsStateWithLifecycle()
    val deepThinkState by viewModel.deepThinkState.collectAsStateWithLifecycle()
    val liveVoiceState by viewModel.liveVoiceState.collectAsStateWithLifecycle()
    val geminiConnection by viewModel.geminiConnection.collectAsStateWithLifecycle()

    var pendingMicAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingMicAction?.invoke()
        }
        pendingMicAction = null
    }

    fun runWithMicPermission(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pendingMicAction = action
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (cloudAvailable) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                modifier = Modifier.widthIn(max = 720.dp)
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(strings.aiTabRuleCreator, maxLines = 1) },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(strings.aiTabLiveVoice, maxLines = 1) },
                    icon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(strings.aiTabDeepDiagnosis, maxLines = 1) },
                    icon = { Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (cloudAvailable) {
                item(key = "gemini_connection") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = { viewModel.checkGeminiConnection(strings.isArabic) },
                            enabled = geminiConnection != GeminiConnectionState.Checking,
                            modifier = Modifier.testTag("gemini_connection_check")
                        ) {
                            Text(if (strings.isArabic) "فحص اتصال Gemini" else "Check Gemini connection")
                        }
                        val state = geminiConnection
                        val message = when (state) {
                            GeminiConnectionState.Idle -> null
                            GeminiConnectionState.Checking -> if (strings.isArabic) "جارٍ فحص الاتصال…" else "Checking connection…"
                            GeminiConnectionState.Ready -> if (strings.isArabic) "Gemini ردّ على اختبار النص." else "Gemini responded to the text test."
                            is GeminiConnectionState.Error -> state.message
                        }
                        if (message != null) {
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state is GeminiConnectionState.Error) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            when (currentTab) {
                0 -> {
                    item(key = "rule_creator_card") {
                        RuleCreatorTabContent(
                            promptText = promptText,
                            cloudAvailable = cloudAvailable,
                            isLoadingApps = isLoadingApps,
                            vpnApps = installedApps.filter { it.isLikelyVpn },
                            onPickVpn = viewModel::selectDraftVpn,
                            onOpenManualEditor = onOpenManualEditor,
                            onPromptChange = viewModel::updatePromptText,
                            isRecordingMic = isRecordingMic,
                            isTranscribing = isTranscribing,
                            transcriptionError = transcriptionError,
                            ruleAiState = ruleAiState,
                            isSpeakingTts = isSpeakingTts,
                            ttsError = ttsError,
                            onToggleMic = {
                                if (isRecordingMic) {
                                    viewModel.stopAndTranscribe(strings.isArabic)
                                } else {
                                    runWithMicPermission { viewModel.startVoiceDictation() }
                                }
                            },
                            onGenerate = { viewModel.generateRule(installedApps, strings.isArabic) },
                            onSaveDraft = { draft ->
                                viewModel.saveDraftRule(draft, onRuleSaved)
                            },
                            onSpeak = { text ->
                                if (isSpeakingTts) viewModel.stopSpeaking()
                                else viewModel.speakText(text)
                            }
                        )
                    }
                    if (cloudAvailable) {
                        item(key = "app_actions_card") { AppActionsGuideCard() }
                    }
                }
                1 -> {
                    item(key = "live_voice_card") {
                        LiveVoiceTabContent(
                            liveVoiceState = liveVoiceState,
                            onStartLive = {
                                runWithMicPermission {
                                    viewModel.startLiveConversation(installedApps, strings.isArabic)
                                }
                            },
                            onStopLive = viewModel::stopLiveConversation
                        )
                    }
                }
                else -> {
                    item(key = "deep_think_card") {
                        DeepThinkTabContent(
                            deepThinkState = deepThinkState,
                            isSpeakingTts = isSpeakingTts,
                            ttsError = ttsError,
                            onAnalyze = viewModel::analyzeWithHighThinking,
                            onSpeak = { text ->
                                if (isSpeakingTts) viewModel.stopSpeaking()
                                else viewModel.speakText(text)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RuleCreatorTabContent(
    promptText: String,
    cloudAvailable: Boolean,
    isLoadingApps: Boolean,
    vpnApps: List<InstalledAppInfo>,
    onPickVpn: (InstalledAppInfo) -> Unit,
    onOpenManualEditor: () -> Unit,
    onPromptChange: (String) -> Unit,
    isRecordingMic: Boolean,
    isTranscribing: Boolean,
    transcriptionError: String?,
    ruleAiState: RuleAiState,
    isSpeakingTts: Boolean,
    ttsError: String?,
    onToggleMic: () -> Unit,
    onGenerate: () -> Unit,
    onSaveDraft: (com.example.ai.GeneratedRuleDraft) -> Unit,
    onSpeak: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = promptText,
                    onValueChange = onPromptChange,
                    label = { Text(if (cloudAvailable) strings.aiPromptLabel else if (strings.isArabic) "اوصف روتين VPN" else "Describe a VPN routine") },
                    placeholder = {
                        Text(if (cloudAvailable) strings.aiPromptPlaceholder else if (strings.isArabic) {
                            "شغّل VPN لما أفتح ChatGPT وافصله لما أطلع"
                        } else "Connect VPN when I open ChatGPT and disconnect when I leave")
                    },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_rule_prompt_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (cloudAvailable) {
                        FilledTonalButton(
                            onClick = onToggleMic,
                            colors = if (isRecordingMic) {
                                ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                )
                            } else {
                                ButtonDefaults.filledTonalButtonColors()
                            },
                            enabled = !isTranscribing,
                            modifier = Modifier.testTag("ai_mic_transcribe_btn")
                        ) {
                            Icon(
                                imageVector = if (isRecordingMic) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    isTranscribing -> strings.aiTranscribing
                                    isRecordingMic -> strings.aiStopRecording
                                    else -> strings.aiMicTranscribe
                                }
                            )
                        }
                    }

                    Button(
                        onClick = onGenerate,
                        enabled = !isLoadingApps && promptText.isNotBlank() && ruleAiState !is RuleAiState.Loading &&
                            (ruleAiState as? RuleAiState.Success)?.saving != true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_generate_rule_btn")
                    ) {
                        if (ruleAiState is RuleAiState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(strings.aiGenerating)
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (cloudAvailable) strings.aiGenerateRuleButton else if (strings.isArabic) "بناء الاختصار" else "Build shortcut")
                        }
                    }
                }

                if (!cloudAvailable) {
                    Text(
                        if (isLoadingApps) {
                            if (strings.isArabic) "جارٍ تحميل التطبيقات المثبّتة…" else "Loading installed apps…"
                        } else if (strings.isArabic) {
                            "إنشاء روتين فتح التطبيقات وفصل VPN عند الخروج يعمل محليًا. المحادثة والإملاء والتحليل تحتاج إعداد Gemini."
                        } else "App-triggered VPN routines work locally. Voice and analysis require Gemini setup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onOpenManualEditor) {
                        Text(if (strings.isArabic) "إنشاء يدوي" else "Create manually")
                    }
                }
                if (!transcriptionError.isNullOrBlank()) {
                    Text(
                        text = transcriptionError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        when (ruleAiState) {
            is RuleAiState.Error -> {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = ruleAiState.message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            is RuleAiState.Success -> {
                val draft = ruleAiState.draft
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.aiDraftPreviewTitle, style = MaterialTheme.typography.titleMedium)
                            if (cloudAvailable) {
                                OutlinedButton(
                                    onClick = {
                                        val spokenSummary = "${draft.ruleName}. ${draft.explanation}"
                                        onSpeak(spokenSummary)
                                    },
                                    modifier = Modifier.testTag("ai_tts_rule_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isSpeakingTts) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isSpeakingTts) strings.aiStopAudio else strings.aiSpeakRule)
                                }
                            }
                        }

                        Text(
                            text = draft.ruleName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (draft.explanation.isNotBlank()) {
                            Text(draft.explanation, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            text = "${strings.aiMatchedApps}: ${
                                draft.matchedTargetApps.joinToString(", ") { it.label }
                                    .ifBlank { draft.unmatchedTargetHints.joinToString(", ").ifBlank { "—" } }
                            }",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (draft.unmatchedTargetHints.isNotEmpty()) {
                            Text(
                                if (strings.isArabic) "تعذّر العثور على: ${draft.unmatchedTargetHints.joinToString()}"
                                else "Apps not found: ${draft.unmatchedTargetHints.joinToString()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (vpnApps.isEmpty() && draft.selectedVpnApp == null) {
                            Text(if (strings.isArabic) "ما ظهر تطبيق VPN مثبت. اختره من المحرّر اليدوي إذا كان مثبتًا."
                                else "No VPN app was detected. Use the manual editor to pick one if installed.")
                        } else {
                            var vpnMenuOpen by remember { mutableStateOf(false) }
                            Box {
                                OutlinedButton(onClick = { vpnMenuOpen = true }, enabled = vpnApps.isNotEmpty() && !ruleAiState.saving) {
                                    Text(draft.selectedVpnApp?.label
                                        ?: if (strings.isArabic) "اختر تطبيق VPN" else "Choose VPN app")
                                }
                                DropdownMenu(expanded = vpnMenuOpen, onDismissRequest = { vpnMenuOpen = false }) {
                                    vpnApps.forEach { app ->
                                        DropdownMenuItem(text = { Text(app.label) }, onClick = {
                                            vpnMenuOpen = false
                                            onPickVpn(app)
                                        })
                                    }
                                }
                            }
                        }
                        if (ruleAiState.saveFailed) {
                            Text(if (strings.isArabic) "تعذّر حفظ الروتين. جرّب مرة تانية." else "Could not save the routine. Try again.")
                        }
                        if (!ttsError.isNullOrBlank()) {
                            Text(ttsError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }

                        val canSave = draft.matchedTargetApps.isNotEmpty() && draft.selectedVpnApp != null
                        Button(
                            onClick = { onSaveDraft(draft) },
                            enabled = canSave && !ruleAiState.saving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_save_draft_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.aiSaveAndActivate)
                        }
                    }
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun LiveVoiceTabContent(
    liveVoiceState: LiveVoiceUiState,
    onStartLive: () -> Unit,
    onStopLive: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isConnected = liveVoiceState is LiveVoiceUiState.Connected
    val isConnecting = liveVoiceState is LiveVoiceUiState.Connecting

    val infiniteTransition = rememberInfiniteTransition(label = "live_orb")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isConnected) 1.18f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(strings.aiLiveTitle, style = MaterialTheme.typography.titleLarge)
            Text(
                strings.aiLiveSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Box(
                modifier = Modifier
                    .size(116.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(
                        if (isConnected) StatusConnected.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = if (isConnected) StatusConnected else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(52.dp)
                )
            }

            Text(
                text = when (liveVoiceState) {
                    is LiveVoiceUiState.Connected -> strings.aiLiveConnected
                    is LiveVoiceUiState.Connecting -> "..."
                    else -> strings.aiLiveDisconnected
                },
                style = MaterialTheme.typography.titleSmall,
                color = if (isConnected) StatusConnected else MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (liveVoiceState is LiveVoiceUiState.Connected && liveVoiceState.lastToolEvent.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = liveVoiceState.lastToolEvent,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (liveVoiceState is LiveVoiceUiState.Error) {
                Text(
                    text = liveVoiceState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (isConnected || isConnecting) {
                Button(
                    onClick = onStopLive,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_live_stop_btn")
                ) {
                    Icon(Icons.Default.CallEnd, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.aiLiveStop)
                }
            } else {
                Button(
                    onClick = onStartLive,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_live_start_btn")
                ) {
                    Icon(Icons.Default.RecordVoiceOver, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.aiLiveStart)
                }
            }
        }
    }
}

@Composable
private fun DeepThinkTabContent(
    deepThinkState: DeepThinkUiState,
    isSpeakingTts: Boolean,
    ttsError: String?,
    onAnalyze: (String) -> Unit,
    onSpeak: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var query by rememberSaveable { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(strings.aiDeepTitle, style = MaterialTheme.typography.titleMedium)
                Text(
                    strings.aiDeepSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = strings.aiDeepThinkingNote,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(strings.aiDeepPlaceholder) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_deep_query_input")
                )

                Button(
                    onClick = { onAnalyze(query) },
                    enabled = query.isNotBlank() && deepThinkState !is DeepThinkUiState.Loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_deep_analyze_btn")
                ) {
                    if (deepThinkState is DeepThinkUiState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(strings.aiDeepAnalyzeButton)
                }
            }
        }

        val answerText = when (deepThinkState) {
            is DeepThinkUiState.Streaming -> deepThinkState.text
            is DeepThinkUiState.Success -> deepThinkState.text
            else -> ""
        }

        AnimatedVisibility(visible = answerText.isNotBlank()) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(
                            onClick = { onSpeak(answerText) },
                            modifier = Modifier.testTag("ai_deep_tts_btn")
                        ) {
                            Icon(
                                imageVector = if (isSpeakingTts) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSpeakingTts) strings.aiStopAudio else strings.aiSpeakRule)
                        }
                    }
                    Text(answerText, style = MaterialTheme.typography.bodyMedium)
                    if (!ttsError.isNullOrBlank()) {
                        Text(ttsError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        if (deepThinkState is DeepThinkUiState.Error) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = deepThinkState.message,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun AppActionsGuideCard() {
    val strings = LocalAppStrings.current
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(strings.appActionsBannerTitle, style = MaterialTheme.typography.titleSmall)
            Text(
                strings.appActionsBannerDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "vpnflow://rule?rule_name=Telegram&action=toggle",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}
