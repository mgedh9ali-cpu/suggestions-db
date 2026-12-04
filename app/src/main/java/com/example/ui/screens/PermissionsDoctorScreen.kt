package com.example.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.automation.DeviceHealthStatus
import com.example.automation.OemCompatibilityManager
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusWarning

@Composable
fun PermissionsDoctorScreen(
    deviceHealth: DeviceHealthStatus,
    oemManager: OemCompatibilityManager,
    onRefresh: () -> Unit,
    onOpenBatteryDoctor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    fun openSetting(opened: Boolean) {
        if (!opened) Toast.makeText(
            context,
            if (strings.isArabic) "تعذّر فتح الإعداد من هذا الجهاز." else "This system setting could not be opened.",
            Toast.LENGTH_LONG
        ).show()
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Automatically refresh permission status when returning from System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) openSetting(oemManager.openAppNotificationSettings())
        onRefresh()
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "doctor_hero") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.doctorTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onRefresh,
                                    modifier = Modifier.testTag("doctor_refresh_button")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = strings.refreshLabel)
                                }
                            }
                            Text(
                                text = strings.doctorSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                        text = "${strings.deviceManufacturerLabel}: ${deviceHealth.manufacturer} ${deviceHealth.model} (API ${deviceHealth.androidVersion})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = onOpenBatteryDoctor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("doctor_open_battery_doctor_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BatterySaver,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(strings.batteryDoctorTitle)
                            }
                        }
                    }
                }
            }

            // 1. Accessibility Service
            item(key = "check_accessibility") {
                HealthCheckCard(
                    icon = Icons.Default.AccessibilityNew,
                    title = strings.checkAccessibilityTitle,
                    description = strings.checkAccessibilityDesc,
                    isHealthy = deviceHealth.isAccessibilityEnabled,
                    actionLabel = strings.openSettings,
                    testTag = "doctor_accessibility_btn",
                    onAction = { openSetting(oemManager.openAccessibilitySettings()) }
                )
            }

            // 2. Battery Optimization
            item(key = "check_battery") {
                HealthCheckCard(
                    icon = Icons.Default.BatteryChargingFull,
                    title = strings.checkBatteryTitle,
                    description = strings.checkBatteryDesc,
                    isHealthy = deviceHealth.isIgnoringBatteryOptimization,
                    actionLabel = strings.openSettings,
                    testTag = "doctor_battery_btn",
                    onAction = { openSetting(oemManager.requestIgnoreBatteryOptimization()) }
                )
            }

            // 3. Notifications (API 33+)
            item(key = "check_notifications") {
                HealthCheckCard(
                    icon = Icons.Default.NotificationsActive,
                    title = strings.checkNotificationsTitle,
                    description = strings.checkNotificationsDesc,
                    isHealthy = deviceHealth.isNotificationsGranted,
                    actionLabel = strings.openSettings,
                    testTag = "doctor_notifications_btn",
                    onAction = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            openSetting(oemManager.openAppNotificationSettings())
                        }
                    }
                )
            }

            // 4. Display Over Other Apps (Floating Bubble)
            item(key = "check_overlay") {
                HealthCheckCard(
                    icon = Icons.Default.BubbleChart,
                    title = strings.checkOverlayTitle,
                    description = strings.checkOverlayDesc,
                    isHealthy = deviceHealth.isOverlayGranted,
                    actionLabel = strings.openSettings,
                    testTag = "doctor_overlay_btn",
                    onAction = { openSetting(oemManager.openOverlaySettings()) }
                )
            }

            // 5. Notification Listener (OTP & Smart Auto-Reply)
            item(key = "check_notification_listener") {
                HealthCheckCard(
                    icon = Icons.Default.MarkEmailRead,
                    title = strings.checkNotificationListenerTitle,
                    description = strings.checkNotificationListenerDesc,
                    isHealthy = deviceHealth.isNotificationListenerEnabled,
                    actionLabel = strings.openSettings,
                    testTag = "doctor_notif_listener_btn",
                    onAction = { openSetting(oemManager.openNotificationListenerSettings()) }
                )
            }

            // 6. Modify System Settings (Auto-Restore Brightness)
            item(key = "check_write_settings") {
                HealthCheckCard(
                    icon = Icons.Default.BrightnessHigh,
                    title = strings.checkWriteSettingsTitle,
                    description = strings.checkWriteSettingsDesc,
                    isHealthy = deviceHealth.isWriteSettingsGranted,
                    actionLabel = strings.openSettings,
                    testTag = "doctor_write_settings_btn",
                    onAction = { openSetting(oemManager.openWriteSettings()) }
                )
            }

            // 7. Do Not Disturb Access
            item(key = "check_dnd_policy") {
                HealthCheckCard(
                    icon = Icons.Default.DoNotDisturbOn,
                    title = strings.checkDndPolicyTitle,
                    description = strings.checkDndPolicyDesc,
                    isHealthy = deviceHealth.isDndPolicyGranted,
                    actionLabel = strings.openSettings,
                    testTag = "doctor_dnd_policy_btn",
                    onAction = { openSetting(oemManager.openDndPolicySettings()) }
                )
            }

            // 8. OEM Autostart & Background Lock
            item(key = "check_oem") {
                val steps = oemManager.getOemInstructions(deviceHealth.oemFamily, strings.isArabic)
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
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.checkAutostartTitle, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    strings.checkAutostartDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${strings.oemGuideTitle} (${deviceHealth.manufacturer}):",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                steps.forEachIndexed { index, step ->
                                    Text(
                                        text = "${index + 1}. $step",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = { openSetting(oemManager.openOemAutostartSettings()) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("doctor_oem_autostart_btn")
                        ) {
                            Text(strings.openSettings)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthCheckCard(
    icon: ImageVector,
    title: String,
    description: String,
    isHealthy: Boolean,
    actionLabel: String,
    testTag: String,
    onAction: () -> Unit
) {
    val strings = LocalAppStrings.current
    val statusColor = if (isHealthy) StatusConnected else StatusWarning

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
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = statusColor
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isHealthy) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isHealthy) strings.statusReady else strings.statusActionRequired,
                        style = MaterialTheme.typography.labelLarge,
                        color = statusColor
                    )
                }

                if (!isHealthy) {
                    FilledTonalButton(
                        onClick = onAction,
                        modifier = Modifier.testTag(testTag)
                    ) {
                        Text(actionLabel)
                    }
                }
            }
        }
    }
}
