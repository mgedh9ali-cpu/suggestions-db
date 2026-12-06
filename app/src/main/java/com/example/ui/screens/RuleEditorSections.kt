package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.apps.InstalledAppInfo
import com.example.data.apps.InstalledAppsProvider
import com.example.data.local.TriggerType
import com.example.ui.i18n.LocalAppStrings
import kotlin.math.roundToInt

@Composable
internal fun TriggerSelectorCard(
    triggerType: TriggerType,
    scheduledHour: Int,
    scheduledMinute: Int,
    onSelectTrigger: (TriggerType) -> Unit,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit
) {
    val strings = LocalAppStrings.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(strings.triggerTypeSection, style = MaterialTheme.typography.titleMedium)

            TriggerOptionRow(
                label = strings.triggerAppOpenClose,
                selected = triggerType == TriggerType.APP_OPEN_CLOSE,
                testTag = "trigger_app_open_close",
                onSelect = { onSelectTrigger(TriggerType.APP_OPEN_CLOSE) }
            )
            TriggerOptionRow(
                label = strings.triggerWifiConnected,
                selected = triggerType == TriggerType.WIFI_CONNECTED,
                testTag = "trigger_wifi_connected",
                onSelect = { onSelectTrigger(TriggerType.WIFI_CONNECTED) }
            )
            TriggerOptionRow(
                label = if (strings.isArabic) "عند توصيل الشاحن" else "When charger is connected",
                selected = triggerType == TriggerType.POWER_CONNECTED,
                testTag = "trigger_power_connected",
                onSelect = { onSelectTrigger(TriggerType.POWER_CONNECTED) }
            )
            TriggerOptionRow(
                label = strings.triggerScheduledTime,
                selected = triggerType == TriggerType.SCHEDULED_TIME,
                testTag = "trigger_scheduled_time",
                onSelect = { onSelectTrigger(TriggerType.SCHEDULED_TIME) }
            )
            if (triggerType == TriggerType.SCHEDULED_TIME) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(strings.scheduledTimeLabel, style = MaterialTheme.typography.bodySmall)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = { onHourChange((scheduledHour + 23) % 24) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Text(
                            text = "%02d".format(scheduledHour),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        FilledTonalIconButton(
                            onClick = { onHourChange((scheduledHour + 1) % 24) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Text(":", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        FilledTonalIconButton(
                            onClick = { onMinuteChange((scheduledMinute + 55) % 60) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Text(
                            text = "%02d".format(scheduledMinute),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        FilledTonalIconButton(
                            onClick = { onMinuteChange((scheduledMinute + 5) % 60) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            TriggerOptionRow(
                label = strings.triggerManualShortcut,
                selected = triggerType == TriggerType.MANUAL_SHORTCUT,
                testTag = "trigger_manual_shortcut",
                onSelect = { onSelectTrigger(TriggerType.MANUAL_SHORTCUT) }
            )
        }
    }
}

@Composable
private fun TriggerOptionRow(
    label: String,
    selected: Boolean,
    testTag: String,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onSelect)
            .padding(vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun AutoRestoreAndBubbleCards(
    autoRestoreState: Boolean,
    adjustBrightness: Boolean,
    targetBrightnessPercent: Int,
    adjustVolume: Boolean,
    targetMediaVolumePercent: Int,
    enableDndOnOpen: Boolean,
    toggleFlashlightOnOpen: Boolean,
    supportsFloatingBubble: Boolean,
    showFloatingBubble: Boolean,
    floatingQuickReplyText: String,
    onAutoRestoreChange: (Boolean) -> Unit,
    onAdjustBrightnessChange: (Boolean) -> Unit,
    onBrightnessPercentChange: (Int) -> Unit,
    onAdjustVolumeChange: (Boolean) -> Unit,
    onVolumePercentChange: (Int) -> Unit,
    onEnableDndChange: (Boolean) -> Unit,
    onToggleFlashlightChange: (Boolean) -> Unit,
    onShowFloatingBubbleChange: (Boolean) -> Unit,
    onQuickReplyTextChange: (String) -> Unit
) {
    val strings = LocalAppStrings.current

    // Section 6: Auto-Restore State
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(strings.autoRestoreSection, style = MaterialTheme.typography.titleMedium)
            Text(
                strings.autoRestoreDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ToggleRow(strings.autoRestoreToggle, autoRestoreState, onAutoRestoreChange)
            ToggleRow(strings.adjustBrightnessToggle, adjustBrightness, onAdjustBrightnessChange)
            if (adjustBrightness) {
                Text(
                    text = "${targetBrightnessPercent}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = targetBrightnessPercent.toFloat(),
                    onValueChange = { onBrightnessPercentChange(it.roundToInt()) },
                    valueRange = 10f..100f
                )
            }
            ToggleRow(strings.adjustVolumeToggle, adjustVolume, onAdjustVolumeChange)
            if (adjustVolume) {
                Text(
                    text = "${targetMediaVolumePercent}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = targetMediaVolumePercent.toFloat(),
                    onValueChange = { onVolumePercentChange(it.roundToInt()) },
                    valueRange = 0f..100f
                )
            }
            ToggleRow(strings.enableDndToggle, enableDndOnOpen, onEnableDndChange)
            ToggleRow(strings.toggleFlashlightLabel, toggleFlashlightOnOpen, onToggleFlashlightChange)
        }
    }

    if (supportsFloatingBubble) {
        // Section 7: Contextual Floating Bubble
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.floatingBubbleSection, style = MaterialTheme.typography.titleMedium)
                ToggleRow(strings.showFloatingBubbleToggle, showFloatingBubble, onShowFloatingBubbleChange)
                if (showFloatingBubble) {
                    OutlinedTextField(
                        value = floatingQuickReplyText,
                        onValueChange = onQuickReplyTextChange,
                        label = { Text(strings.quickReplyLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
internal fun AppIconBadge(app: InstalledAppInfo) {
    val context = LocalContext.current.applicationContext
    val provider = remember(context) { InstalledAppsProvider(context) }
    val icon = produceState(app.icon, app.packageName, provider) {
        value = app.icon ?: provider.loadIcon(app.packageName)
    }.value
    if (icon != null) {
        Image(
            bitmap = icon,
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
internal fun StrategyOptionRow(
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
internal fun ToggleRow(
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
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun TapCalibrationDialog(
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
