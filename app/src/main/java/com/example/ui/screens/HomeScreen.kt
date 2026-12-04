package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BubbleChart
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.automation.DeviceHealthStatus
import com.example.automation.EngineStatusSnapshot
import com.example.automation.SystemBatteryTelemetry
import com.example.automation.VpnDesiredState
import com.example.data.local.AutomationRule
import com.example.data.local.TriggerType
import com.example.data.local.VpnExecutionStrategy
import com.example.data.share.RuleBackupCrypto
import com.example.data.share.WorkflowShareManager
import com.example.domain.usecase.RuleFilterCategory
import com.example.domain.usecase.VpnFlowAnalyticsSummary
import com.example.domain.usecase.filterAutomationRules
import com.example.ui.components.SkeletonRuleCard
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusInactive
import com.example.ui.theme.StatusWarning
import com.example.ui.util.rememberVpnHaptics
import com.example.ui.viewmodel.HomeVoiceUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    batteryTelemetry: SystemBatteryTelemetry,
    analyticsSummary: VpnFlowAnalyticsSummary = VpnFlowAnalyticsSummary(),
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
    val filteredRules by remember(rules, selectedFilter) {
        derivedStateOf { filterAutomationRules(rules, selectedFilter) }
    }
    val needsDoctor = !deviceHealth.isAccessibilityEnabled || !deviceHealth.isIgnoringBatteryOptimization

    var shareDialogRule by remember { mutableStateOf<AutomationRule?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedRuleIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    var showPanicConfirmDialog by remember { mutableStateOf(false) }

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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Hero Master Engine Card
            item(key = "master_card", contentType = "master_card") {
                MasterStatusCard(
                    masterEnabled = masterEnabled,
                    activeCount = activeCount,
                    engineStatus = engineStatus,
                    deviceHealth = deviceHealth,
                    lastActionSummary = lastActionSummary,
                    resolveAppLabel = resolveAppLabel,
                    onToggleMaster = { enabled ->
                        haptics.click()
                        onToggleMaster(enabled)
                    }
                )
            }

            // 2. Device Health Alert Banner if Accessibility or Battery Opt needs attention
            item(key = "doctor_banner", contentType = "doctor_banner") {
                AnimatedVisibility(visible = needsDoctor) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (!deviceHealth.isAccessibilityEnabled) {
                                        strings.accessibilityInactive
                                    } else {
                                        strings.checkBatteryTitle
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "${deviceHealth.manufacturer} • ${deviceHealth.model}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            FilledTonalButton(
                                onClick = onOpenDoctor,
                                modifier = Modifier.testTag("fix_permissions_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.HealthAndSafety,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(strings.fixPermissionsNow)
                            }
                        }
                    }
                }
            }

            // 3. Section Header + Quick CTAs (Templates/Logs, Analytics, Panic Mode, AI Builder, New Shortcut)
            item(key = "rules_header", contentType = "rules_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.rulesSectionTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = onOpenTemplatesAndLogs,
                            modifier = Modifier.testTag("open_templates_logs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(strings.templatesAndLogsButton, maxLines = 1)
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HomeVoiceCommandButton(
                            voiceState = voiceState,
                            onStartRecording = onStartVoiceCommand,
                            onStopAndExecute = onStopVoiceCommand
                        )
                        OutlinedButton(
                            onClick = onOpenBatteryDoctor,
                            modifier = Modifier.testTag("open_battery_doctor_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.BatterySaver,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("${strings.batteryDoctorButton} (${batteryTelemetry.reliabilityScore}%)")
                        }
                        OutlinedButton(
                            onClick = onOpenAiCreator,
                            modifier = Modifier.testTag("quick_ai_rule_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(strings.aiCreateShort)
                        }
                        Button(
                            onClick = onCreateRule,
                            modifier = Modifier.testTag("add_rule_header_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(strings.newRuleButton)
                        }
                        OutlinedButton(
                            onClick = onOpenAnalytics,
                            modifier = Modifier.testTag("open_analytics_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Analytics,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("${strings.analyticsButton} (${analyticsSummary.successRatePercent}%)")
                        }
                        OutlinedButton(
                            onClick = {
                                haptics.heavy()
                                showPanicConfirmDialog = true
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("panic_mode_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(strings.panicModeButton)
                        }
                        if (rules.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    haptics.tick()
                                    isSelectionMode = !isSelectionMode
                                    if (!isSelectionMode) {
                                        selectedRuleIds = emptySet()
                                    }
                                },
                                modifier = Modifier.testTag("bulk_select_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (isSelectionMode) Icons.Default.Close else Icons.Default.Checklist,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isSelectionMode) strings.cancel else strings.bulkSelectButton)
                            }
                        }
                    }

                    if (rules.isNotEmpty()) {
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
                        onRetry = onStartVoiceCommand,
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
                items(count = 3, key = { "rule_skeleton_$it" }, contentType = { "skeleton_card" }) {
                    SkeletonRuleCard()
                }
            } else if (rules.isEmpty()) {
                item(key = "empty_state", contentType = "empty_state") {
                    EmptyRulesHeroCard(
                        onCreateRule = onCreateRule,
                        onOpenAiCreator = onOpenAiCreator,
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
                        onDelete = {
                            haptics.heavy()
                            onDeleteRule(rule)
                        },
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
                                "vpnflow://rule?rule_name=${Uri.encode(rule.ruleName)}&action=toggle"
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
    deviceHealth: DeviceHealthStatus,
    lastActionSummary: String,
    resolveAppLabel: (String) -> String,
    onToggleMaster: (Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    val gradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
        )
    )

    Card(
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(gradient)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (masterEnabled) StatusConnected.copy(alpha = 0.22f)
                                else StatusInactive.copy(alpha = 0.22f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (masterEnabled) Icons.Default.Shield else Icons.Default.PowerSettingsNew,
                            contentDescription = null,
                            tint = if (masterEnabled) StatusConnected else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column {
                        Text(
                            text = strings.masterSwitchTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (masterEnabled) strings.masterSwitchActive else strings.masterSwitchPaused,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                        )
                    }
                }
                Switch(
                    checked = masterEnabled,
                    onCheckedChange = onToggleMaster,
                    modifier = Modifier.testTag("master_automation_switch")
                )
            }

            // Status Pills Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(
                    text = strings.activeRulesCount(activeCount),
                    isHealthy = activeCount > 0,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    text = if (deviceHealth.isAccessibilityEnabled) {
                        strings.accessibilityActive
                    } else {
                        strings.accessibilityInactive
                    },
                    isHealthy = deviceHealth.isAccessibilityEnabled,
                    modifier = Modifier.weight(1f)
                )
            }

            // Live Telemetry Strip
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val fgPkg = engineStatus.currentForegroundPackage
                    val fgText = if (fgPkg.isNotBlank()) resolveAppLabel(fgPkg) else "—"
                    Text(
                        text = "${strings.currentForegroundApp}: $fgText",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val lastMsg = engineStatus.lastEventMessage.ifBlank { lastActionSummary }
                    Text(
                        text = "${strings.lastAutomationEvent}: ${lastMsg.ifBlank { strings.noEventsYet }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPill(
    text: String,
    isHealthy: Boolean,
    modifier: Modifier = Modifier
) {
    val dotColor = if (isHealthy) StatusConnected else StatusWarning
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyRulesHeroCard(
    onCreateRule: () -> Unit,
    onOpenAiCreator: () -> Unit,
    onOpenTemplatesAndLogs: () -> Unit
) {
    val strings = LocalAppStrings.current
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_automation_hero),
                contentDescription = strings.emptyRulesTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
            )
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.emptyRulesTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = strings.emptyRulesSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenAiCreator,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("empty_ai_create_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.aiCreateShort, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onCreateRule,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("empty_manual_create_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.newRuleButton, maxLines = 1)
                    }
                }
                FilledTonalButton(
                    onClick = onOpenTemplatesAndLogs,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empty_templates_button")
                ) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.templatesGalleryTitle, maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun AutomationRuleCard(
    rule: AutomationRule,
    isSelectionMode: Boolean,
    isSelected: Boolean,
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
    val canDoubleTapToRun = !isSelectionMode && rule.isEnabled && triggerType == TriggerType.MANUAL_SHORTCUT
    val hasAutoRestoreSettings = rule.autoRestoreState && (
        rule.targetBrightnessPercent != null ||
            rule.enableDndOnOpen ||
            rule.targetMediaVolumePercent != null ||
            rule.toggleFlashlightOnOpen
        )
    val borderColor = when {
        isSelectionMode && isSelected -> MaterialTheme.colorScheme.primary
        rule.isEnabled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    }
    val containerColor = if (isSelectionMode && isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }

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
                    if (isSelectionMode) {
                        onToggleSelection()
                    }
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
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (rule.vpnAppPackage.isNotBlank()) {
                            Icon(
                                imageVector = Icons.Default.VpnKey,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = rule.vpnAppLabel.ifBlank { resolveAppLabel(rule.vpnAppPackage) },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.AutoMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (rule.targetAppPackages.isNotEmpty()) {
                            if (rule.vpnAppPackage.isNotBlank()) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = rule.targetAppPackages.joinToString(", ") { resolveAppLabel(it) },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when (triggerType) {
                    TriggerType.WIFI_CONNECTED -> {
                        AssistChip(
                            onClick = {},
                            label = { Text(strings.triggerWifiConnected, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    TriggerType.POWER_CONNECTED -> {
                        AssistChip(
                            onClick = {},
                            label = { Text(if (strings.isArabic) "توصيل الشاحن" else "Charger connected") },
                            leadingIcon = { Icon(Icons.Default.Bolt, contentDescription = null) }
                        )
                    }
                    TriggerType.SCHEDULED_TIME -> {
                        AssistChip(
                            onClick = {},
                            label = {
                                Text(
                                    "%02d:%02d".format(rule.scheduledHour, rule.scheduledMinute),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    TriggerType.MANUAL_SHORTCUT -> {
                        AssistChip(
                            onClick = {},
                            label = {
                                val label = if (canDoubleTapToRun) {
                                    if (strings.isArabic) "نقرتان للتشغيل" else "Double-tap to run"
                                } else strings.triggerManualShortcut
                                Text(label, style = MaterialTheme.typography.labelSmall)
                            },
                            leadingIcon = { Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    TriggerType.APP_OPEN_CLOSE -> Unit
                }
                if (rule.connectOnOpen && rule.vpnAppPackage.isNotBlank()) {
                    AssistChip(
                        onClick = {},
                        label = { Text(strings.connectOnOpen, style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
                if (rule.disconnectOnClose && rule.vpnAppPackage.isNotBlank()) {
                    AssistChip(
                        onClick = {},
                        label = { Text(strings.delayLabel(rule.delayMs), style = MaterialTheme.typography.labelSmall) }
                    )
                }
                if (rule.strategy == VpnExecutionStrategy.GEMINI_VISION_CLICK && rule.vpnAppPackage.isNotBlank()) {
                    AssistChip(
                        onClick = {},
                        label = { Text("Gemini Vision", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(Icons.Default.RemoveRedEye, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
                if (hasAutoRestoreSettings) {
                    AssistChip(
                        onClick = {},
                        label = { Text(if (strings.isArabic) "وضع عكسي" else "Auto-Restore", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(Icons.Default.AutoMode, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
                if (rule.showFloatingBubble) {
                    AssistChip(
                        onClick = {},
                        label = { Text(if (strings.isArabic) "زر عائم" else "Bubble", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(Icons.Default.BubbleChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
                if (rule.recordedTapX != null && rule.recordedTapY != null) {
                    AssistChip(
                        onClick = {},
                        label = { Text("Tap (${(rule.recordedTapX * 100).toInt()}%, ${(rule.recordedTapY * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }

            // Action Controls (hidden while selecting multiple rules)
            AnimatedVisibility(visible = !isSelectionMode) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onTestConnect,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("test_connect_${rule.id}")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.testConnect, style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onTestDisconnect,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("test_disconnect_${rule.id}")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.testDisconnect, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Row {
                        IconButton(
                            onClick = onPinShortcut,
                            modifier = Modifier.testTag("pin_shortcut_${rule.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = strings.pinShortcut,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onShareWorkflow,
                            modifier = Modifier.testTag("share_workflow_${rule.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCode2,
                                contentDescription = strings.shareWorkflow,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                        IconButton(
                            onClick = onCopyDeepLink,
                            modifier = Modifier.testTag("copy_deeplink_${rule.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = strings.copyDeepLink,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("edit_rule_${rule.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = strings.edit,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_rule_${rule.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = strings.delete,
                                tint = MaterialTheme.colorScheme.error
                            )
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
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, strings.copiedToast, Toast.LENGTH_SHORT).show()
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
