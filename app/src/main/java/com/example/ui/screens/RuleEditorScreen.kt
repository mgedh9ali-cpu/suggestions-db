package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.apps.InstalledAppInfo
import com.example.data.local.AutomationRule
import com.example.data.local.VpnExecutionStrategy
import com.example.ui.i18n.LocalAppStrings
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RuleEditorScreen(
    existingRule: AutomationRule?,
    installedApps: List<InstalledAppInfo>,
    onSave: (AutomationRule) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    BackHandler(onBack = onBack)

    var ruleName by remember(existingRule) { mutableStateOf(existingRule?.ruleName ?: "") }
    var selectedTargetPackages by remember(existingRule) {
        mutableStateOf(existingRule?.targetAppPackages?.toSet() ?: emptySet())
    }
    var selectedVpnPackage by remember(existingRule) {
        mutableStateOf(existingRule?.vpnAppPackage ?: installedApps.firstOrNull { it.isLikelyVpn }?.packageName.orEmpty())
    }
    var connectOnOpen by remember(existingRule) { mutableStateOf(existingRule?.connectOnOpen ?: true) }
    var disconnectOnClose by remember(existingRule) { mutableStateOf(existingRule?.disconnectOnClose ?: true) }
    var autoReturn by remember(existingRule) { mutableStateOf(existingRule?.autoReturnToTarget ?: true) }
    var delayMs by remember(existingRule) { mutableFloatStateOf((existingRule?.delayMs ?: 1500L).toFloat()) }
    var strategy by remember(existingRule) { mutableStateOf(existingRule?.strategy ?: VpnExecutionStrategy.SMART_UI_CLICK) }
    var wireGuardTunnel by remember(existingRule) { mutableStateOf(existingRule?.wireGuardTunnelName ?: "") }
    var recordedTapX by remember(existingRule) { mutableStateOf(existingRule?.recordedTapX) }
    var recordedTapY by remember(existingRule) { mutableStateOf(existingRule?.recordedTapY) }

    var searchQuery by remember { mutableStateOf("") }
    var vpnSearchQuery by remember { mutableStateOf("") }
    var showValidationError by remember { mutableStateOf(false) }
    var showCalibrationDialog by remember { mutableStateOf(false) }

    LaunchedEffect(installedApps) {
        if (selectedVpnPackage.isBlank()) {
            selectedVpnPackage = installedApps.firstOrNull { it.isLikelyVpn }?.packageName.orEmpty()
        }
    }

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
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (existingRule == null) strings.ruleEditorTitleNew else strings.ruleEditorTitleEdit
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
                // Rule Name
                OutlinedTextField(
                    value = ruleName,
                    onValueChange = {
                        ruleName = it
                        showValidationError = false
                    },
                    label = { Text(strings.ruleNameLabel) },
                    placeholder = { Text(strings.ruleNameHint) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_name_input")
                )

                // 1. Target Apps Picker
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
                                .heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(filteredTargetApps, key = { "target_${it.packageName}" }) { app ->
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
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = null
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. VPN App Picker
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
                                .heightIn(max = 220.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(filteredVpnApps, key = { "vpn_${it.packageName}" }) { app ->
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

                // 3. Strategy Selection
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

                // 4. Behavior & Debounce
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
                        ToggleRow(strings.disconnectOnClose, disconnectOnClose) { disconnectOnClose = it }
                        ToggleRow(strings.autoReturn, autoReturn) { autoReturn = it }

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

                // 5. Fallback Tap Coordinates Calibration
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

                if (showValidationError) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.validationMissingFields,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        if (ruleName.isBlank() || selectedTargetPackages.isEmpty() || selectedVpnPackage.isBlank()) {
                            showValidationError = true
                            return@Button
                        }
                        val vpnLabel = installedApps
                            .firstOrNull { it.packageName == selectedVpnPackage }?.label
                            ?: selectedVpnPackage

                        onSave(
                            AutomationRule(
                                id = existingRule?.id ?: 0L,
                                ruleName = ruleName.trim(),
                                targetAppPackages = selectedTargetPackages.toList(),
                                vpnAppPackage = selectedVpnPackage,
                                vpnAppLabel = vpnLabel,
                                connectOnOpen = connectOnOpen,
                                disconnectOnClose = disconnectOnClose,
                                autoReturnToTarget = autoReturn,
                                isEnabled = existingRule?.isEnabled ?: true,
                                delayMs = delayMs.roundToInt().toLong(),
                                strategy = strategy,
                                recordedTapX = recordedTapX,
                                recordedTapY = recordedTapY,
                                wireGuardTunnelName = wireGuardTunnel.trim().ifBlank { null },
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

@Composable
private fun AppIconBadge(app: InstalledAppInfo) {
    if (app.icon != null) {
        Image(
            bitmap = app.icon,
            contentDescription = app.label,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = app.label.take(1).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun StrategyOptionRow(
    title: String,
    desc: String,
    selected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onSelect)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TapCalibrationDialog(
    initialX: Float,
    initialY: Float,
    onDismiss: () -> Unit,
    onConfirm: (Float, Float) -> Unit
) {
    val strings = LocalAppStrings.current
    var normX by remember { mutableFloatStateOf(initialX) }
    var normY by remember { mutableFloatStateOf(initialY) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.calibrateTapButton) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    strings.tapPadInstructions,
                    style = MaterialTheme.typography.bodySmall
                )
                Box(
                    modifier = Modifier
                        .width(190.dp)
                        .aspectRatio(9f / 16f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                normX = (offset.x / size.width).coerceIn(0.05f, 0.95f)
                                normY = (offset.y / size.height).coerceIn(0.05f, 0.95f)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Subtle alignment crosshairs
                        drawLine(
                            color = gridColor,
                            start = Offset(size.width / 2f, 0f),
                            end = Offset(size.width / 2f, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, size.height / 2f),
                            end = Offset(size.width, size.height / 2f),
                            strokeWidth = 1.dp.toPx()
                        )
                        val cx = normX * size.width
                        val cy = normY * size.height
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.25f),
                            radius = 22.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                        drawCircle(
                            color = primaryColor,
                            radius = 12.dp.toPx(),
                            center = Offset(cx, cy),
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                        drawCircle(
                            color = primaryColor,
                            radius = 4.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                    }
                }
                Text(
                    text = "X: ${(normX * 100).roundToInt()}%  •  Y: ${(normY * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(normX, normY) }) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.saveRuleButton.split(" ").first())
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.back)
            }
        }
    )
}
