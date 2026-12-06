package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.apps.InstalledAppInfo
import com.example.data.local.AutomationRule
import com.example.data.local.TriggerType
import com.example.data.local.VpnExecutionStrategy
import com.example.data.share.WorkflowShareManager
import com.example.ui.components.SkeletonAppPickerRow
import com.example.ui.i18n.LocalAppStrings
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RuleEditorScreen(
    existingRule: AutomationRule?,
    installedApps: List<InstalledAppInfo>,
    isLoadingApps: Boolean = false,
    isSaving: Boolean = false,
    onSave: (AutomationRule) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    BackHandler(onBack = onBack)

    var ruleName by remember(existingRule) { mutableStateOf(existingRule?.ruleName ?: "") }
    var vpnExpanded by remember(existingRule) { mutableStateOf(!existingRule?.vpnAppPackage.isNullOrBlank()) }
    var triggerType by remember(existingRule) {
        mutableStateOf(existingRule?.let { TriggerType.fromKey(it.triggerType) } ?: TriggerType.MANUAL_SHORTCUT)
    }
    var scheduledHour by remember(existingRule) { mutableIntStateOf(existingRule?.scheduledHour ?: 22) }
    var scheduledMinute by remember(existingRule) { mutableIntStateOf(existingRule?.scheduledMinute ?: 0) }
    var selectedTargetPackages by remember(existingRule) {
        mutableStateOf(existingRule?.targetAppPackages?.toSet() ?: emptySet())
    }
    var selectedVpnPackage by remember(existingRule) {
        mutableStateOf(
            existingRule?.vpnAppPackage.orEmpty()
        )
    }
    var connectOnOpen by remember(existingRule) { mutableStateOf(existingRule?.connectOnOpen ?: true) }
    var disconnectOnClose by remember(existingRule) { mutableStateOf(existingRule?.disconnectOnClose ?: true) }
    var autoReturn by remember(existingRule) { mutableStateOf(existingRule?.autoReturnToTarget ?: true) }
    var delayMs by remember(existingRule) { mutableFloatStateOf((existingRule?.delayMs ?: 1500L).toFloat()) }
    var strategy by remember(existingRule) {
        mutableStateOf(existingRule?.strategy ?: VpnExecutionStrategy.SMART_UI_CLICK)
    }
    var wireGuardTunnel by remember(existingRule) { mutableStateOf(existingRule?.wireGuardTunnelName ?: "") }
    var recordedTapX by remember(existingRule) { mutableStateOf(existingRule?.recordedTapX) }
    var recordedTapY by remember(existingRule) { mutableStateOf(existingRule?.recordedTapY) }

    // Phase 3: Auto-Restore & Flashlight & Contextual Floating Bubble
    var autoRestoreState by remember(existingRule) { mutableStateOf(existingRule?.autoRestoreState ?: true) }
    var adjustBrightness by remember(existingRule) { mutableStateOf(existingRule?.targetBrightnessPercent != null) }
    var targetBrightnessPercent by remember(existingRule) {
        mutableIntStateOf(existingRule?.targetBrightnessPercent ?: 85)
    }
    var adjustVolume by remember(existingRule) { mutableStateOf(existingRule?.targetMediaVolumePercent != null) }
    var targetMediaVolumePercent by remember(existingRule) {
        mutableIntStateOf(existingRule?.targetMediaVolumePercent ?: 80)
    }
    var enableDndOnOpen by remember(existingRule) { mutableStateOf(existingRule?.enableDndOnOpen ?: false) }
    var toggleFlashlightOnOpen by remember(existingRule) {
        mutableStateOf(existingRule?.toggleFlashlightOnOpen ?: false)
    }
    var showFloatingBubble by remember(existingRule) { mutableStateOf(existingRule?.showFloatingBubble ?: false) }
    var floatingQuickReplyText by remember(existingRule) {
        mutableStateOf(existingRule?.floatingQuickReplyText ?: "")
    }

    var searchQuery by remember { mutableStateOf("") }
    var vpnSearchQuery by remember { mutableStateOf("") }
    var showValidationError by remember { mutableStateOf(false) }
    var showCalibrationDialog by remember { mutableStateOf(false) }

    val filteredTargetApps = remember(installedApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) installedApps
        else installedApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    val filteredVpnApps = remember(installedApps, vpnSearchQuery) {
        val q = vpnSearchQuery.trim().lowercase()
        val list = if (q.isEmpty()) installedApps
        else installedApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
        list.sortedByDescending { it.isLikelyVpn }
    }

    Scaffold(
        bottomBar = {
            Surface(tonalElevation = 2.dp, modifier = Modifier.imePadding()) {
                Box(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (showValidationError) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = when {
                                        ruleName.isBlank() -> if (strings.isArabic) "اكتب اسم الروتين." else "Enter a routine name."
                                        triggerType == TriggerType.APP_OPEN_CLOSE && selectedTargetPackages.isEmpty() ->
                                            if (strings.isArabic) "اختر تطبيقًا لتشغيل الروتين." else "Choose an app for this trigger."
                                        else -> if (strings.isArabic) "فعّل إجراءً واحدًا على الأقل." else "Enable at least one action."
                                    },
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Button(
                            enabled = !isSaving,
                            onClick = {
                                val isAppTrigger = triggerType == TriggerType.APP_OPEN_CLOSE
                                val vpnAction = selectedVpnPackage.isNotBlank() &&
                                    (triggerType == TriggerType.MANUAL_SHORTCUT || connectOnOpen || (isAppTrigger && disconnectOnClose))
                                val hasAnyAction = vpnAction || adjustBrightness || adjustVolume ||
                                    enableDndOnOpen || toggleFlashlightOnOpen || (isAppTrigger && showFloatingBubble)
                                val missingApps = triggerType == TriggerType.APP_OPEN_CLOSE && selectedTargetPackages.isEmpty()

                                if (ruleName.isBlank() || missingApps || !hasAnyAction) {
                                    showValidationError = true
                                    return@Button
                                }

                                val vpnLabel = if (selectedVpnPackage.isBlank()) {
                                    ""
                                } else {
                                    installedApps.firstOrNull { it.packageName == selectedVpnPackage }?.label
                                        ?: selectedVpnPackage
                                }

                                onSave(
                                    AutomationRule(
                                        id = existingRule?.id ?: 0L,
                                        ruleName = ruleName.trim(),
                                        triggerType = triggerType.key,
                                        scheduledHour = scheduledHour,
                                        scheduledMinute = scheduledMinute,
                                        targetAppPackages = selectedTargetPackages.toList(),
                                        vpnAppPackage = selectedVpnPackage,
                                        vpnAppLabel = vpnLabel,
                                        connectOnOpen = connectOnOpen && selectedVpnPackage.isNotBlank(),
                                        disconnectOnClose = isAppTrigger && disconnectOnClose && selectedVpnPackage.isNotBlank(),
                                        autoReturnToTarget = autoReturn && selectedVpnPackage.isNotBlank(),
                                        isEnabled = existingRule?.isEnabled ?: true,
                                        delayMs = delayMs.roundToInt().toLong(),
                                        strategy = strategy,
                                        recordedTapX = recordedTapX,
                                        recordedTapY = recordedTapY,
                                        wireGuardTunnelName = wireGuardTunnel.trim().ifBlank { null },
                                        autoRestoreState = autoRestoreState,
                                        targetBrightnessPercent = if (adjustBrightness) targetBrightnessPercent else null,
                                        enableDndOnOpen = enableDndOnOpen,
                                        targetMediaVolumePercent = if (adjustVolume) targetMediaVolumePercent else null,
                                        toggleFlashlightOnOpen = toggleFlashlightOnOpen,
                                        showFloatingBubble = isAppTrigger && showFloatingBubble,
                                        floatingQuickReplyText = floatingQuickReplyText.trim().ifBlank { null },
                                        createdAt = existingRule?.createdAt ?: System.currentTimeMillis()
                                    )
                                )
                            },
                            contentPadding = PaddingValues(vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_rule_button")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.saveRuleButton, style = MaterialTheme.typography.titleSmall)
                        }

                    }
                }
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if ((existingRule?.id ?: 0L) == 0L) strings.ruleEditorTitleNew else strings.ruleEditorTitleEdit
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("rule_editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                OutlinedTextField(
                    value = ruleName,
                    onValueChange = {
                        ruleName = it.take(WorkflowShareManager.MAX_RULE_NAME_LENGTH)
                        showValidationError = false
                    },
                    label = { Text(strings.ruleNameLabel) },
                    placeholder = { Text(strings.ruleNameHint) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_name_input")
                )

                Text(
                    if (strings.isArabic) "متى يبدأ؟" else "When it starts",
                    style = MaterialTheme.typography.titleLarge
                )
                TriggerSelectorCard(
                    triggerType = triggerType,
                    scheduledHour = scheduledHour,
                    scheduledMinute = scheduledMinute,
                    onSelectTrigger = {
                        triggerType = it
                        showValidationError = false
                    },
                    onHourChange = { scheduledHour = it },
                    onMinuteChange = { scheduledMinute = it }
                )

                if (triggerType == TriggerType.APP_OPEN_CLOSE) {
                    // 2. Target Apps Picker
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        shape = MaterialTheme.shapes.medium,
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
                                Text(strings.targetAppsSection, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    strings.selectedAppsCount(selectedTargetPackages.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text(strings.searchAppsHint) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Default.Close, contentDescription = null)
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("target_app_search")
                            )
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isLoadingApps && filteredTargetApps.isEmpty()) {
                                    items(count = 4, key = { "target_skel_$it" }, contentType = { "app_skeleton" }) {
                                        SkeletonAppPickerRow()
                                    }
                                } else {
                                    items(
                                        items = filteredTargetApps,
                                        key = { "target_${it.packageName}" },
                                        contentType = { "target_app_item" }
                                    ) { app ->
                                    val isChecked = selectedTargetPackages.contains(app.packageName)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                selectedTargetPackages = if (isChecked) {
                                                    selectedTargetPackages - app.packageName
                                                } else {
                                                    selectedTargetPackages + app.packageName
                                                }
                                                showValidationError = false
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        AppIconBadge(app)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                app.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                app.packageName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Checkbox(checked = isChecked, onCheckedChange = null)
                                    }
                                }
                                }
                            }
                        }
                    }

                }

                Text(
                    if (strings.isArabic) "ماذا ينفّذ؟" else "What it does",
                    style = MaterialTheme.typography.titleLarge
                )
                OutlinedButton(
                    onClick = { vpnExpanded = !vpnExpanded },
                    modifier = Modifier.fillMaxWidth().testTag("vpn_settings_toggle")
                ) {
                    Text(if (vpnExpanded) {
                        if (strings.isArabic) "إخفاء خيارات VPN" else "Hide VPN options"
                    } else {
                        if (strings.isArabic) "خيارات VPN" else "VPN options"
                    })
                }
                if (vpnExpanded) {
                    // 3. Optional VPN App Picker
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(strings.vpnAppSection, style = MaterialTheme.typography.titleMedium)
                            Text(
                                strings.recommendedVpns,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selectedVpnPackage.isBlank()) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                                    )
                                    .clickable {
                                        selectedVpnPackage = ""
                                        showValidationError = false
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RadioButton(selected = selectedVpnPackage.isBlank(), onClick = null)
                                Text(
                                    text = if (strings.isArabic) "بدون VPN (تعديل إعدادات / فلاش فقط)" else "No VPN (Settings / Flashlight only)",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            OutlinedTextField(
                                value = vpnSearchQuery,
                                onValueChange = { vpnSearchQuery = it },
                                placeholder = { Text(strings.searchAppsHint) },
                                leadingIcon = { Icon(Icons.Default.VpnKey, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("vpn_app_search")
                            )
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 200.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isLoadingApps && filteredVpnApps.isEmpty()) {
                                    items(count = 3, key = { "vpn_skel_$it" }, contentType = { "app_skeleton" }) {
                                        SkeletonAppPickerRow()
                                    }
                                } else {
                                    items(
                                        items = filteredVpnApps,
                                        key = { "vpn_${it.packageName}" },
                                        contentType = { "vpn_app_item" }
                                    ) { app ->
                                    val isSelected = selectedVpnPackage == app.packageName
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                                else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                                            )
                                            .clickable {
                                                selectedVpnPackage = app.packageName
                                                showValidationError = false
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        AppIconBadge(app)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    app.label,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (app.isLikelyVpn) {
                                                    Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                                        Text("VPN", color = MaterialTheme.colorScheme.onPrimary)
                                                    }
                                                }
                                            }
                                            Text(
                                                app.packageName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        RadioButton(selected = isSelected, onClick = null)
                                    }
                                }
                                }
                            }
                        }
                    }

                    // 4. Strategy Selection (including Gemini Vision Smart Click)
                    if (vpnExpanded && selectedVpnPackage.isNotBlank()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(strings.strategySection, style = MaterialTheme.typography.titleMedium)
                                StrategyOptionRow(
                                    title = strings.strategySmartClick,
                                    desc = strings.strategySmartClickDesc,
                                    selected = strategy == VpnExecutionStrategy.SMART_UI_CLICK,
                                    onSelect = { strategy = VpnExecutionStrategy.SMART_UI_CLICK }
                                )
                                StrategyOptionRow(
                                    title = strings.strategyGeminiVision,
                                    desc = strings.strategyGeminiVisionDesc,
                                    selected = strategy == VpnExecutionStrategy.GEMINI_VISION_CLICK,
                                    onSelect = { strategy = VpnExecutionStrategy.GEMINI_VISION_CLICK }
                                )
                                StrategyOptionRow(
                                    title = strings.strategyDirectIntent,
                                    desc = strings.strategyDirectIntentDesc,
                                    selected = strategy == VpnExecutionStrategy.DIRECT_INTENT,
                                    onSelect = { strategy = VpnExecutionStrategy.DIRECT_INTENT }
                                )
                                if (strategy == VpnExecutionStrategy.DIRECT_INTENT) {
                                    OutlinedTextField(
                                        value = wireGuardTunnel,
                                        onValueChange = { wireGuardTunnel = it },
                                        label = { Text(strings.wireGuardTunnelLabel) },
                                        placeholder = { Text(strings.wireGuardTunnelHint) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                StrategyOptionRow(
                                    title = strings.strategyQuickSettings,
                                    desc = strings.strategyQuickSettingsDesc,
                                    selected = strategy == VpnExecutionStrategy.QUICK_SETTINGS_TILE,
                                    onSelect = { strategy = VpnExecutionStrategy.QUICK_SETTINGS_TILE }
                                )
                            }
                        }
                    }

                    if (selectedVpnPackage.isNotBlank() && triggerType != TriggerType.MANUAL_SHORTCUT) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(strings.behaviorSection, style = MaterialTheme.typography.titleMedium)
                                ToggleRow(strings.connectOnOpen, connectOnOpen) { connectOnOpen = it }
                                if (triggerType == TriggerType.APP_OPEN_CLOSE) {
                                    ToggleRow(strings.disconnectOnClose, disconnectOnClose) { disconnectOnClose = it }
                                }
                                ToggleRow(strings.autoReturn, autoReturn) { autoReturn = it }

                                if (triggerType == TriggerType.APP_OPEN_CLOSE && disconnectOnClose) {
                                    Text(
                                        text = strings.debounceDelayTitle(delayMs.roundToInt().toLong()),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Slider(
                                        value = delayMs,
                                        onValueChange = { delayMs = it },
                                        valueRange = 300f..5000f,
                                        steps = 8
                                    )
                                    Text(
                                        text = strings.debounceDelayDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                }

                // 6 & 7: Auto-Restore State + Contextual Floating Bubble
                AutoRestoreAndBubbleCards(
                    autoRestoreState = autoRestoreState,
                    adjustBrightness = adjustBrightness,
                    targetBrightnessPercent = targetBrightnessPercent,
                    adjustVolume = adjustVolume,
                    targetMediaVolumePercent = targetMediaVolumePercent,
                    enableDndOnOpen = enableDndOnOpen,
                    toggleFlashlightOnOpen = toggleFlashlightOnOpen,
                    supportsFloatingBubble = triggerType == TriggerType.APP_OPEN_CLOSE,
                    showFloatingBubble = showFloatingBubble,
                    floatingQuickReplyText = floatingQuickReplyText,
                    onAutoRestoreChange = { autoRestoreState = it },
                    onAdjustBrightnessChange = { adjustBrightness = it; showValidationError = false },
                    onBrightnessPercentChange = { targetBrightnessPercent = it },
                    onAdjustVolumeChange = { adjustVolume = it; showValidationError = false },
                    onVolumePercentChange = { targetMediaVolumePercent = it },
                    onEnableDndChange = { enableDndOnOpen = it; showValidationError = false },
                    onToggleFlashlightChange = { toggleFlashlightOnOpen = it; showValidationError = false },
                    onShowFloatingBubbleChange = { showFloatingBubble = it; showValidationError = false },
                    onQuickReplyTextChange = { floatingQuickReplyText = it }
                )

                // 8. Fallback Tap Coordinates Calibration
                if (vpnExpanded && selectedVpnPackage.isNotBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(strings.tapCalibrationSection, style = MaterialTheme.typography.titleMedium)
                            Text(
                                strings.tapCalibrationDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val coordText = if (recordedTapX != null && recordedTapY != null) {
                                strings.tapCalibrationSet(
                                    ((recordedTapX ?: 0f) * 100).roundToInt(),
                                    ((recordedTapY ?: 0f) * 100).roundToInt()
                                )
                            } else {
                                strings.tapCalibrationNotSet
                            }
                            Text(
                                text = coordText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { showCalibrationDialog = true },
                                    modifier = Modifier.testTag("calibrate_tap_button")
                                ) {
                                    Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.calibrateTapButton)
                                }
                                if (recordedTapX != null) {
                                    TextButton(onClick = {
                                        recordedTapX = null
                                        recordedTapY = null
                                    }) {
                                        Text(strings.clearTapButton)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showCalibrationDialog) {
        TapCalibrationDialog(
            initialX = recordedTapX ?: 0.5f,
            initialY = recordedTapY ?: 0.5f,
            onDismiss = { showCalibrationDialog = false },
            onConfirm = { x, y ->
                recordedTapX = x
                recordedTapY = y
                showCalibrationDialog = false
            }
        )
    }
}
