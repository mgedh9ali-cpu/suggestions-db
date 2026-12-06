package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.automation.SystemBatteryTelemetry
import com.example.domain.usecase.VpnFlowAnalyticsSummary
import com.example.domain.usecase.ExecutionDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusInactive
import com.example.ui.theme.StatusWarning
import com.example.ui.util.rememberVpnHaptics

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsDashboardScreen(
    summary: VpnFlowAnalyticsSummary,
    batteryTelemetry: SystemBatteryTelemetry,
    onTriggerPanicMode: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val haptics = rememberVpnHaptics()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            val saved = try {
                withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openOutputStream(uri, "wt")
                    checkNotNull(stream).bufferedWriter(Charsets.UTF_8).use { writer ->
                        writer.appendLine("days_ago,period_start_epoch_ms,period_end_epoch_ms,success,restored,failed,total")
                        summary.days.forEach { day ->
                            writer.appendLine(listOf(day.daysAgo, day.startMs, day.endMs, day.successes, day.restorations, day.failures, day.total).joinToString(","))
                        }
                    }
                }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            Toast.makeText(context, when {
                saved -> if (strings.isArabic) "حُفظ التقرير" else "Report saved"
                else -> if (strings.isArabic) "تعذّر حفظ التقرير" else "Could not save report"
            }, Toast.LENGTH_SHORT).show()
        }
    }
    BackHandler(onBack = onBack)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = strings.analyticsTitle,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onBack()
                        },
                        modifier = Modifier.testTag("analytics_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back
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
                item(key = "analytics_hero", contentType = "analytics_hero") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analytics_hero_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Analytics,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = strings.analyticsSuccessRateLabel,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${summary.totalRuns7d} • ${strings.analyticsRuns7dLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = if (summary.totalRuns7d > 0) "${summary.successRatePercent}%" else "—",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (summary.successRatePercent >= 80) StatusConnected else StatusWarning
                                )
                            }

                            ExecutionBreakdownBar(
                                successCount = summary.successCount7d,
                                restoredCount = summary.restoredCount7d,
                                failedCount = summary.failedCount7d,
                                successColor = StatusConnected,
                                restoredColor = MaterialTheme.colorScheme.primary,
                                failedColor = MaterialTheme.colorScheme.error,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BreakdownLegendChip(
                                    icon = Icons.Default.CheckCircle,
                                    label = "${strings.logFilterSuccess}: ${summary.successCount7d}",
                                    tint = StatusConnected,
                                    modifier = Modifier.weight(1f)
                                )
                                BreakdownLegendChip(
                                    icon = Icons.Default.Restore,
                                    label = "${strings.logFilterRestored}: ${summary.restoredCount7d}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                BreakdownLegendChip(
                                    icon = Icons.Default.ErrorOutline,
                                    label = "${strings.logFilterFailed}: ${summary.failedCount7d}",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                item(key = "daily_activity") {
                    DailyActivityChart(
                        days = summary.days,
                        onExport = { export.launch("Madar-7-day-report.csv") }
                    )
                }

                item(key = "analytics_metrics_grid", contentType = "analytics_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AnalyticsStatTile(
                                icon = Icons.Default.Bolt,
                                label = strings.analyticsActiveRulesLabel,
                                value = "${summary.activeRules}",
                                accent = StatusConnected,
                                modifier = Modifier.weight(1f)
                            )
                            AnalyticsStatTile(
                                icon = Icons.Default.PauseCircle,
                                label = strings.analyticsPausedRulesLabel,
                                value = "${summary.pausedRules}",
                                accent = StatusInactive,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AnalyticsStatTile(
                                icon = Icons.Default.AutoMode,
                                label = strings.analyticsAutoRestoreLabel,
                                value = "${summary.autoRestoreRules}",
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            AnalyticsStatTile(
                                icon = Icons.Default.BatterySaver,
                                label = strings.batteryReliabilityScoreTitle,
                                value = "${batteryTelemetry.reliabilityScore}%",
                                accent = if (batteryTelemetry.reliabilityScore >= 75) StatusConnected else StatusWarning,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item(key = "top_workflows_header", contentType = "section_header") {
                    Text(
                        text = strings.analyticsTopWorkflowsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (summary.topWorkflows.isEmpty()) {
                    item(key = "top_workflows_empty", contentType = "empty_card") {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.analyticsNoRunsYet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                } else {
                    items(
                        items = summary.topWorkflows,
                        key = { "top_${it.workflowName}" },
                        contentType = { "top_workflow_row" }
                    ) { item ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = item.workflowName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "${item.runCount}x",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "panic_mode_card", contentType = "panic_card") {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = strings.panicModeButton,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            Text(
                                text = strings.panicModeDialogMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Button(
                                onClick = {
                                    haptics.heavy()
                                    onTriggerPanicMode()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("analytics_panic_mode_button")
                            ) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.panicModeConfirmButton)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExecutionBreakdownBar(
    successCount: Int,
    restoredCount: Int,
    failedCount: Int,
    successColor: Color,
    restoredColor: Color,
    failedColor: Color,
    trackColor: Color
) {
    val total = (successCount + restoredCount + failedCount).coerceAtLeast(0)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
    ) {
        drawRoundRect(
            color = trackColor,
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
        )
        if (total > 0) {
            val wSuccess = size.width * (successCount.toFloat() / total.toFloat())
            val wRestored = size.width * (restoredCount.toFloat() / total.toFloat())
            val wFailed = (size.width - wSuccess - wRestored).coerceAtLeast(0f)

            var cursor = 0f
            if (wSuccess > 0f) {
                drawRect(color = successColor, topLeft = Offset(cursor, 0f), size = Size(wSuccess, size.height))
                cursor += wSuccess
            }
            if (wRestored > 0f) {
                drawRect(color = restoredColor, topLeft = Offset(cursor, 0f), size = Size(wRestored, size.height))
                cursor += wRestored
            }
            if (wFailed > 0f) {
                drawRect(color = failedColor, topLeft = Offset(cursor, 0f), size = Size(wFailed, size.height))
            }
        }
    }
}

@Composable
private fun BreakdownLegendChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AnalyticsStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}


@Composable
private fun DailyActivityChart(days: List<ExecutionDay>, onExport: () -> Unit) {
    val strings = LocalAppStrings.current
    val arabic = strings.isArabic
    var selected by remember { mutableIntStateOf(0) }
    val max = (days.maxOfOrNull { it.total } ?: 0).coerceAtLeast(1)
    val color = MaterialTheme.colorScheme.primary
    val error = MaterialTheme.colorScheme.error
    val restored = MaterialTheme.colorScheme.tertiary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val detail = days.firstOrNull { it.daysAgo == selected }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (arabic) "نشاط آخر 7 أيام" else "Last 7 days", style = MaterialTheme.typography.titleLarge)
            if (days.any { it.total > 0 }) {
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    days.forEach { day ->
                        val fraction by animateFloatAsState(
                            targetValue = day.total.toFloat() / max,
                            label = "daily_volume"
                        )
                        val dayLabel = if (day.daysAgo == 0) {
                            if (arabic) "الآن" else "Now"
                        } else "−${day.daysAgo}"
                        Column(
                            modifier = Modifier.weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .selectable(selected = selected == day.daysAgo, onClick = { selected = day.daysAgo })
                                .semantics { contentDescription = "$dayLabel, ${day.total}" },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Canvas(Modifier.height(88.dp).fillMaxWidth().padding(horizontal = 4.dp)) {
                                val radius = CornerRadius(4.dp.toPx())
                                drawRoundRect(track, cornerRadius = radius)
                                if (day.total > 0) {
                                    val chartHeight = size.height * fraction
                                    var bottom = size.height
                                    listOf(day.successes to color, day.restorations to restored, day.failures to error).forEach { (count, tint) ->
                                        val segment = chartHeight * count / day.total
                                        if (segment > 0) {
                                            drawRoundRect(tint, Offset(0f, bottom - segment), Size(size.width, segment), radius)
                                            bottom -= segment
                                        }
                                    }
                                }
                            }
                            Text(dayLabel, style = MaterialTheme.typography.labelSmall,
                                color = if (selected == day.daysAgo) color else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (detail != null) {
                    Text(
                        "${strings.logFilterSuccess} ${detail.successes} · ${strings.logFilterRestored} ${detail.restorations} · ${strings.logFilterFailed} ${detail.failures}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                Text(strings.analyticsNoRunsYet, style = MaterialTheme.typography.bodyMedium)
            }
            FilledTonalButton(onClick = onExport, enabled = days.any { it.total > 0 }) {
                Text(if (arabic) "حفظ التقرير CSV" else "Save CSV report")
            }
        }
    }
}
