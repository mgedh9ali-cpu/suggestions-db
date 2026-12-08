@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.automation.PinnedShortcutHelper
import com.example.care.FixAction
import com.example.care.launchFix
import com.example.routines.Routine
import com.example.routines.RoutineTemplates
import com.example.routines.RoutineTrigger
import com.example.ui.components.GlassCard
import com.example.ui.components.InfoNote
import com.example.ui.components.SectionTitle
import com.example.ui.i18n.CareText
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusWarning
import com.example.ui.util.rememberVpnHaptics
import com.example.ui.viewmodel.RoutinesViewModel

fun routineIcon(key: String): ImageVector = when (key) {
    "moon" -> Icons.Default.Bedtime
    "sun" -> Icons.Default.WbSunny
    "battery" -> Icons.Default.BatteryAlert
    "plug" -> Icons.Default.Power
    "headphones" -> Icons.Default.Headphones
    "car" -> Icons.Default.DirectionsCar
    "focus" -> Icons.Default.Timer
    "broom" -> Icons.Default.CleaningServices
    "shield" -> Icons.Default.Shield
    "flashlight" -> Icons.Default.FlashlightOn
    "work" -> Icons.Default.Work
    else -> Icons.Default.FlashOn
}

@Composable
fun RoutinesScreen(
    onOpenEditor: (String?) -> Unit,
    modifier: Modifier = Modifier,
    vm: RoutinesViewModel = viewModel()
) {
    val strings = LocalAppStrings.current
    val text = remember(strings.isArabic) { CareText(strings.isArabic) }
    val context = LocalContext.current
    val haptics = rememberVpnHaptics()
    val routines by vm.routines.collectAsStateWithLifecycle()
    val engineEnabled by vm.engineEnabled.collectAsStateWithLifecycle()
    val access by vm.access.collectAsStateWithLifecycle()
    val toast by vm.toast.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<Routine?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshAccess()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(toast) {
        val kind = toast
        if (kind != null) {
            snackbar.showSnackbar(if (kind == RoutinesViewModel.ToastKind.STARTED) text.routineStarted else text.routineAdded)
            vm.consumeToast()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!engineEnabled) {
                item {
                    GlassCard(accent = StatusWarning) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Default.Pause, contentDescription = null, tint = StatusWarning)
                            Text(text.enginePaused, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            item { SectionTitle(text.myRoutines) }
            if (routines.isEmpty()) {
                item {
                    Text(text.noRoutines, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(routines, key = { it.id }) { routine ->
                RoutineCard(
                    routine = routine,
                    text = text,
                    onToggle = { haptics.tick(); vm.setEnabled(routine.id, it) },
                    onRun = { haptics.click(); vm.run(routine.id) },
                    onEdit = { onOpenEditor(routine.id) },
                    onPin = { PinnedShortcutHelper.pinRoutineToHomeScreen(context, routine, strings.isArabic) },
                    onDelete = { pendingDelete = routine }
                )
            }

            item { SectionTitle(text.accessTitle) }
            item {
                GlassCard {
                    AccessRow(text.accessWriteSettings, access.writeSettings, text) { context.launchFix(vm.writeSettingsFix()) }
                    AccessRow(text.accessDnd, access.doNotDisturb, text) { context.launchFix(vm.dndFix()) }
                    AccessRow(text.accessOverlay, access.overlay, text) { context.launchFix(vm.overlayFix()) }
                    AccessRow(text.accessExactAlarm, access.exactAlarm, text) { context.launchFix(vm.exactAlarmFix()) }
                    AccessRow(text.accessNotifications, access.notifications, text) { context.launchFix(vm.notificationsFix()) }
                    AccessRow(text.accessLocation, access.location, text) { context.launchFix(vm.permissionsFix()) }
                    AccessRow(text.accessBluetooth, access.bluetooth, text) { context.launchFix(vm.permissionsFix()) }
                    InfoNote(text.safetyNote)
                }
            }

            item { SectionTitle(text.gallery) }
            items(RoutineTemplates.all, key = { "t_" + it.id }) { template ->
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(routineIcon(template.iconKey), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(template.name(strings.isArabic), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(template.description(strings.isArabic), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalButton(
                            onClick = { haptics.click(); vm.addTemplate(template, strings.isArabic) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text(text.add) }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { haptics.click(); onOpenEditor(null) },
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text(text.newRoutine) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
        )
    }

    pendingDelete?.let { routine ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(text.deleteRoutineTitle) },
            text = { Text(text.deleteRoutineBody(routine.name)) },
            confirmButton = {
                TextButton(
                    onClick = { vm.delete(routine.id); pendingDelete = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(text.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text(text.cancel) }
            }
        )
    }
}

@Composable
private fun AccessRow(label: String, granted: Boolean, text: CareText, onGrant: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (granted) {
            Text(text.accessGranted, style = MaterialTheme.typography.labelLarge, color = StatusConnected, fontWeight = FontWeight.SemiBold)
        } else {
            OutlinedButton(onClick = onGrant, modifier = Modifier.heightIn(min = 48.dp)) { Text(text.grant) }
        }
    }
}

@Composable
private fun RoutineCard(
    routine: Routine,
    text: CareText,
    onToggle: (Boolean) -> Unit,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val lastRun = if (routine.lastRunAt > 0) {
        text.lastRun(
            DateUtils.getRelativeTimeSpanString(
                routine.lastRunAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
            ).toString()
        )
    } else text.neverRun
    val trigger = routine.triggers.firstOrNull()?.let { text.trigger(it) } ?: text.trigger(RoutineTrigger.Manual)

    GlassCard(accent = if (routine.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.8f) else null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                routineIcon(routine.iconKey),
                contentDescription = null,
                tint = if (routine.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(routine.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    trigger + if (routine.triggers.size > 1) " +${routine.triggers.size - 1}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(checked = routine.enabled, onCheckedChange = onToggle)
        }
        Text(
            "$lastRun · ${text.runCount(routine.runCount)} · ${routine.actions.size}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = onRun, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(" " + text.run)
            }
            OutlinedButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(" " + text.edit)
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = routine.name)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text(text.pinShortcut) }, onClick = { menuOpen = false; onPin() })
                    DropdownMenuItem(
                        text = { Text(text.delete, color = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }
    }
}
