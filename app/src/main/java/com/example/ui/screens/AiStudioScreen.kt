package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.CloudSync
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
    val focusManager = LocalFocusManager.current
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var useGemini by rememberSaveable { mutableStateOf(false) }
    var dictationUnavailable by rememberSaveable { mutableStateOf(false) }
    val dictate = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let(viewModel::updatePromptText)
        }
    }
    var submittedPrompt by rememberSaveable { mutableStateOf("") }
    val shortcutListState = rememberLazyListState()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val cloudAvailable = viewModel.isGeminiConfigured
    val currentTab = if (cloudAvailable) selectedTab else 0

    val promptText by viewModel.promptText.collectAsStateWithLifecycle()
    val ruleAiState by viewModel.ruleAiState.collectAsStateWithLifecycle()
    val isSpeakingTts by viewModel.isSpeakingTts.collectAsStateWithLifecycle()
    val ttsError by viewModel.ttsError.collectAsStateWithLifecycle()
    val deepThinkState by viewModel.deepThinkState.collectAsStateWithLifecycle()
    val liveVoiceState by viewModel.liveVoiceState.collectAsStateWithLifecycle()
    val geminiConnection by viewModel.geminiConnection.collectAsStateWithLifecycle()

    LaunchedEffect(ruleAiState, currentTab) {
        if (currentTab == 0 && ruleAiState is RuleAiState.Loading) {
            shortcutListState.scrollToItem(0)
        }
    }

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
        modifier = modifier.fillMaxSize().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (cloudAvailable && !(keyboardOpen && currentTab == 0)) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background,
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(strings.aiTabRuleCreator, maxLines = 2) },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(strings.aiTabLiveVoice, maxLines = 2) },
                    icon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(strings.aiTabDeepDiagnosis, maxLines = 2) },
                    icon = { Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }
        }

        val voiceListState = rememberLazyListState()
        val analysisListState = rememberLazyListState()
        LazyColumn(
            state = when (currentTab) {
                0 -> shortcutListState
                1 -> voiceListState
                else -> analysisListState
            },
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 720.dp)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (currentTab) {
                0 -> {
                    if (ruleAiState is RuleAiState.Idle) {
                        item(key = "shortcut_start") {
                            ShortcutStartCard(
                                onUseExample = viewModel::updatePromptText
                            )
                        }
                    } else if (submittedPrompt.isNotBlank()) {
                        item(key = "submitted_request") {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.widthIn(max = 500.dp)
                                ) {
                                    Text(submittedPrompt, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                                }
                            }
                        }
                    }
                    if (cloudAvailable && !keyboardOpen) {
                        item(key = "shortcut_mode") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !useGemini,
                                    onClick = { useGemini = false },
                                    label = { Text(if (strings.isArabic) "محلي" else "On device") }
                                )
                                FilterChip(
                                    selected = useGemini,
                                    onClick = { useGemini = true },
                                    label = { Text("Gemini") }
                                )
                            }
                        }
                    }
                    item(key = "rule_result") {
                        RuleResult(
                            cloudAvailable = cloudAvailable,
                            vpnApps = installedApps.filter { it.isLikelyVpn },
                            onPickVpn = viewModel::selectDraftVpn,
                            ruleAiState = ruleAiState,
                            isSpeakingTts = isSpeakingTts,
                            ttsError = ttsError,
                            onSaveDraft = { draft ->
                                viewModel.saveDraftRule(draft, onRuleSaved)
                            },
                            onSpeak = { text ->
                                if (isSpeakingTts) viewModel.stopSpeaking()
                                else viewModel.speakText(text, strings.isArabic)
                            }
                        )
                    }
                    item(key = "manual_shortcut") {
                        TextButton(onClick = onOpenManualEditor) {
                            Text(if (strings.isArabic) "إنشاء يدوي" else "Create manually")
                        }
                    }
                    if (cloudAvailable && ruleAiState is RuleAiState.Idle) {
                        item(key = "app_actions_card") { AssistantActions() }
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
                            onAnalyze = { viewModel.analyzeWithHighThinking(it, strings.isArabic) },
                            onSpeak = { text ->
                                if (isSpeakingTts) viewModel.stopSpeaking()
                                else viewModel.speakText(text, strings.isArabic)
                            }
                        )
                    }
                }
            }
            if (cloudAvailable) {
                item(key = "gemini_connection") {
                    GeminiConnectionAction(
                        state = geminiConnection,
                        onCheck = { viewModel.checkGeminiConnection(strings.isArabic) }
                    )
                }
            }
        }

        if (currentTab == 0) {
            ShortcutComposer(
                prompt = promptText,
                onPromptChange = viewModel::updatePromptText,
                dictationUnavailable = dictationUnavailable,
                generating = ruleAiState is RuleAiState.Loading,
                useGemini = cloudAvailable && useGemini,
                sendEnabled = !isLoadingApps && promptText.isNotBlank() && ruleAiState !is RuleAiState.Loading &&
                    (ruleAiState as? RuleAiState.Success)?.saving != true,
                onToggleMic = {
                    try {
                        dictationUnavailable = false
                        dictate.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (strings.isArabic) "ar" else "en")
                            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                        })
                    } catch (_: ActivityNotFoundException) {
                        dictationUnavailable = true
                    }
                },
                onSend = {
                    submittedPrompt = promptText.trim()
                    focusManager.clearFocus()
                    viewModel.generateRule(installedApps, strings.isArabic, useGemini)
                },
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun ShortcutStartCard(onUseExample: (String) -> Unit) {
    val strings = LocalAppStrings.current
    val example = if (strings.isArabic) "شغّل VPN لما أفتح ChatGPT وافصله لما أطلع"
        else "Connect VPN when I open ChatGPT and disconnect when I leave"
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            if (strings.isArabic) "روتين جديد" else "New routine",
            style = MaterialTheme.typography.titleLarge
        )
        OutlinedButton(onClick = { onUseExample(example) }, modifier = Modifier.fillMaxWidth()) {
            Text(example)
        }
    }
}

@Composable
private fun ShortcutComposer(
    prompt: String,
    onPromptChange: (String) -> Unit,
    dictationUnavailable: Boolean,
    generating: Boolean,
    useGemini: Boolean,
    sendEnabled: Boolean,
    onToggleMic: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val colors = MaterialTheme.colorScheme
    val glow by animateFloatAsState(if (generating) 1f else .25f, label = "composer_glow")
    val tint = colors.primary
    Surface(
        modifier = modifier,
        color = colors.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(Modifier.padding(6.dp)) {
            OutlinedTextField(
                value = prompt,
                onValueChange = onPromptChange,
                placeholder = { Text(if (strings.isArabic) "اكتب شو بدك يعمل الروتين" else "Describe your routine") },
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth().testTag("ai_rule_prompt_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = onToggleMic,
                    enabled = !generating,
                    modifier = Modifier.size(48.dp).testTag("ai_mic_transcribe_btn")
                ) {
                    Icon(Icons.Default.Mic, contentDescription = if (strings.isArabic) "إملاء الهاتف" else "Phone dictation")
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onSend,
                    enabled = sendEnabled,
                    modifier = Modifier.testTag("ai_generate_rule_btn")
                ) {
                    if (generating) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(when {
                        generating -> strings.aiGenerating
                        useGemini -> if (strings.isArabic) "إرسال إلى Gemini" else "Ask Gemini"
                        else -> if (strings.isArabic) "إنشاء محلي" else "Build on device"
                    })
                }
            }
            Canvas(Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(2.dp)) {
                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, tint.copy(alpha = glow), Color.Transparent)))
            }
            if (dictationUnavailable) {
                Text(
                    if (strings.isArabic) "ما في خدمة إملاء على الهاتف. اكتب الطلب أو استخدم إملاء لوحة المفاتيح."
                    else "Phone dictation is unavailable. Type the request or use keyboard dictation.",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun GeminiConnectionAction(state: GeminiConnectionState, onCheck: () -> Unit) {
    val strings = LocalAppStrings.current
    Column(Modifier.fillMaxWidth()) {
        TextButton(
            onClick = onCheck,
            enabled = state != GeminiConnectionState.Checking,
            modifier = Modifier.testTag("gemini_connection_check")
        ) {
            Icon(
                if (state == GeminiConnectionState.Ready) Icons.Default.CheckCircleOutline else Icons.Default.CloudSync,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(if (strings.isArabic) "فحص اتصال Gemini" else "Check Gemini connection")
        }
        val message = when (state) {
            GeminiConnectionState.Idle -> null
            GeminiConnectionState.Checking -> if (strings.isArabic) "جارٍ فحص الاتصال…" else "Checking connection…"
            GeminiConnectionState.Ready -> if (strings.isArabic) "نجح اختبار Gemini." else "Gemini responded to the test."
            is GeminiConnectionState.Error -> state.message
        }
        if (message != null) {
            Text(
                text = message,
                modifier = Modifier.padding(horizontal = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
                color = if (state is GeminiConnectionState.Error) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AssistantActions() {
    val strings = LocalAppStrings.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column {
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (strings.isArabic) "الأوامر الصوتية على الجهاز" else "On-device voice commands")
        }
        if (expanded) AppActionsGuideCard()
    }
}

@Composable
private fun RuleResult(
    cloudAvailable: Boolean,
    vpnApps: List<InstalledAppInfo>,
    onPickVpn: (InstalledAppInfo) -> Unit,
    ruleAiState: RuleAiState,
    isSpeakingTts: Boolean,
    ttsError: String?,
    onSaveDraft: (com.example.ai.GeneratedRuleDraft) -> Unit,
    onSpeak: (String) -> Unit
) {
    val strings = LocalAppStrings.current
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
                        Text(
                            if (ruleAiState.isLocal) {
                                if (strings.isArabic) "معاينة محلية" else "On-device preview"
                            } else strings.aiDraftPreviewTitle,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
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
                    draft.brightnessPercent?.let { value ->
                        Text(if (strings.isArabic) "السطوع $value٪" else "Brightness $value%")
                    }
                    draft.mediaVolumePercent?.let { value ->
                        Text(if (strings.isArabic) "صوت الوسائط $value٪" else "Media volume $value%")
                    }
                    if (draft.enableDnd) Text(if (strings.isArabic) "تفعيل عدم الإزعاج" else "Enable Do Not Disturb")
                    if (draft.requiresVpn && vpnApps.isEmpty() && draft.selectedVpnApp == null) {
                        Text(if (strings.isArabic) "ما ظهر تطبيق VPN مثبت. اختره من المحرّر اليدوي إذا كان مثبتًا."
                            else "No VPN app was detected. Use the manual editor to pick one if installed.")
                    } else if (draft.requiresVpn) {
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

                    Button(
                        onClick = { onSaveDraft(draft) },
                        enabled = draft.canSave && !ruleAiState.saving,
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

@Composable
private fun LiveVoiceTabContent(
    liveVoiceState: LiveVoiceUiState,
    onStartLive: () -> Unit,
    onStopLive: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isConnected = liveVoiceState is LiveVoiceUiState.Connected
    val isConnecting = liveVoiceState is LiveVoiceUiState.Connecting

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
                    .size(72.dp)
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
                    modifier = Modifier.size(32.dp)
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
