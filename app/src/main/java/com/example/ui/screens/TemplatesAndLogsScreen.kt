package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.ExecutionLogEntity
import com.example.data.local.ExecutionStatus
import com.example.data.local.FailedReasonCode
import com.example.data.local.NotificationRuleEntity
import com.example.data.share.WorkflowShareManager
import com.example.data.templates.StarterTemplateItem
import com.example.data.templates.StarterTemplatesProvider
import com.example.domain.usecase.LogFilterCategory
import com.example.domain.usecase.filterExecutionLogs
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.StatusConnected
import com.example.ui.util.rememberVpnHaptics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesAndLogsScreen(
    executionLogs: List<ExecutionLogEntity>,
    notificationRules: List<NotificationRuleEntity>,
    onUseTemplate: (StarterTemplateItem) -> Unit,
    onImportJson: (String, String?, (Boolean) -> Unit) -> Unit,
    onSaveNotificationRule: (NotificationRuleEntity) -> Unit,
    onToggleNotificationRule: (NotificationRuleEntity, Boolean) -> Unit,
    onDeleteNotificationRule: (NotificationRuleEntity) -> Unit,
    onClearLogs: () -> Unit,
    onFixPermission: (FailedReasonCode) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val haptics = rememberVpnHaptics()
    val fileScope = rememberCoroutineScope()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showPasteJsonDialog by remember { mutableStateOf(false) }
    var pendingEncryptedPayload by remember { mutableStateOf<String?>(null) }
    var showAddNotifRuleDialog by remember { mutableStateOf(false) }

    val openJsonFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) fileScope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                        val limit = WorkflowShareManager.MAX_IMPORT_CHARS
                        val content = StringBuilder()
                        val chunk = CharArray(4096)
                        while (content.length <= limit) {
                            val read = reader.read(chunk)
                            if (read < 0) break
                            content.append(chunk, 0, read)
                        }
                        content.takeIf { it.length <= limit }?.toString()
                    }
                }.getOrNull()
            }
            if (content != null) {
                if (WorkflowShareManager.isEncryptedPayload(content)) {
                    pendingEncryptedPayload = content
                } else {
                    onImportJson(content, null) { ok ->
                        Toast.makeText(
                            context,
                            if (ok) strings.importSuccessToast else strings.importErrorToast,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } else {
                Toast.makeText(context, strings.importErrorToast, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            modifier = Modifier.widthIn(max = 720.dp)
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(strings.hubTabTemplates, maxLines = 1) },
                modifier = Modifier.testTag("hub_tab_templates")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text(strings.hubTabLogs, maxLines = 1) },
                modifier = Modifier.testTag("hub_tab_logs")
            )
        }

        if (selectedTab == 0) {
            TemplatesAndImportTab(
                notificationRules = notificationRules,
                onUseTemplate = onUseTemplate,
                onOpenPasteDialog = { showPasteJsonDialog = true },
                onPickJsonFile = {
                    openJsonFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onOpenAddNotificationRule = { showAddNotifRuleDialog = true },
                onToggleNotificationRule = onToggleNotificationRule,
                onDeleteNotificationRule = onDeleteNotificationRule
            )
        } else {
            ExecutionLogsTab(
                logs = executionLogs,
                onClearLogs = onClearLogs,
                onFixPermission = onFixPermission
            )
        }
    }

    if (showPasteJsonDialog) {
        PasteJsonImportDialog(
            onDismiss = { showPasteJsonDialog = false },
            onImport = { raw ->
                if (WorkflowShareManager.isEncryptedPayload(raw)) {
                    showPasteJsonDialog = false
                    pendingEncryptedPayload = raw
                } else {
                    onImportJson(raw, null) { ok ->
                        Toast.makeText(
                            context,
                            if (ok) strings.importSuccessToast else strings.importErrorToast,
                            Toast.LENGTH_SHORT
                        ).show()
                        if (ok) showPasteJsonDialog = false
                    }
                }
            }
        )
    }

    pendingEncryptedPayload?.let { encryptedJson ->
        DecryptBackupDialog(
            onDismiss = { pendingEncryptedPayload = null },
            onDecrypt = { password ->
                onImportJson(encryptedJson, password) { ok ->
                    Toast.makeText(
                        context,
                        if (ok) strings.importSuccessToast else strings.importErrorToast,
                        Toast.LENGTH_SHORT
                    ).show()
                    if (ok) {
                        haptics.click()
                        pendingEncryptedPayload = null
                    }
                }
            }
        )
    }

    if (showAddNotifRuleDialog) {
        AddNotificationRuleDialog(
            onDismiss = { showAddNotifRuleDialog = false },
            onSave = { rule ->
                onSaveNotificationRule(rule)
                showAddNotifRuleDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplatesAndImportTab(
    notificationRules: List<NotificationRuleEntity>,
    onUseTemplate: (StarterTemplateItem) -> Unit,
    onOpenPasteDialog: () -> Unit,
    onPickJsonFile: () -> Unit,
    onOpenAddNotificationRule: () -> Unit,
    onToggleNotificationRule: (NotificationRuleEntity, Boolean) -> Unit,
    onDeleteNotificationRule: (NotificationRuleEntity) -> Unit
) {
    val strings = LocalAppStrings.current
    val templates = remember { StarterTemplatesProvider.getTemplates() }

    val categories = remember(templates) { templates.distinctBy { it.categoryEn } }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    val visibleTemplates = templates.filter { selectedCategory == null || it.categoryEn == selectedCategory }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "templates_header", contentType = "section_header") {
            Text(
                text = if (strings.isArabic) "ابدأ من قالب" else "Start with a template",
                style = MaterialTheme.typography.headlineMedium
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text(if (strings.isArabic) "الكل" else "All") }
                    )
                }
                items(categories, key = { it.categoryEn }) { category ->
                    FilterChip(
                        selected = selectedCategory == category.categoryEn,
                        onClick = { selectedCategory = category.categoryEn },
                        label = { Text(if (strings.isArabic) category.categoryAr else category.categoryEn) }
                    )
                }
            }
        }

        items(visibleTemplates, key = { it.id }, contentType = { "starter_template" }) { tpl ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("template_card_${tpl.id}")
            ) {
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
                            text = if (strings.isArabic) tpl.titleAr else tpl.titleEn,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                text = if (strings.isArabic) tpl.categoryAr else tpl.categoryEn,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                    Text(
                        text = if (strings.isArabic) tpl.descriptionAr else tpl.descriptionEn,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { onUseTemplate(tpl) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("install_${tpl.id}")
                    ) {
                        Icon(Icons.Default.DownloadDone, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (tpl.isNotificationTemplate) {
                            if (strings.isArabic) "إضافة مسودة" else "Add draft"
                        } else {
                            if (strings.isArabic) "تخصيص القالب" else "Customize template"
                        })
                    }
                }
            }
        }

        // Import Row
        item(key = "import_actions", contentType = "import_actions") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenPasteDialog,
                        modifier = Modifier.testTag("import_json_text_button")
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.importJsonButton)
                    }
                    FilledTonalButton(
                        onClick = onPickJsonFile,
                        modifier = Modifier.testTag("import_json_file_button")
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.importFromFileButton)
                    }
                }
            }
        }

        // Notification Rules Header + Add
        item(key = "notif_rules_header", contentType = "section_header") {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.notificationRulesTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onOpenAddNotificationRule,
                    modifier = Modifier.testTag("add_notif_rule_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (strings.isArabic) "إضافة" else "Add")
                }
            }
        }

        items(notificationRules, key = { "notif_${it.id}" }, contentType = { "notification_rule" }) { nr ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MarkEmailRead,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(nr.ruleName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        val modeLabel = buildString {
                            if (nr.extractOtpToClipboard) append("OTP ")
                            if (nr.autoReplyEnabled) {
                                append(if (nr.useGeminiSmartReply) "• Gemini Smart Reply" else "• Auto-Reply")
                            }
                        }
                        Text(
                            text = modeLabel.ifBlank { nr.sourceAppPackage },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = nr.isEnabled,
                        onCheckedChange = { onToggleNotificationRule(nr, it) }
                    )
                    IconButton(onClick = { onDeleteNotificationRule(nr) }) {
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

@Composable
private fun ExecutionLogsTab(
    logs: List<ExecutionLogEntity>,
    onClearLogs: () -> Unit,
    onFixPermission: (FailedReasonCode) -> Unit
) {
    val strings = LocalAppStrings.current
    val haptics = rememberVpnHaptics()
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    var selectedFilter by remember { mutableStateOf(LogFilterCategory.ALL) }
    val filteredLogs by remember(logs, selectedFilter) {
        derivedStateOf { filterExecutionLogs(logs, selectedFilter) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "logs_header", contentType = "logs_header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.executionLogsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (logs.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                haptics.heavy()
                                onClearLogs()
                            },
                            modifier = Modifier.testTag("clear_logs_button")
                        ) {
                            Text(strings.clearLogsButton)
                        }
                    }
                }
                if (logs.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            items = LogFilterCategory.entries,
                            key = { "log_filter_${it.name}" },
                            contentType = { "filter_chip" }
                        ) { category ->
                            val label = when (category) {
                                LogFilterCategory.ALL -> strings.logFilterAll
                                LogFilterCategory.SUCCESS -> strings.logFilterSuccess
                                LogFilterCategory.RESTORED -> strings.logFilterRestored
                                LogFilterCategory.FAILED -> strings.logFilterFailed
                            }
                            FilterChip(
                                selected = selectedFilter == category,
                                onClick = {
                                    haptics.tick()
                                    selectedFilter = category
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("log_filter_${category.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        if (filteredLogs.isEmpty()) {
            item(key = "empty_logs", contentType = "empty_logs") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = strings.noLogsYet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredLogs, key = { it.id }, contentType = { "execution_log" }) { log ->
                val statusEnum = runCatching { ExecutionStatus.valueOf(log.status) }
                    .getOrDefault(ExecutionStatus.SUCCESS)
                val reasonCode = runCatching { FailedReasonCode.valueOf(log.failedReasonCode) }
                    .getOrDefault(FailedReasonCode.NONE)

                val (statusIcon, statusTint) = when (statusEnum) {
                    ExecutionStatus.SUCCESS -> Icons.Default.CheckCircle to StatusConnected
                    ExecutionStatus.RESTORED -> Icons.Default.Restore to MaterialTheme.colorScheme.primary
                    ExecutionStatus.FAILED -> Icons.Default.ErrorOutline to MaterialTheme.colorScheme.error
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(statusTint.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(statusIcon, contentDescription = null, tint = statusTint, modifier = Modifier.size(20.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = log.workflowName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${log.actionType} • ${timeFormatter.format(Date(log.timestamp))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = log.detailMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (reasonCode != FailedReasonCode.NONE) {
                            FilledTonalButton(
                                onClick = { onFixPermission(reasonCode) },
                                modifier = Modifier.testTag("quick_fix_${log.id}")
                            ) {
                                Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.quickFixButton)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasteJsonImportDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var rawJson by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.importJsonButton) },
        text = {
            OutlinedTextField(
                value = rawJson,
                onValueChange = { rawJson = it },
                placeholder = { Text(strings.pasteJsonHint) },
                minLines = 5,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onImport(rawJson) },
                enabled = rawJson.isNotBlank()
            ) {
                Text(strings.importJsonButton)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.back)
            }
        }
    )
}

@Composable
private fun DecryptBackupDialog(
    onDismiss: () -> Unit,
    onDecrypt: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(strings.decryptPromptTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.decryptPromptSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(strings.backupPasswordLabel) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("decrypt_backup_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onDecrypt(password) },
                enabled = password.isNotEmpty(),
                modifier = Modifier.testTag("decrypt_backup_confirm_button")
            ) {
                Text(strings.decryptButton)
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
private fun AddNotificationRuleDialog(
    onDismiss: () -> Unit,
    onSave: (NotificationRuleEntity) -> Unit
) {
    val strings = LocalAppStrings.current
    var ruleName by remember { mutableStateOf("") }
    var keywordOrRegex by remember { mutableStateOf("") }
    var extractOtp by remember { mutableStateOf(false) }
    var autoReply by remember { mutableStateOf(false) }
    var useGeminiReply by remember { mutableStateOf(false) }
    var sourcePackage by remember { mutableStateOf("") }
    var staticReply by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.notificationRulesTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ruleName,
                    onValueChange = { ruleName = it },
                    label = { Text(strings.ruleNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = keywordOrRegex,
                    onValueChange = { keywordOrRegex = it },
                    label = { Text(if (strings.isArabic) "كلمة مفتاحية أو Regex (اختياري)" else "Keyword / Regex (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ToggleRow(
                    label = if (strings.isArabic) "استخراج أكواد OTP للحافظة" else "Extract OTP codes to clipboard",
                    checked = extractOtp,
                    onCheckedChange = { extractOtp = it }
                )
                ToggleRow(
                    label = if (strings.isArabic) "تفعيل الرد التلقائي" else "Enable Auto-Reply",
                    checked = autoReply,
                    onCheckedChange = { autoReply = it }
                )
                if (autoReply) {
                    ToggleRow(
                        label = if (strings.isArabic) "توليد الرد بذكاء Gemini" else "Generate reply with Gemini AI",
                        checked = useGeminiReply,
                        onCheckedChange = { useGeminiReply = it }
                    )
                    if (useGeminiReply) {
                        Text(if (strings.isArabic) "يُرسل نص الإشعار واسم المرسل إلى Gemini لتوليد الرد." else "Notification text and sender are sent to Gemini to generate the reply.")
                        OutlinedTextField(
                            value = sourcePackage,
                            onValueChange = { sourcePackage = it },
                            label = { Text(if (strings.isArabic) "معرّف حزمة التطبيق المصدر" else "Source app package ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        OutlinedTextField(
                            value = staticReply,
                            onValueChange = { staticReply = it },
                            label = { Text(strings.quickReplyLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = (extractOtp || autoReply) &&
                    (!autoReply || !useGeminiReply || sourcePackage.trim().matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))),
                onClick = {
                    val name = ruleName.trim().ifBlank {
                        if (strings.isArabic) "قاعدة إشعارات" else "Notification Rule"
                    }
                    onSave(
                        NotificationRuleEntity(
                            ruleName = name,
                            sourceAppPackage = sourcePackage.trim().ifEmpty { "*" },
                            keywordOrRegex = keywordOrRegex.trim(),
                            extractOtpToClipboard = extractOtp,
                            autoReplyEnabled = autoReply,
                            useGeminiSmartReply = useGeminiReply,
                            staticReplyTemplate = staticReply.trim(),
                            isEnabled = false
                        )
                    )
                }
            ) {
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
