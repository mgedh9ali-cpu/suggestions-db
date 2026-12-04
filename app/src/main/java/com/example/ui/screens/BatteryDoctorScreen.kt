package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.automation.BatteryHealthCode
import com.example.automation.BatteryHealthMonitor
import com.example.automation.BatterySettingsAction
import com.example.automation.ChargeSourceCode
import com.example.automation.OemBatteryActionItem
import com.example.automation.SystemBatteryTelemetry
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusWarning
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatteryDoctorScreen(
    telemetry: SystemBatteryTelemetry,
    onRefresh: () -> Unit,
    onExecuteAction: (BatterySettingsAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var careRefreshCount by remember { mutableIntStateOf(0) }
    BackHandler(onBack = onBack)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val oemChecklist = remember(telemetry, strings.isArabic) {
        BatteryHealthMonitor.getOemBatteryChecklist(telemetry, strings.isArabic)
    }

    val scoreColor = when {
        telemetry.reliabilityScore >= 80 -> StatusConnected
        telemetry.reliabilityScore >= 50 -> StatusWarning
        else -> MaterialTheme.colorScheme.error
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = strings.batteryDoctorTitle,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("battery_doctor_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            onRefresh()
                            careRefreshCount++
                        },
                        modifier = Modifier.testTag("battery_doctor_refresh")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = strings.refreshLabel
                        )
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "device_care") {
                    DeviceCarePanel(arabic = strings.isArabic, refreshCount = careRefreshCount)
                }
                // 1. Survival Reliability Score Card
                item(key = "battery_score_hero") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("battery_doctor_score_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(scoreColor.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (telemetry.isCharging) {
                                                Icons.Default.BatteryChargingFull
                                            } else if (telemetry.reliabilityScore >= 50) {
                                                Icons.Default.BatteryFull
                                            } else {
                                                Icons.Default.BatteryAlert
                                            },
                                            contentDescription = null,
                                            tint = scoreColor,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = strings.batteryReliabilityScoreTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = strings.batteryDoctorSubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "${telemetry.reliabilityScore}%",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = scoreColor
                                )
                            }

                            LinearProgressIndicator(
                                progress = { telemetry.reliabilityScore / 100f },
                                color = scoreColor,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                            )

                            Text(
                                text = if (telemetry.reliabilityScore >= 80) {
                                    strings.batteryReliabilityHealthy
                                } else {
                                    strings.batteryReliabilityAtRisk
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = scoreColor,
                                fontWeight = FontWeight.Medium
                            )

                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.PhoneAndroid,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "${telemetry.manufacturer} ${telemetry.model} • ${telemetry.oemFamily.name} • API ${telemetry.androidVersion}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Live System Battery Telemetry Grid
                item(key = "battery_live_telemetry") {
                    val chargeSourceText = when (telemetry.chargeSource) {
                        ChargeSourceCode.AC -> strings.batteryChargeSourceAc
                        ChargeSourceCode.USB -> strings.batteryChargeSourceUsb
                        ChargeSourceCode.WIRELESS -> strings.batteryChargeSourceWireless
                        ChargeSourceCode.BATTERY -> strings.batteryChargeSourceOnBattery
                    }
                    val healthText = when (telemetry.healthStatus) {
                        BatteryHealthCode.GOOD -> strings.batteryHealthGood
                        BatteryHealthCode.OVERHEAT -> strings.batteryHealthOverheat
                        BatteryHealthCode.DEAD -> strings.batteryHealthDead
                        BatteryHealthCode.OVER_VOLTAGE -> strings.batteryHealthOverVoltage
                        BatteryHealthCode.COLD -> strings.batteryHealthCold
                        BatteryHealthCode.UNKNOWN -> strings.batteryHealthUnknown
                    }
                    val tempFormatted = String.format(Locale.US, "%.1f °C", telemetry.temperatureCelsius)

                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                maxItemsInEachRow = 2,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BatteryMetricTile(
                                    icon = if (telemetry.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryFull,
                                    label = strings.batteryLevelLabel,
                                    value = "${telemetry.levelPercent}% • $chargeSourceText",
                                    accentColor = if (telemetry.levelPercent <= 15 && !telemetry.isCharging) StatusWarning else StatusConnected,
                                    modifier = Modifier.weight(1f)
                                )
                                BatteryMetricTile(
                                    icon = Icons.Default.Thermostat,
                                    label = strings.batteryTempLabel,
                                    value = tempFormatted,
                                    accentColor = if (telemetry.temperatureCelsius >= 43f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                BatteryMetricTile(
                                    icon = Icons.Default.ElectricBolt,
                                    label = strings.batteryVoltageLabel,
                                    value = if (telemetry.voltageMv > 0) "${telemetry.voltageMv} mV" else "—",
                                    accentColor = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                BatteryMetricTile(
                                    icon = Icons.Default.Security,
                                    label = strings.batteryHealthLabel,
                                    value = healthText,
                                    accentColor = if (telemetry.healthStatus == BatteryHealthCode.GOOD || telemetry.healthStatus == BatteryHealthCode.UNKNOWN) StatusConnected else StatusWarning,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Power Saver, Doze & Background Restriction rows
                            BatteryStatusRow(
                                label = strings.batteryDozeOptimizationLabel,
                                value = if (telemetry.isIgnoringBatteryOptimization) strings.statusReady else strings.statusActionRequired,
                                isHealthy = telemetry.isIgnoringBatteryOptimization
                            )
                            BatteryStatusRow(
                                label = strings.batteryBgRestrictionLabel,
                                value = if (telemetry.isBackgroundRestricted) strings.batteryBgRestricted else strings.batteryBgUnrestricted,
                                isHealthy = !telemetry.isBackgroundRestricted
                            )
                            BatteryStatusRow(
                                label = strings.batteryPowerSaverLabel,
                                value = if (telemetry.isPowerSaveMode) strings.batteryPowerSaverOn else strings.batteryPowerSaverOff,
                                isHealthy = !telemetry.isPowerSaveMode
                            )
                        }
                    }
                }

                // 3. OEM Anti-Kill Checklist Header + Quick Settings Buttons
                item(key = "oem_checklist_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${strings.batteryOemPreventionTitle} (${telemetry.manufacturer})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!telemetry.isIgnoringBatteryOptimization) {
                                Button(
                                    onClick = { onExecuteAction(BatterySettingsAction.IGNORE_BATTERY_OPTIMIZATION) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("battery_fix_doze_btn")
                                ) {
                                    Icon(Icons.Default.BatterySaver, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.batteryFixOptimizationButton)
                                }
                            }
                            FilledTonalButton(
                                onClick = { onExecuteAction(BatterySettingsAction.OEM_AUTOSTART) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("battery_open_oem_btn")
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.batteryOpenOemSettingsButton)
                            }
                            OutlinedButton(
                                onClick = { onExecuteAction(BatterySettingsAction.POWER_SAVER_SETTINGS) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("battery_open_power_saver_btn")
                            ) {
                                Text(strings.batteryOpenPowerSaverButton)
                            }
                        }
                    }
                }

                // 4. OEM Checklist Action Cards
                itemsIndexed(
                    items = oemChecklist,
                    key = { index, item -> "${index}_${item.actionType.name}" }
                ) { index, item ->
                    OemBatteryRecommendationCard(
                        item = item,
                        actionLabel = when (item.actionType) {
                            BatterySettingsAction.IGNORE_BATTERY_OPTIMIZATION -> strings.batteryFixOptimizationButton
                            BatterySettingsAction.OEM_AUTOSTART -> strings.batteryOpenOemSettingsButton
                            BatterySettingsAction.POWER_SAVER_SETTINGS -> strings.batteryOpenPowerSaverButton
                            BatterySettingsAction.APP_DETAILS -> strings.batteryOpenAppInfoButton
                        },
                        testTag = "battery_checklist_action_$index",
                        onAction = { onExecuteAction(item.actionType) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BatteryMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun BatteryStatusRow(
    label: String,
    value: String,
    isHealthy: Boolean
) {
    val tint = if (isHealthy) StatusConnected else StatusWarning
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isHealthy) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = tint
            )
        }
    }
}

@Composable
private fun OemBatteryRecommendationCard(
    item: OemBatteryActionItem,
    actionLabel: String,
    testTag: String,
    onAction: () -> Unit
) {
    val accent = if (item.isWarning) StatusWarning else StatusConnected
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (item.isWarning) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = accent
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = item.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FilledTonalButton(
                onClick = onAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(testTag)
            ) {
                Text(actionLabel)
            }
        }
    }
}
