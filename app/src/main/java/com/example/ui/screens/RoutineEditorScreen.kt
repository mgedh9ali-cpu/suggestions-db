@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.routines.Routine
import com.example.routines.RoutineAction
import com.example.routines.RoutineCondition
import com.example.routines.RoutineTrigger
import com.example.ui.components.ActionButton
import com.example.ui.components.GlassCard
import com.example.ui.components.InfoNote
import com.example.ui.components.SectionTitle
import com.example.ui.i18n.CareText
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.util.rememberVpnHaptics
import com.example.ui.viewmodel.RoutinesViewModel
import java.util.Calendar

/** Text a person has typed into the add dialogs, kept as strings until it is validated. */
private data class Params(
    val n1: String = "",
    val n2: String = "",
    val n3: String = "",
    val n4: String = "",
    val text1: String = "",
    val text2: String = "",
    val days: Set<Int> = emptySet(),
    val choice: String = "",
    val packageName: String = ""
)

private enum class Kind { TRIGGER, CONDITION, ACTION }

@Composable
fun RoutineEditorScreen(
    routineId: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    vm: RoutinesViewModel = viewModel()
) {
    val strings = LocalAppStrings.current
    val text = remember(strings.isArabic) { CareText(strings.isArabic) }
    val haptics = rememberVpnHaptics()
    val allRoutines by vm.routines.collectAsStateWithLifecycle()

    val existing = remember(routineId) { routineId?.let { vm.routineById(it) } }
    var name by remember(routineId) { mutableStateOf(existing?.name ?: "") }
    var iconKey by remember(routineId) { mutableStateOf(existing?.iconKey ?: "bolt") }
    var revert by remember(routineId) { mutableStateOf(existing?.revertWhenEnds ?: false) }
    val triggers = remember(routineId) {
        mutableStateListOf<RoutineTrigger>().also { it.addAll(existing?.triggers ?: listOf(RoutineTrigger.Manual)) }
    }
    val conditions = remember(routineId) {
        mutableStateListOf<RoutineCondition>().also { it.addAll(existing?.conditions ?: emptyList()) }
    }
    val actions = remember(routineId) {
        mutableStateListOf<RoutineAction>().also { it.addAll(existing?.actions ?: emptyList()) }
    }

    var dialogKind by remember { mutableStateOf<Kind?>(null) }
    var showErrors by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    val dirty = name != (existing?.name ?: "") ||
        revert != (existing?.revertWhenEnds ?: false) ||
        triggers.toList() != (existing?.triggers ?: listOf(RoutineTrigger.Manual)) ||
        conditions.toList() != (existing?.conditions ?: emptyList<RoutineCondition>()) ||
        actions.toList() != (existing?.actions ?: emptyList<RoutineAction>())

    val canRevert = triggers.any { it.endKey() != null }
    // A trigger that was removed can leave "restore settings" switched on with nothing to end it.
    LaunchedEffect(canRevert) { if (!canRevert) revert = false }

    val nameMissing = name.isBlank()
    val actionsMissing = actions.isEmpty()

    fun trySave() {
        if (nameMissing || actionsMissing) {
            showErrors = true
            return
        }
        val base = existing ?: Routine(name = name.trim())
        vm.save(
            base.copy(
                name = name.trim(),
                iconKey = iconKey,
                triggers = triggers.toList().ifEmpty { listOf(RoutineTrigger.Manual) },
                conditions = conditions.toList(),
                actions = actions.toList(),
                revertWhenEnds = revert && canRevert
            )
        )
        onBack()
    }

    // A routine always keeps one trigger: removing the last one turns it into a manual routine.
    fun removeTrigger(index: Int) {
        if (triggers.size > 1) {
            triggers.removeAt(index)
        } else {
            triggers[0] = RoutineTrigger.Manual
        }
    }

    fun requestBack() {
        if (dirty) confirmDiscard = true else onBack()
    }
    BackHandler(onBack = ::requestBack)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) text.editorNew else text.editorEdit, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = ::requestBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = text.back)
                    }
                },
                actions = {
                    TextButton(onClick = { haptics.click(); trySave() }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(text.save, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(text.nameLabel) },
                    isError = showErrors && nameMissing,
                    supportingText = { if (showErrors && nameMissing) Text(text.nameRequired) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("bolt", "moon", "sun", "battery", "plug", "headphones", "car", "focus", "broom", "shield", "flashlight", "work")
                        .forEach { key ->
                            FilterChip(
                                selected = iconKey == key,
                                onClick = { haptics.tick(); iconKey = key },
                                label = { Icon(routineIcon(key), contentDescription = key, modifier = Modifier.size(20.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                }
            }

            // ---- triggers
            item { SectionTitle(text.triggersTitle) }
            items(triggers.size, key = { "trg$it" }) { index ->
                ItemRow(
                    label = text.trigger(triggers[index]),
                    removeLabel = text.remove,
                    onRemove = { removeTrigger(index) }
                )
            }
            item { OutlinedButton(onClick = { dialogKind = Kind.TRIGGER }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Default.Add, contentDescription = null); Text(" " + text.addTrigger)
            } }

            // ---- conditions
            item { SectionTitle(text.conditionsTitle) }
            items(conditions.size, key = { "cnd$it" }) { index ->
                ItemRow(label = text.condition(conditions[index]), removeLabel = text.remove, onRemove = { conditions.removeAt(index) })
            }
            item { OutlinedButton(onClick = { dialogKind = Kind.CONDITION }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Default.Add, contentDescription = null); Text(" " + text.addCondition)
            } }

            // ---- steps
            item { SectionTitle(text.actionsTitle) }
            if (showErrors && actionsMissing) {
                item { Text(text.actionsRequired, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
            items(actions.size, key = { "act$it" }) { index ->
                ItemRow(
                    label = "${index + 1}. " + text.action(actions[index]) { id -> allRoutines.firstOrNull { it.id == id }?.name },
                    removeLabel = text.remove,
                    onRemove = { actions.removeAt(index) },
                    onUp = if (index > 0) ({ val moved = actions.removeAt(index); actions.add(index - 1, moved) }) else null,
                    onDown = if (index < actions.size - 1) ({ val moved = actions.removeAt(index); actions.add(index + 1, moved) }) else null,
                    upLabel = text.moveUp,
                    downLabel = text.moveDown
                )
            }
            item { OutlinedButton(onClick = { dialogKind = Kind.ACTION }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Default.Add, contentDescription = null); Text(" " + text.addAction)
            } }

            // ---- revert mode
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text.revertTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (canRevert) text.revertBody else text.revertUnavailable,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = revert && canRevert, onCheckedChange = { revert = it }, enabled = canRevert)
                    }
                }
            }
            item { InfoNote(text.safetyNote) }
            item { ActionButton(label = text.save, onClick = { haptics.click(); trySave() }) }
        }
    }

    dialogKind?.let { kind ->
        AddItemDialog(
            kind = kind,
            text = text,
            vm = vm,
            otherRoutines = allRoutines.filter { it.id != existing?.id },
            onDismiss = { dialogKind = null },
            onTrigger = { triggers.add(it); dialogKind = null },
            onCondition = { conditions.add(it); dialogKind = null },
            onAction = { actions.add(it); dialogKind = null }
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(text.discardTitle) },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; onBack() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(text.discard, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text(text.keepEditing) }
            }
        )
    }
}

@Composable
private fun ItemRow(
    label: String,
    removeLabel: String,
    onRemove: () -> Unit,
    onUp: (() -> Unit)? = null,
    onDown: (() -> Unit)? = null,
    upLabel: String = "",
    downLabel: String = ""
) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (onUp != null) IconButton(onClick = onUp, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.ArrowUpward, contentDescription = upLabel)
            }
            if (onDown != null) IconButton(onClick = onDown, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.ArrowDownward, contentDescription = downLabel)
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Close, contentDescription = removeLabel)
            }
        }
    }
}

// =========================================================================== add dialog

@Composable
private fun AddItemDialog(
    kind: Kind,
    text: CareText,
    vm: RoutinesViewModel,
    otherRoutines: List<Routine>,
    onDismiss: () -> Unit,
    onTrigger: (RoutineTrigger) -> Unit,
    onCondition: (RoutineCondition) -> Unit,
    onAction: (RoutineAction) -> Unit
) {
    var selectedKey by remember { mutableStateOf<String?>(null) }
    var params by remember { mutableStateOf(Params()) }
    var invalid by remember { mutableStateOf(false) }
    var pickingApp by remember { mutableStateOf(false) }

    val options = when (kind) {
        Kind.TRIGGER -> text.triggerTypes
        Kind.CONDITION -> text.conditionTypes
        Kind.ACTION -> text.actionTypes
    }

    if (selectedKey == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(text.chooseType) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    options.forEach { (key, label) ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    selectedKey = key
                                    params = defaultParams(kind, key, otherRoutines)
                                    // Types without parameters are added right away.
                                    if (!needsParameters(kind, key)) {
                                        when (kind) {
                                            Kind.TRIGGER -> buildTrigger(key, params)?.let(onTrigger)
                                            Kind.CONDITION -> buildCondition(key, params)?.let(onCondition)
                                            Kind.ACTION -> buildAction(key, params)?.let(onAction)
                                        }
                                    }
                                }
                                .padding(vertical = 12.dp)
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(text.cancel) } }
        )
        return
    }

    val key = selectedKey ?: return
    val label = options.firstOrNull { it.first == key }?.second ?: key
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ParameterForm(kind, key, params, { params = it; invalid = false }, text, otherRoutines) { pickingApp = true }
                if (invalid) Text(text.invalidValue, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val ok = when (kind) {
                        Kind.TRIGGER -> buildTrigger(key, params)?.also(onTrigger) != null
                        Kind.CONDITION -> buildCondition(key, params)?.also(onCondition) != null
                        Kind.ACTION -> buildAction(key, params)?.also(onAction) != null
                    }
                    if (!ok) invalid = true
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(text.add) }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(text.cancel) } }
    )

    if (pickingApp) {
        AppPickerDialog(
            vm = vm,
            text = text,
            onPick = { params = params.copy(packageName = it); invalid = false; pickingApp = false },
            onDismiss = { pickingApp = false }
        )
    }
}

private fun needsParameters(kind: Kind, key: String): Boolean = when (kind) {
    Kind.TRIGGER -> key in setOf(
        "time", "app_opened", "app_closed", "wifi_connected", "wifi_disconnected",
        "bt_connected", "bt_disconnected", "battery_below"
    )
    Kind.CONDITION -> key in setOf("time_between", "days", "battery_above", "battery_below", "on_wifi")
    Kind.ACTION -> key !in setOf("free_memory", "clear_cache", "security_scan")
}

private fun defaultParams(kind: Kind, key: String, otherRoutines: List<Routine>): Params = when {
    kind == Kind.TRIGGER && key == "time" -> Params(n1 = "8", n2 = "0")
    kind == Kind.TRIGGER && key == "battery_below" -> Params(n1 = "20")
    kind == Kind.CONDITION && key == "time_between" -> Params(n1 = "22", n2 = "0", n3 = "6", n4 = "0")
    kind == Kind.CONDITION && key.startsWith("battery") -> Params(n1 = "50")
    kind == Kind.ACTION && (key == "brightness" || key.endsWith("volume")) -> Params(n1 = "50")
    kind == Kind.ACTION && key == "ringer_mode" -> Params(choice = "1")
    kind == Kind.ACTION && (key == "dnd" || key == "battery_saver") -> Params(choice = "on")
    kind == Kind.ACTION && key == "flashlight" -> Params(choice = "2")
    kind == Kind.ACTION && key == "vibrate" -> Params(n1 = "300")
    kind == Kind.ACTION && key == "wait" -> Params(n1 = "10")
    kind == Kind.ACTION && key == "screen_timeout" -> Params(n1 = "30")
    kind == Kind.ACTION && key == "panel" -> Params(choice = RoutineAction.PANEL_WIFI)
    kind == Kind.ACTION && key == "vpn_rule" -> Params(choice = "connect")
    kind == Kind.ACTION && key == "run_routine" -> Params(choice = otherRoutines.firstOrNull()?.id ?: "")
    else -> Params()
}

// =========================================================================== forms

@Composable
private fun ParameterForm(
    kind: Kind,
    key: String,
    params: Params,
    onChange: (Params) -> Unit,
    text: CareText,
    otherRoutines: List<Routine>,
    onPickApp: () -> Unit
) {
    when (kind) {
        Kind.TRIGGER -> when (key) {
            "time" -> {
                NumberField(text.hourLabel, params.n1) { onChange(params.copy(n1 = it)) }
                NumberField(text.minuteLabel, params.n2) { onChange(params.copy(n2 = it)) }
                DayChips(params.days, text) { onChange(params.copy(days = it)) }
            }
            "app_opened", "app_closed" -> AppField(params.packageName, text, onPickApp)
            "wifi_connected", "wifi_disconnected" -> TextField(text.ssidLabel, params.text1) { onChange(params.copy(text1 = it)) }
            "bt_connected", "bt_disconnected" -> TextField(text.deviceLabel, params.text1) { onChange(params.copy(text1 = it)) }
            "battery_below" -> NumberField(text.percentLabel, params.n1) { onChange(params.copy(n1 = it)) }
        }
        Kind.CONDITION -> when (key) {
            "time_between" -> {
                Text(text.startLabel, style = MaterialTheme.typography.labelLarge)
                NumberField(text.hourLabel, params.n1) { onChange(params.copy(n1 = it)) }
                NumberField(text.minuteLabel, params.n2) { onChange(params.copy(n2 = it)) }
                Text(text.endLabel, style = MaterialTheme.typography.labelLarge)
                NumberField(text.hourLabel, params.n3) { onChange(params.copy(n3 = it)) }
                NumberField(text.minuteLabel, params.n4) { onChange(params.copy(n4 = it)) }
            }
            "days" -> DayChips(params.days, text) { onChange(params.copy(days = it)) }
            "battery_above", "battery_below" -> NumberField(text.percentLabel, params.n1) { onChange(params.copy(n1 = it)) }
            "on_wifi" -> TextField(text.ssidLabel, params.text1) { onChange(params.copy(text1 = it)) }
        }
        Kind.ACTION -> when (key) {
            "brightness", "media_volume", "ring_volume" -> NumberField(text.percentLabel, params.n1) { onChange(params.copy(n1 = it)) }
            "ringer_mode" -> ChoiceChips(listOf("0", "1", "2"), params.choice, { text.ringer(it.toInt()) }) { onChange(params.copy(choice = it)) }
            "dnd", "battery_saver" -> ChoiceChips(listOf("on", "off"), params.choice, { if (it == "on") text.on else text.off }) { onChange(params.copy(choice = it)) }
            "flashlight" -> ChoiceChips(listOf("0", "1", "2"), params.choice, { when (it) { "0" -> text.off; "1" -> text.on; else -> text.toggle } }) { onChange(params.copy(choice = it)) }
            "open_app" -> AppField(params.packageName, text, onPickApp)
            "open_url" -> TextField(text.urlLabel, params.text1, KeyboardType.Uri) { onChange(params.copy(text1 = it)) }
            "notify" -> {
                TextField(text.titleLabel, params.text1) { onChange(params.copy(text1 = it)) }
                TextField(text.textLabel, params.text2) { onChange(params.copy(text2 = it)) }
            }
            "speak" -> TextField(text.textLabel, params.text1) { onChange(params.copy(text1 = it)) }
            "vibrate" -> NumberField(text.millisLabel, params.n1) { onChange(params.copy(n1 = it)) }
            "wait", "screen_timeout" -> NumberField(text.secondsLabel, params.n1) { onChange(params.copy(n1 = it)) }
            "panel" -> ChoiceChips(RoutineAction.PANELS, params.choice, { text.panel(it) }) { onChange(params.copy(choice = it)) }
            "vpn_rule" -> {
                TextField(text.ruleLabel, params.text1) { onChange(params.copy(text1 = it)) }
                ChoiceChips(listOf("connect", "disconnect"), params.choice, { if (it == "connect") text.connect else text.disconnect }) { onChange(params.copy(choice = it)) }
            }
            "run_routine" -> ChoiceChips(otherRoutines.map { it.id }, params.choice, { id -> otherRoutines.firstOrNull { it.id == id }?.name ?: id }) { onChange(params.copy(choice = it)) }
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c.isDigit() }.take(6)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun TextField(
    label: String,
    value: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(200)) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun AppField(packageName: String, text: CareText, onPick: () -> Unit) {
    OutlinedButton(onClick = onPick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(if (packageName.isBlank()) text.chooseApp else packageName, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DayChips(days: Set<Int>, text: CareText, onChange: (Set<Int>) -> Unit) {
    val order = listOf(
        Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
        Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY
    )
    Text(text.daysHint, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        order.forEach { day ->
            FilterChip(
                selected = day in days,
                onClick = { onChange(if (day in days) days - day else days + day) },
                label = { Text(text.dayName(day)) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }
    }
}

@Composable
private fun ChoiceChips(options: List<String>, selected: String, label: (String) -> String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = selected == option,
                onClick = { onSelect(option) },
                label = { Text(label(option)) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }
    }
}

@Composable
private fun AppPickerDialog(vm: RoutinesViewModel, text: CareText, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.loadApps() }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query, true) || it.packageName.contains(query, true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text.chooseApp) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text(text.searchApps) },
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(filtered, key = { it.packageName }) { app ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onPick(app.packageName) }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(app.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(text.cancel) } }
    )
}

// =========================================================================== builders

private fun intIn(value: String, range: IntRange): Int? = value.trim().toIntOrNull()?.takeIf { it in range }

private fun buildTrigger(key: String, p: Params): RoutineTrigger? = when (key) {
    "time" -> {
        val h = intIn(p.n1, 0..23)
        val m = intIn(p.n2, 0..59)
        if (h != null && m != null) RoutineTrigger.TimeOfDay(h, m, p.days) else null
    }
    "manual" -> RoutineTrigger.Manual
    "charger_connected" -> RoutineTrigger.ChargerConnected
    "charger_disconnected" -> RoutineTrigger.ChargerDisconnected
    "battery_below" -> intIn(p.n1, 1..99)?.let { RoutineTrigger.BatteryBelow(it) }
    "wifi_connected" -> RoutineTrigger.WifiConnected(p.text1.trim().ifBlank { null })
    "wifi_disconnected" -> RoutineTrigger.WifiDisconnected(p.text1.trim().ifBlank { null })
    "bt_connected" -> RoutineTrigger.BluetoothConnected(p.text1.trim().ifBlank { null })
    "bt_disconnected" -> RoutineTrigger.BluetoothDisconnected(p.text1.trim().ifBlank { null })
    "headphones_connected" -> RoutineTrigger.HeadphonesConnected
    "headphones_disconnected" -> RoutineTrigger.HeadphonesDisconnected
    "app_opened" -> p.packageName.takeIf { it.isNotBlank() }?.let { RoutineTrigger.AppOpened(it) }
    "app_closed" -> p.packageName.takeIf { it.isNotBlank() }?.let { RoutineTrigger.AppClosed(it) }
    "screen_unlocked" -> RoutineTrigger.ScreenUnlocked
    "airplane_on" -> RoutineTrigger.AirplaneOn
    "airplane_off" -> RoutineTrigger.AirplaneOff
    "shake" -> RoutineTrigger.Shake
    else -> null
}

private fun buildCondition(key: String, p: Params): RoutineCondition? = when (key) {
    "time_between" -> {
        val sh = intIn(p.n1, 0..23); val sm = intIn(p.n2, 0..59)
        val eh = intIn(p.n3, 0..23); val em = intIn(p.n4, 0..59)
        if (sh != null && sm != null && eh != null && em != null) {
            RoutineCondition.TimeBetween(sh * 60 + sm, eh * 60 + em)
        } else null
    }
    "days" -> if (p.days.isEmpty()) null else RoutineCondition.DaysOfWeek(p.days)
    "battery_above" -> intIn(p.n1, 0..100)?.let { RoutineCondition.BatteryAbove(it) }
    "battery_below" -> intIn(p.n1, 0..100)?.let { RoutineCondition.BatteryBelow(it) }
    "charging" -> RoutineCondition.Charging
    "not_charging" -> RoutineCondition.NotCharging
    "on_wifi" -> p.text1.trim().takeIf { it.isNotEmpty() }?.let { RoutineCondition.OnWifi(it) }
    else -> null
}

private fun buildAction(key: String, p: Params): RoutineAction? = when (key) {
    "brightness" -> intIn(p.n1, 0..100)?.let { RoutineAction.SetBrightness(it) }
    "media_volume" -> intIn(p.n1, 0..100)?.let { RoutineAction.SetMediaVolume(it) }
    "ring_volume" -> intIn(p.n1, 0..100)?.let { RoutineAction.SetRingVolume(it) }
    "ringer_mode" -> p.choice.toIntOrNull()?.takeIf { it in 0..2 }?.let { RoutineAction.SetRingerMode(it) }
    "dnd" -> RoutineAction.SetDnd(p.choice != "off")
    "flashlight" -> p.choice.toIntOrNull()?.takeIf { it in 0..2 }?.let { RoutineAction.Flashlight(it) }
    "open_app" -> p.packageName.takeIf { it.isNotBlank() }?.let { RoutineAction.OpenApp(it) }
    "open_url" -> p.text1.trim().takeIf { it.startsWith("http://") || it.startsWith("https://") }?.let { RoutineAction.OpenUrl(it) }
    "notify" -> if (p.text1.isBlank() && p.text2.isBlank()) null else RoutineAction.ShowNotification(p.text1.trim(), p.text2.trim())
    "speak" -> p.text1.trim().takeIf { it.isNotEmpty() }?.let { RoutineAction.Speak(it) }
    "vibrate" -> intIn(p.n1, 10..5000)?.let { RoutineAction.Vibrate(it) }
    "wait" -> intIn(p.n1, 1..RoutineAction.MAX_WAIT_SECONDS)?.let { RoutineAction.Wait(it) }
    "screen_timeout" -> intIn(p.n1, 5..1800)?.let { RoutineAction.SetScreenTimeout(it) }
    "battery_saver" -> RoutineAction.BatterySaver(p.choice != "off")
    "panel" -> p.choice.takeIf { it in RoutineAction.PANELS }?.let { RoutineAction.OpenSystemPanel(it) }
    "vpn_rule" -> p.text1.trim().takeIf { it.isNotEmpty() }?.let { RoutineAction.RunVpnRule(it, p.choice != "disconnect") }
    "free_memory" -> RoutineAction.FreeMemory
    "clear_cache" -> RoutineAction.ClearOwnCache
    "security_scan" -> RoutineAction.SecurityScan
    "run_routine" -> p.choice.takeIf { it.isNotBlank() }?.let { RoutineAction.RunRoutine(it) }
    else -> null
}
