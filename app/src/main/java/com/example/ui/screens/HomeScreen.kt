package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.automation.DeviceHealthStatus
import com.example.automation.EngineStatusSnapshot
import com.example.automation.VpnDesiredState
import com.example.data.local.AutomationRule
import com.example.data.local.TriggerType
import com.example.data.share.RuleBackupCrypto
import com.example.data.share.WorkflowShareManager
import com.example.domain.usecase.RuleFilterCategory
import com.example.domain.usecase.filterAutomationRules
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.util.rememberVpnHaptics
import com.example.ui.viewmodel.HomeVoiceUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    rules: List<AutomationRule>,
    isLoadingRules: Boolean = false,
    masterEnabled: Boolean,
    lastActionSummary: String,
    engineStatus: EngineStatusSnapshot,
    deviceHealth: DeviceHealthStatus,
    runningRuleId: Long?,
    restorableRuleId: Long?,
    voiceState: HomeVoiceUiState,
    resolveAppLabel: (String) -> String,
    onToggleMaster: (Boolean) -> Unit,
    onToggleRule: (AutomationRule, Boolean) -> Unit,
    onEditRule: (Long) -> Unit,
    onDeleteRule: (AutomationRule) -> Unit,
    onBulkDeleteRules: (Set<Long>) -> Unit,
    onTestRule: (AutomationRule, VpnDesiredState) -> Unit,
    onPinShortcut: (AutomationRule) -> Unit,
    onCreateRule: () -> Unit,
    onOpenAiCreator: () -> Unit,
    onOpenDoctor: () -> Unit,
    onOpenBatteryDoctor: () -> Unit,
    onOpenAnalytics: () -> Unit = {},
    onOpenTemplatesAndLogs: () -> Unit,
    onTriggerPanicMode: (Boolean) -> Unit = {},
    showVoiceCommand: Boolean = true,
    onStartVoiceCommand: () -> Unit,
    onStopVoiceCommand: () -> Unit,
    onCancelVoiceCommand: () -> Unit,
    onDismissVoiceState: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val haptics = rememberVpnHaptics()

    var selectedFilter by remember { mutableStateOf(RuleFilterCategory.ALL) }
    val activeCount by remember(rules) {
        derivedStateOf { rules.count { it.isEnabled } }
    }
    var manualOnly by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val filteredRules = remember(rules, selectedFilter, manualOnly, runningRuleId) {
        filterAutomationRules(rules, selectedFilter)
            .filter { manualOnly == null || (it.triggerType == TriggerType.MANUAL_SHORTCUT.key) == manualOnly }
            .sortedByDescending { it.id == runningRuleId }
    }
    val needsAppAccess = rules.any {
        it.isEnabled && (it.triggerType == TriggerType.APP_OPEN_CLOSE.key || it.vpnAppPackage.isNotBlank())
    } && !deviceHealth.isAccessibilityEnabled
    val needsBackgroundAccess = rules.any {
        it.isEnabled && it.triggerType in setOf(
            TriggerType.WIFI_CONNECTED.key, TriggerType.POWER_CONNECTED.key, TriggerType.SCHEDULED_TIME.key
        )
    } && !deviceHealth.isIgnoringBatteryOptimization
    val needsDoctor = masterEnabled && (needsAppAccess || needsBackgroundAccess)

    var shareDialogRule by remember { mutableStateOf<AutomationRule?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedRuleIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    var showPanicConfirmDialog by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<AutomationRule?>(null) }

    LaunchedEffect(rules) {
        val currentIds = rules.map { it.id }.toSet()
        selectedRuleIds = selectedRuleIds.intersect(currentIds)
        if (rules.isEmpty()) {
            isSelectionMode = false
            showBulkDeleteDialog = false
        }
    }

    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedRuleIds = emptySet()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Hero Master Engine Card
            item(key = "master_card", contentType = "master_card") {
                MasterStatusCard(
                    masterEnabled = masterEnabled,
                    activeCount = activeCount,
                    engineStatus = engineStatus,
                    lastActionSummary = lastActionSummary,
                    onToggleMaster = { enabled ->
                        haptics.click()
                        onToggleMaster(enabled)
                    }
                )
            }

            if (needsDoctor) {
                item(key = "doctor_banner") {
                    TextButton(onClick = onOpenDoctor, modifier = Modifier.testTag("fix_permissions_button")) {
                        Icon(Icons.Default.HealthAndSafety, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (needsAppAccess) strings.checkAccessibilityTitle else strings.checkBatteryTitle)
                    }
                }
            }

            item(key = "device_tools") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeToolButton(
                        text = if (strings.isArabic) "القوالب" else "Templates",
                        icon = Icons.Default.History,
                        onClick = onOpenTemplatesAndLogs,
                        modifier = Modifier.weight(1f)
                    )
                    HomeToolButton(
                        text = if (strings.isArabic) "التقارير" else "Reports",
                        icon = Icons.Default.Analytics,
                        onClick = onOpenAnalytics,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item(key = "rules_header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.rulesSectionTitle,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Box {
                            IconButton(onClick = { showTools = true }, modifier = Modifier.testTag("routine_tools")) {
                                Icon(
                                    Icons.Default.MoreVert,
                                    contentDescription = if (strings.isArabic) "أدوات الروتينات" else "Routine tools"
                                )
                            }
                            DropdownMenu(expanded = showTools, onDismissRequest = { showTools = false }) {
                                RoutineMenuItem(strings.batteryDoctorButton, Icons.Default.BatterySaver) {
                                    showTools = false
                                    onOpenBatteryDoctor()
                                }
                                RoutineMenuItem(strings.analyticsButton, Icons.Default.Analytics) {
                                    showTools = false
                                    onOpenAnalytics()
                                }
                                RoutineMenuItem(strings.aiCreateShort, Icons.Default.AutoAwesome) {
                                    showTools = false
                                    onOpenAiCreator()
                                }
                                if (rules.isNotEmpty()) {
                                    RoutineMenuItem(if (isSelectionMode) strings.cancel else strings.bulkSelectButton, Icons.Default.Checklist) {
                                        showTools = false
                                        isSelectionMode = !isSelectionMode
                                        selectedRuleIds = emptySet()
                                    }
                                }
                                RoutineMenuItem(strings.panicModeButton, Icons.Default.WarningAmber) {
                                    showTools = false
                                    showPanicConfirmDialog = true
                                }
                            }
                        }
                        Button(onClick = onCreateRule, modifier = Modifier.testTag("add_rule_header_button")) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(strings.newRuleButton)
                        }
                    }
                    if (showVoiceCommand) {
                        HomeVoiceCommandButton(
                            voiceState = voiceState,
                            onStartRecording = onStartVoiceCommand,
                            onStopAndExecute = onStopVoiceCommand
                        )
                    }

                    if (rules.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(null, true, false), key = { it?.toString() ?: "all_types" }) { manual ->
                                FilterChip(
                                    selected = manualOnly == manual,
                                    onClick = { manualOnly = manual },
                                    label = {
                                        Text(when (manual) {
                                            true -> if (strings.isArabic) "اختصارات يدوية" else "Manual shortcuts"
                                            false -> if (strings.isArabic) "روتينات تلقائية" else "Automations"
                                            null -> if (strings.isArabic) "كل الأنواع" else "All types"
                                        })
                                    }
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(
                                items = RuleFilterCategory.entries,
                                key = { "rule_filter_${it.name}" },
                                contentType = { "filter_chip" }
                            ) { category ->
                                val label = when (category) {
                                    RuleFilterCategory.ALL -> strings.filterAll
                                    RuleFilterCategory.ACTIVE -> strings.filterActive
                                    RuleFilterCategory.PAUSED -> strings.filterPaused
                                    RuleFilterCategory.VPN_ONLY -> strings.filterVpn
                                    RuleFilterCategory.AUTO_RESTORE -> strings.filterAutoRestore
                                }
                                FilterChip(
                                    selected = selectedFilter == category,
                                    onClick = {
                                        haptics.tick()
                                        selectedFilter = category
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("rule_filter_${category.name.lowercase()}")
                                )
                            }
                        }
                    }

                    HomeVoiceStatusCard(
                        voiceState = voiceState,
                        onStopAndExecute = onStopVoiceCommand,
                        onCancelRecording = onCancelVoiceCommand,
                        onDismiss = onDismissVoiceState
                    )

                    AnimatedVisibility(visible = isSelectionMode && rules.isNotEmpty()) {
                        BulkSelectionActionBar(
                            selectedCount = selectedRuleIds.size,
                            totalCount = rules.size,
                            onToggleSelectAll = {
                                haptics.tick()
                                selectedRuleIds = if (selectedRuleIds.size == rules.size) {
                                    emptySet()
                                } else {
                                    rules.map { it.id }.toSet()
                                }
                            },
                            onExitSelection = {
                                haptics.tick()
                                isSelectionMode = false
                                selectedRuleIds = emptySet()
                            },
                            onDeleteSelected = {
                                if (selectedRuleIds.isNotEmpty()) {
                                    haptics.heavy()
                                    showBulkDeleteDialog = true
                                }
                            }
                        )
                    }
                }
            }

            // 4. Skeleton Loading, Empty State, Filtered Empty State, or Rules List
            if (isLoadingRules && rules.isEmpty()) {
                item(key = "loading_rules") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                    }
                }
            } else if (rules.isEmpty()) {
                item(key = "empty_state", contentType = "empty_state") {
                    EmptyRulesHeroCard(
                        onOpenTemplatesAndLogs = onOpenTemplatesAndLogs
                    )
                }
            } else if (filteredRules.isEmpty()) {
                item(key = "filtered_empty_state", contentType = "empty_state") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.noFilteredRules,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(
                    items = filteredRules,
                    key = { it.id },
                    contentType = { "automation_rule_card" }
                ) { rule ->
                    val isSelected = selectedRuleIds.contains(rule.id)
                    AutomationRuleCard(
                        rule = rule,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        isRunning = runningRuleId == rule.id,
                        canRun = runningRuleId == null,
                        canStop = rule.vpnAppPackage.isNotBlank() || rule.toggleFlashlightOnOpen || restorableRuleId == rule.id,
                        resolveAppLabel = resolveAppLabel,
                        onToggleSelection = {
                            haptics.tick()
                            selectedRuleIds = if (isSelected) {
                                selectedRuleIds - rule.id
                            } else {
                                selectedRuleIds + rule.id
                            }
                        },
                        onEnterSelectionMode = {
                            haptics.heavy()
                            isSelectionMode = true
                            selectedRuleIds = selectedRuleIds + rule.id
                        },
                        onToggle = { enabled ->
                            haptics.click()
                            onToggleRule(rule, enabled)
                        },
                        onEdit = { onEditRule(rule.id) },
                        onDelete = { pendingDelete = rule },
                        onTestConnect = {
                            haptics.click()
                            onTestRule(rule, VpnDesiredState.CONNECT)
                        },
                        onTestDisconnect = {
                            haptics.click()
                            onTestRule(rule, VpnDesiredState.DISCONNECT)
                        },
                        onPinShortcut = {
                            haptics.tick()
                            onPinShortcut(rule)
                        },
                        onShareWorkflow = { shareDialogRule = rule },
                        onCopyDeepLink = {
                            haptics.tick()
                            val deepLink =
                                "vpnflow://rule?rule_id=${rule.id}&action=run"
                            val clipboard =
                                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("VpnFlow Rule", deepLink))
                            Toast.makeText(context, strings.copiedToast, Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }

    pendingDelete?.let { rule ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(strings.delete) },
            text = { Text(rule.ruleName) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteRule(rule)
                    pendingDelete = null
                }) { Text(strings.delete) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(strings.cancel) }
            }
        )
    }
    shareDialogRule?.let { ruleToShare ->
        ShareWorkflowDialog(
            rule = ruleToShare,
            onDismiss = { shareDialogRule = null }
        )
    }

    if (showBulkDeleteDialog && selectedRuleIds.isNotEmpty()) {
        BulkDeleteConfirmationDialog(
            selectedCount = selectedRuleIds.size,
            onConfirmDelete = {
                haptics.heavy()
                val toDelete = selectedRuleIds
                showBulkDeleteDialog = false
                isSelectionMode = false
                selectedRuleIds = emptySet()
                onBulkDeleteRules(toDelete)
            },
            onDismiss = { showBulkDeleteDialog = false }
        )
    }

    if (showPanicConfirmDialog) {
        PanicModeConfirmationDialog(
            onConfirmPanic = { clearLogs ->
                haptics.heavy()
                showPanicConfirmDialog = false
                onTriggerPanicMode(clearLogs)
                Toast.makeText(context, strings.panicModeActivatedToast, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showPanicConfirmDialog = false }
        )
    }
}

@Composable
private fun MasterStatusCard(
    masterEnabled: Boolean,
    activeCount: Int,
    engineStatus: EngineStatusSnapshot,
    lastActionSummary: String,
    onToggleMaster: (Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (masterEnabled) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
            contentColor = if (masterEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (masterEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    contentColor = if (masterEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                ) {
                    Icon(Icons.Default.AutoMode, contentDescription = null, modifier = Modifier.padding(12.dp).size(24.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(strings.masterSwitchTitle, style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (masterEnabled) strings.activeRulesCount(activeCount) else strings.masterSwitchPaused,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = masterEnabled,
                    onCheckedChange = onToggleMaster,
                    modifier = Modifier.testTag("master_automation_switch")
                )
            }
            val lastEvent = lastActionSummary.ifBlank { engineStatus.lastEventMessage }
            if (lastEvent.isNotBlank()) {
                Text(lastEvent, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun HomeToolButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text)
    }
}

@Composable
private fun EmptyRulesHeroCard(onOpenTemplatesAndLogs: () -> Unit) {
    val strings = LocalAppStrings.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (strings.isArabic) "ما عندك روتينات بعد" else "No routines yet", style = MaterialTheme.typography.titleMedium)
            Text(
                if (strings.isArabic) "أنشئ روتينًا أو اختر قالبًا جاهزًا." else "Create a routine or choose a ready-made template.",
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = onOpenTemplatesAndLogs, modifier = Modifier.testTag("empty_templates_button")) {
                Text(strings.templatesGalleryTitle)
            }
        }
    }
}

@Composable
private fun RoutineMenuItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label) }, leadingIcon = { Icon(icon, contentDescription = null) }, onClick = onClick)
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun AutomationRuleCard(
    rule: AutomationRule,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isRunning: Boolean,
    canRun: Boolean,
    canStop: Boolean,
    resolveAppLabel: (String) -> String,
    onToggleSelection: () -> Unit,
    onEnterSelectionMode: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTestConnect: () -> Unit,
    onTestDisconnect: () -> Unit,
    onPinShortcut: () -> Unit,
    onShareWorkflow: () -> Unit,
    onCopyDeepLink: () -> Unit
) {
    val strings = LocalAppStrings.current
    val triggerType = TriggerType.fromKey(rule.triggerType)
    val canRunNow = rule.vpnAppPackage.isNotBlank() || rule.toggleFlashlightOnOpen || rule.enableDndOnOpen ||
        rule.targetBrightnessPercent != null || rule.targetMediaVolumePercent != null
    val canDoubleTapToRun = canRunNow && canRun && !isSelectionMode && rule.isEnabled &&
        triggerType == TriggerType.MANUAL_SHORTCUT
    var showActions by remember { mutableStateOf(false) }
    val triggerLabel = when (triggerType) {
        TriggerType.WIFI_CONNECTED -> strings.triggerWifiConnected
        TriggerType.POWER_CONNECTED -> if (strings.isArabic) "عند توصيل الشاحن" else "When charger connects"
        TriggerType.SCHEDULED_TIME -> "%02d:%02d".format(rule.scheduledHour, rule.scheduledMinute)
        TriggerType.APP_OPEN_CLOSE -> rule.targetAppPackages.joinToString(", ") { resolveAppLabel(it) }
            .ifBlank { strings.triggerAppOpenClose }
        TriggerType.MANUAL_SHORTCUT -> strings.triggerManualShortcut
    }
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val containerColor = if (isSelected || isRunning) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isSelectionMode && isSelected) 2.dp else 1.dp,
                color = borderColor,
                shape = MaterialTheme.shapes.medium
            )
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) onToggleSelection() else onEdit()
                },
                onDoubleClick = if (canDoubleTapToRun) onTestConnect else null,
                onLongClick = {
                    if (!isSelectionMode) {
                        onEnterSelectionMode()
                    } else {
                        onToggleSelection()
                    }
                }
            )
            .testTag("rule_card_${rule.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.ruleName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isRunning) {
                        Text(
                            if (strings.isArabic) "قيد التنفيذ" else "Running now",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
                        text = triggerLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    rule.vpnAppLabel.takeIf { rule.vpnAppPackage.isNotBlank() }?.let {
                        Text(
                            it.ifBlank { resolveAppLabel(rule.vpnAppPackage) },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (isSelectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelection() },
                        modifier = Modifier.testTag("rule_select_checkbox_${rule.id}")
                    )
                } else {
                    Switch(
                        checked = rule.isEnabled,
                        onCheckedChange = onToggle,
                        modifier = Modifier.testTag("rule_switch_${rule.id}")
                    )
                }
            }

            if (!isSelectionMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canRunNow) {
                        FilledTonalButton(
                            onClick = onTestConnect,
                            enabled = canRun,
                            modifier = Modifier.testTag("test_connect_${rule.id}")
                        ) {
                            if (isRunning) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isRunning && strings.isArabic) "جارٍ التنفيذ" else if (isRunning) "Running" else strings.testConnect)
                        }
                    }
                    if (canStop) {
                        TextButton(onClick = onTestDisconnect, enabled = canRun, modifier = Modifier.testTag("test_disconnect_${rule.id}")) {
                            Text(strings.testDisconnect)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { showActions = true }, modifier = Modifier.testTag("rule_menu_${rule.id}")) {
                            Icon(Icons.Default.MoreVert, contentDescription = if (strings.isArabic) "خيارات الروتين" else "Routine options")
                        }
                        DropdownMenu(expanded = showActions, onDismissRequest = { showActions = false }) {
                            RoutineMenuItem(strings.edit, Icons.Default.Edit) { showActions = false; onEdit() }
                            RoutineMenuItem(strings.pinShortcut, Icons.Default.PushPin) { showActions = false; onPinShortcut() }
                            RoutineMenuItem(strings.shareWorkflow, Icons.Default.QrCode2) { showActions = false; onShareWorkflow() }
                            RoutineMenuItem(strings.copyDeepLink, Icons.Default.Link) { showActions = false; onCopyDeepLink() }
                            RoutineMenuItem(strings.delete, Icons.Default.DeleteOutline) { showActions = false; onDelete() }
                        }
                    }
                }
            }
        }
    }
}



@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BulkSelectionActionBar(
    selectedCount: Int,
    totalCount: Int,
    onToggleSelectAll: () -> Unit,
    onExitSelection: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    val strings = LocalAppStrings.current
    val allSelected = totalCount > 0 && selectedCount == totalCount

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bulk_selection_bar")
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onExitSelection,
                    modifier = Modifier.testTag("bulk_exit_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = strings.cancel,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Text(
                    text = strings.bulkSelectedCount(selectedCount),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onToggleSelectAll,
                    modifier = Modifier.testTag("bulk_select_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SelectAll,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (allSelected) strings.bulkClearSelection else strings.bulkSelectAll)
                }
                Button(
                    onClick = onDeleteSelected,
                    enabled = selectedCount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("bulk_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(strings.bulkDeleteSelected)
                }
            }
        }
    }
}

@Composable
private fun BulkDeleteConfirmationDialog(
    selectedCount: Int,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("bulk_delete_confirm_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(strings.bulkDeleteDialogTitle) },
        text = { Text(strings.bulkDeleteDialogMessage(selectedCount)) },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("bulk_delete_confirm_button")
            ) {
                Text(strings.bulkDeleteConfirmButton)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("bulk_delete_cancel_button")
            ) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
private fun PanicModeConfirmationDialog(
    onConfirmPanic: (clearLogs: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var clearLogs by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("panic_mode_confirm_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(strings.panicModeDialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.panicModeDialogMessage)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = clearLogs,
                        onCheckedChange = { clearLogs = it },
                        modifier = Modifier.testTag("panic_clear_logs_checkbox")
                    )
                    Text(
                        text = strings.panicModeClearLogsOption,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmPanic(clearLogs) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("panic_mode_confirm_button")
            ) {
                Text(strings.panicModeConfirmButton)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
private fun ShareWorkflowDialog(
    rule: AutomationRule,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var encryptWithPassword by remember { mutableStateOf(false) }
    var backupPassword by remember { mutableStateOf("") }

    val plainPayload = remember(rule) { WorkflowShareManager.exportRuleToJson(rule) }
    var encryptedPayload by remember(rule, encryptWithPassword, backupPassword) { mutableStateOf<String?>(null) }
    var encryptionFailed by remember(rule, encryptWithPassword, backupPassword) { mutableStateOf(false) }
    var filePayload by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(rule, encryptWithPassword, backupPassword) {
        if (encryptWithPassword && backupPassword.length >= RuleBackupCrypto.MIN_EXPORT_PASSWORD_LENGTH) {
            delay(300L)
            val encryption = withContext(Dispatchers.Default) {
                WorkflowShareManager.exportEncryptedRuleJson(rule, backupPassword)
            }
            encryptedPayload = encryption.getOrNull()
            encryptionFailed = encryption.isFailure
        }
    }
    val exportedPayload = if (encryptWithPassword) encryptedPayload else plainPayload

    val compactJson = remember(rule) { WorkflowShareManager.exportRuleCompactJson(rule) }
    val qrBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = compactJson) {
        value = withContext(Dispatchers.Default) {
            WorkflowShareManager.generateQrCodeBitmap(compactJson, 480)
        }
    }
    val canExport = exportedPayload != null

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val payload = filePayload
        filePayload = null
        if (uri != null && payload != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        val output = checkNotNull(context.contentResolver.openOutputStream(uri, "wt"))
                        output.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    }.isSuccess
                }
                val message = if (saved) {
                    if (strings.isArabic) "تم حفظ ملف الروتين." else "Routine file saved."
                } else {
                    if (strings.isArabic) "تعذّر حفظ الملف." else "The file could not be saved."
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.shareQrDialogTitle) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = rule.ruleName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (!encryptWithPassword && qrBitmap != null) {
                    Surface(
                        color = Color.White,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.padding(4.dp)
                    ) {
                        Image(
                            bitmap = qrBitmap!!,
                            contentDescription = strings.shareQrDialogTitle,
                            modifier = Modifier
                                .size(190.dp)
                                .padding(10.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.encryptBackupToggle,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Switch(
                        checked = encryptWithPassword,
                        onCheckedChange = { encryptWithPassword = it },
                        modifier = Modifier.testTag("encrypt_backup_switch")
                    )
                }
                if (encryptWithPassword) {
                    if (encryptionFailed) {
                        Text(if (strings.isArabic) "تعذّر تشفير النسخة." else "Unable to encrypt the backup.")
                    }
                    OutlinedTextField(
                        value = backupPassword,
                        onValueChange = { backupPassword = it },
                        label = { Text(strings.backupPasswordLabel) },
                        placeholder = { Text(strings.backupPasswordHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("encrypt_backup_password_input")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = canExport,
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val payload = exportedPayload ?: return@OutlinedButton
                            cm.setPrimaryClip(ClipData.newPlainText("VpnFlow JSON", payload))
                            Toast.makeText(context, strings.copiedToast, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("JSON", maxLines = 1)
                    }
                    OutlinedButton(
                        enabled = canExport,
                        onClick = {
                            val payload = exportedPayload ?: return@OutlinedButton
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, rule.ruleName)
                                putExtra(Intent.EXTRA_TEXT, payload)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, rule.ruleName))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.shareAsTextButton.split(" ").first(), maxLines = 1)
                    }
                }
                FilledTonalButton(
                    enabled = canExport,
                    onClick = {
                        val safeName = rule.ruleName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "workflow" }
                        val suffix = if (encryptWithPassword) ".enc.json" else ".json"
                        filePayload = exportedPayload ?: return@FilledTonalButton
                        saveFileLauncher.launch("${safeName}$suffix")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.exportJsonFileButton)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.back)
            }
        }
    )
}
