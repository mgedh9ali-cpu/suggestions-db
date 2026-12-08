@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.care.CarePermissions
import com.example.care.FixAction
import com.example.care.JunkCategory
import com.example.care.SecurityFinding
import com.example.care.Severity
import com.example.care.launchFix
import com.example.ui.components.ActionButton
import com.example.ui.components.GlassCard
import com.example.ui.components.InfoNote
import com.example.ui.components.PermissionCard
import com.example.ui.components.ScoreRing
import com.example.ui.components.SectionTitle
import com.example.ui.components.SeverityBadge
import com.example.ui.components.scoreColor
import com.example.ui.i18n.CareText
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.formatBytes
import com.example.ui.i18n.formatSignedBytes
import com.example.ui.util.rememberVpnHaptics
import com.example.ui.viewmodel.CareMessage
import com.example.ui.viewmodel.CareUiState
import com.example.ui.viewmodel.CareViewModel
import java.io.File

@Composable
fun CareScreen(
    onOpenBatteryDoctor: () -> Unit,
    modifier: Modifier = Modifier,
    vm: CareViewModel = viewModel()
) {
    val strings = LocalAppStrings.current
    val text = remember(strings.isArabic) { CareText(strings.isArabic) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = rememberVpnHaptics()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    // The user may come back from a system settings screen having granted access.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshAccess()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(tab, state.usageAccess, state.filesAccess) {
        when (tab) {
            1 -> vm.refreshStorage()
            2 -> vm.loadMemory()
            3 -> vm.loadBattery()
        }
    }

    val message = state.message
    LaunchedEffect(message) {
        if (message != null) {
            val shown = when (message) {
                is CareMessage.Freed -> text.freed(formatBytes(message.bytes))
                is CareMessage.DeleteIssues -> text.deleteIssues(message.count)
                CareMessage.TokenRotated -> text.tokenRotated
                CareMessage.Copied -> text.copied
            }
            snackbar.showSnackbar(shown)
            vm.consumeMessage()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TabRow(selectedTabIndex = tab) {
                val tabs = listOf(
                    text.tabSecurity to Icons.Default.Security,
                    text.tabClean to Icons.Default.CleaningServices,
                    text.tabMemory to Icons.Default.Memory,
                    text.tabBattery to Icons.Default.BatteryChargingFull
                )
                tabs.forEachIndexed { index, (label, icon) ->
                    Tab(
                        selected = tab == index,
                        onClick = {
                            haptics.tick()
                            tab = index
                        },
                        modifier = Modifier.heightIn(min = 56.dp),
                        text = {
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        icon = { Icon(icon, contentDescription = null) }
                    )
                }
            }
            when (tab) {
                0 -> SecurityTab(state, text, vm)
                1 -> CleanTab(state, text, vm)
                2 -> MemoryTab(state, text, vm)
                else -> BatteryTab(state, text, vm, onOpenBatteryDoctor)
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }
}

// ============================================================================ security

@Composable
private fun SecurityTab(state: CareUiState, text: CareText, vm: CareViewModel) {
    val context = LocalContext.current
    val haptics = rememberVpnHaptics()
    val clipboard = LocalClipboardManager.current
    val report = state.report

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(accent = report?.let { scoreColor(it.score) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (report != null) {
                        ScoreRing(
                            score = report.score,
                            color = scoreColor(report.score),
                            description = text.scoreDescription(report.score)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(text.scoreLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(text.grade(report.grade), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(text.issuesSummary(report.findings.count { it.severity != Severity.INFO }), style = MaterialTheme.typography.bodyMedium)
                            Text(text.appsScanned(report.appsScanned), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(text.scanNeverRun, style = MaterialTheme.typography.titleMedium)
                    }
                }
                ActionButton(
                    label = when {
                        state.scanning -> text.scanning
                        report == null -> text.scanFull
                        else -> text.scanAgain
                    },
                    onClick = { haptics.click(); vm.runSecurityScan() },
                    loading = state.scanning,
                    icon = Icons.Default.Security
                )
                InfoNote(text.scanLimits)
            }
        }

        if (report != null) {
            val grouped = report.findings.filter { it.severity != Severity.INFO } + report.findings.filter { it.severity == Severity.INFO }
            // Index in the key: one app can have two findings of the same kind.
            itemsIndexed(grouped, key = { index, f -> "$index|${f.id}|${f.packageName}" }) { _, finding ->
                FindingCard(finding, text) { context.launchFix(finding.fix) }
            }
        }

        item {
            GlassCard {
                SectionTitle(text.tokenTitle)
                Text(text.tokenBody, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = maskToken(state.token),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(state.token))
                            vm.notifyCopied()
                        },
                        modifier = Modifier.size(48.dp)
                    ) { Icon(Icons.Default.ContentCopy, contentDescription = text.copy) }
                }
                OutlinedButton(
                    onClick = { vm.rotateToken() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text(text.tokenRotate) }
            }
        }
    }
}

private fun maskToken(token: String): String =
    if (token.length < 12) "••••••••" else token.take(6) + "••••••••••••" + token.takeLast(4)

@Composable
private fun FindingCard(finding: SecurityFinding, text: CareText, onFix: () -> Unit) {
    val (title, advice) = text.finding(finding.id, finding.appLabel, finding.evidence)
    val severityLabel = when (finding.severity) {
        Severity.CRITICAL -> text.severityCritical
        Severity.HIGH -> text.severityHigh
        Severity.MEDIUM -> text.severityMedium
        Severity.LOW -> text.severityLow
        Severity.INFO -> text.severityInfo
    }
    var expanded by remember { mutableStateOf(false) }

    GlassCard(accent = if (finding.severity >= Severity.HIGH) MaterialTheme.colorScheme.error else null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SeverityBadge(severityLabel, finding.severity)
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
        }
        if (advice.isNotBlank()) {
            Text(advice, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val isList = finding.id == "app.sideloaded_summary"
        if (isList) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (expanded) text.hideList else text.showList(finding.evidence.size))
            }
            if (expanded) {
                finding.evidence.forEach {
                    Text("• $it", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (finding.fix != FixAction.None) {
            val label = if (finding.fix is FixAction.Uninstall) text.uninstall else text.fix
            OutlinedButton(onClick = onFix, modifier = Modifier.heightIn(min = 48.dp)) { Text(label) }
        }
    }
}

// ============================================================================ cleaning

@Composable
private fun CleanTab(state: CareUiState, text: CareText, vm: CareViewModel) {
    val context = LocalContext.current
    val haptics = rememberVpnHaptics()
    val result = state.cleanResult
    var confirming by remember { mutableStateOf(false) }

    val selectedBytes = result?.let { r -> state.selectedCategories.sumOf { r.group(it).totalBytes } } ?: 0L
    val selectedCount = result?.let { r -> state.selectedCategories.sumOf { r.group(it).count } } ?: 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        state.storage?.let { storage ->
            item {
                GlassCard {
                    Text(
                        text.storageLine(formatBytes(storage.usedBytes), formatBytes(storage.totalBytes), storage.usedPercent),
                        style = MaterialTheme.typography.titleSmall
                    )
                    LinearProgressIndicator(
                        progress = { storage.usedPercent / 100f },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 8.dp),
                        color = if (storage.usedPercent >= 90) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(text.ownCache(formatBytes(state.ownCacheBytes)), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    OutlinedButton(
                        onClick = { haptics.click(); vm.clearOwnCache() },
                        enabled = state.ownCacheBytes > 0,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text(text.clear) }
                }
            }
        }

        if (!state.filesAccess) {
            item {
                PermissionCard(
                    text = text.needFilesAccess,
                    buttonLabel = text.grant,
                    onGrant = { context.launchFix(CarePermissions.allFilesAccessFix(context)) }
                )
            }
        } else {
            item {
                ActionButton(
                    label = if (state.cleanScanning) text.scanning else text.scanFiles,
                    onClick = { haptics.click(); vm.scanStorage() },
                    loading = state.cleanScanning,
                    icon = Icons.Default.CleaningServices
                )
            }
        }

        if (result != null) {
            item {
                Text(text.scannedFiles(result.filesScanned), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (result.truncated) InfoNote(text.partialScan())
            }
            items(JunkCategory.values().toList(), key = { it.name }) { category ->
                val group = result.group(category)
                GlassCard(accent = if (category in state.selectedCategories && group.count > 0) MaterialTheme.colorScheme.primary else null) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Checkbox(
                            checked = category in state.selectedCategories,
                            onCheckedChange = { haptics.tick(); vm.toggleCategory(category) },
                            enabled = group.count > 0
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text.category(category), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(text.categoryHint(category), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(formatBytes(group.totalBytes), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(text.filesCount(group.count), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (group.count == 0) {
                        Text(text.nothingFound, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        group.items.take(3).forEach { item ->
                            val tag = if (item.note == com.example.care.StorageScanner.NOTE_INSTALLED) "  · ${text.installedTag}" else ""
                            Text(
                                text = "• " + File(item.path).name + tag,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            item {
                ActionButton(
                    label = text.deleteSelected(formatBytes(selectedBytes)),
                    onClick = { haptics.heavy(); confirming = true },
                    enabled = selectedCount > 0 && !state.deleting,
                    loading = state.deleting,
                    destructive = true
                )
            }
            if (result.largeFiles.isNotEmpty()) {
                item {
                    GlassCard {
                        SectionTitle(text.largeFilesTitle)
                        result.largeFiles.take(10).forEach {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(File(it.path).name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.width(8.dp))
                                Text(formatBytes(it.sizeBytes), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        item {
            GlassCard {
                SectionTitle(text.appCachesTitle)
                if (!state.usageAccess) {
                    Text(text.needUsageAccess, style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(
                        onClick = { context.launchFix(CarePermissions.usageAccessFix()) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text(text.grant) }
                } else {
                    InfoNote(text.appCachesNote)
                    state.appCaches.forEach { cache ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    context.launchFix(
                                        FixAction.OpenScreen(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, cache.packageName)
                                    )
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(cache.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(formatBytes(cache.cacheBytes), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(text.confirmDeleteTitle) },
            text = { Text(text.confirmDeleteBody(selectedCount, formatBytes(selectedBytes))) },
            confirmButton = {
                TextButton(
                    onClick = { confirming = false; vm.deleteSelected() },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(text.confirmDelete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text(text.keep) }
            }
        )
    }
}

// ============================================================================ memory

@Composable
private fun MemoryTab(state: CareUiState, text: CareText, vm: CareViewModel) {
    val context = LocalContext.current
    val haptics = rememberVpnHaptics()
    val memory = state.memory

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard {
                if (memory != null) {
                    Text(
                        text.memoryLine(formatBytes(memory.usedBytes), formatBytes(memory.totalBytes), memory.usedPercent),
                        style = MaterialTheme.typography.titleSmall
                    )
                    LinearProgressIndicator(
                        progress = { memory.usedPercent / 100f },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 8.dp),
                        color = if (memory.lowMemory) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
                InfoNote(text.memoryHonest, icon = Icons.Default.Speed)
                InfoNote(text.protectedNote, icon = Icons.Default.Shield)
            }
        }

        if (!state.usageAccess) {
            item {
                PermissionCard(
                    text = text.usageUnknown,
                    buttonLabel = text.grant,
                    onGrant = { context.launchFix(CarePermissions.usageAccessFix()) }
                )
            }
        }

        item {
            ActionButton(
                label = if (state.boosting) text.boosting else text.boostButton(state.selectedPackages.size),
                onClick = { haptics.click(); vm.boost() },
                loading = state.boosting,
                enabled = state.selectedPackages.isNotEmpty(),
                icon = Icons.Default.Memory
            )
        }

        state.boostResult?.let { result ->
            item {
                GlassCard(accent = MaterialTheme.colorScheme.primary) {
                    Text(
                        text.boostResult(
                            formatBytes(result.before.availableBytes),
                            formatBytes(result.after.availableBytes),
                            formatSignedBytes(result.freedBytes)
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                SectionTitle(text.candidatesTitle, modifier = Modifier.weight(1f))
                TextButton(
                    onClick = { vm.selectAllPackages(state.selectedPackages.size != state.candidates.size) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(text.selectAll) }
            }
        }
        if (state.candidates.isEmpty()) {
            item { Text(text.noCandidates, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(state.candidates, key = { it.packageName }) { candidate ->
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Checkbox(
                        checked = candidate.packageName in state.selectedPackages,
                        onCheckedChange = { haptics.tick(); vm.togglePackage(candidate.packageName) }
                    )
                    Text(candidate.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                    IconButton(
                        onClick = { haptics.click(); vm.setProtected(candidate.packageName, true) },
                        modifier = Modifier.size(48.dp)
                    ) { Icon(Icons.Default.Shield, contentDescription = text.protectApp + ": " + candidate.label) }
                }
            }
        }

        if (state.protectedByUser.isNotEmpty()) {
            item { SectionTitle(text.protectedApp) }
            items(state.protectedByUser.toList().sorted(), key = { "p_$it" }) { pkg ->
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(pkg, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = { vm.setProtected(pkg, false) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(text.remove) }
                }
            }
        }
    }
}

// ============================================================================ battery

@Composable
private fun BatteryTab(state: CareUiState, text: CareText, vm: CareViewModel, onOpenBatteryDoctor: () -> Unit) {
    val context = LocalContext.current
    val report = state.battery

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard {
                if (report != null) {
                    Text(
                        text.batteryLine(report.levelPercent, report.charging, String.format(java.util.Locale.US, "%.1f", report.temperatureC)),
                        style = MaterialTheme.typography.titleSmall
                    )
                    LinearProgressIndicator(
                        progress = { (report.levelPercent.coerceAtLeast(0)) / 100f },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 8.dp),
                        color = if (report.levelPercent in 0..20) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                InfoNote(text.batteryHonest, icon = Icons.Default.Speed)
                ActionButton(
                    label = text.refresh,
                    onClick = { vm.loadBattery() },
                    loading = state.batteryLoading,
                    icon = Icons.Default.Refresh
                )
            }
        }

        if (report != null) {
            items(report.tips, key = { it.id }) { tip ->
                val (title, advice) = text.tip(tip.id, tip.evidence)
                val severityLabel = when (tip.severity) {
                    Severity.CRITICAL -> text.severityCritical
                    Severity.HIGH -> text.severityHigh
                    Severity.MEDIUM -> text.severityMedium
                    Severity.LOW -> text.severityLow
                    Severity.INFO -> text.severityInfo
                }
                GlassCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        SeverityBadge(severityLabel, tip.severity)
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    }
                    if (advice.isNotBlank()) Text(advice, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (tip.fix != FixAction.None) {
                        OutlinedButton(onClick = { context.launchFix(tip.fix) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(text.openSettings)
                        }
                    }
                }
            }
            if (report.topApps.isNotEmpty()) {
                item {
                    GlassCard {
                        SectionTitle(text.topAppsTitle)
                        report.topApps.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                                    .clickable {
                                        context.launchFix(
                                            FixAction.OpenScreen(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, entry.packageName)
                                        )
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(entry.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(text.duration(entry.foregroundMs), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(onClick = onOpenBatteryDoctor, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(text.xiaomiDoctor)
            }
        }
    }
}
