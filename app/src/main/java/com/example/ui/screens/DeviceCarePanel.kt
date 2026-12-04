package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.automation.DeviceCare
import com.example.automation.DeviceCareSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DeviceCarePanel(arabic: Boolean, refreshCount: Int) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<DeviceCareSnapshot?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    fun size(bytes: Long?) = bytes?.let { Formatter.formatShortFileSize(context, it) }
        ?: if (arabic) "غير متاح" else "Unavailable"
    fun openSettings(action: String) {
        result = if (runCatching { context.startActivity(Intent(action)) }.isSuccess) null
        else if (arabic) "هذا الخيار غير متاح على الجهاز." else "This setting is unavailable on the device."
    }

    LaunchedEffect(lifecycle, refreshCount) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            snapshot = withContext(Dispatchers.IO) { DeviceCare.inspect(context) }
            awaitCancellation()
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (arabic) "الذاكرة والتخزين" else "Memory and storage", style = MaterialTheme.typography.titleLarge)
            snapshot?.let { data ->
                val ram = "${size(data.availableRam)} / ${size(data.totalRam)}"
                Text(if (arabic) "الرام المتاحة · $ram" else "Available RAM · $ram")
                if (data.lowMemory) {
                    Text(if (arabic) "النظام يشير إلى ضغط على الذاكرة." else "Android reports memory pressure.")
                }
                Text(if (arabic) "التخزين المتاح · ${size(data.freeStorage)}" else "Free storage · ${size(data.freeStorage)}")
                Text(if (arabic) "الملفات المؤقتة للتطبيق · ${size(data.cacheBytes)}" else "App temporary files · ${size(data.cacheBytes)}")
            }
            FilledTonalButton(
                enabled = !busy && (snapshot?.cacheBytes ?: 0) > 0,
                onClick = { confirm = true }
            ) { Text(if (arabic) "مسح الملفات المؤقتة" else "Clear temporary files") }
            OutlinedButton(onClick = { openSettings(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) }) {
                Text(if (arabic) "إدارة تخزين الهاتف" else "Manage device storage")
            }
            Text(if (arabic) "فحص إعدادات الحماية" else "Protection check", style = MaterialTheme.typography.titleLarge)
            snapshot?.let { data ->
                val patch = data.securityPatch ?: if (arabic) "غير متاح" else "Unavailable"
                Text(if (arabic) "تصحيح أندرويد الأمني · $patch" else "Android security patch · $patch")
                if (data.outdatedPatch) {
                    Text(
                        if (arabic) "مرّ أكثر من ثلاثة أشهر على تاريخ التصحيح." else "The patch date is more than three months old.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    if (data.secureLock) {
                        if (arabic) "قفل الشاشة مؤمّن برمز أو نمط أو كلمة مرور." else "A secure screen lock is configured."
                    } else {
                        if (arabic) "قفل الشاشة بحاجة إلى إعداد." else "Set up a secure screen lock."
                    }
                )
            }
            OutlinedButton(onClick = { openSettings(Settings.ACTION_SECURITY_SETTINGS) }) {
                Text(if (arabic) "إعدادات الحماية" else "Security settings")
            }
            result?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(if (arabic) "مسح الملفات المؤقتة؟" else "Clear temporary files?") },
            text = { Text(if (arabic) "سيُمسح مجلد الملفات المؤقتة الخاص بالتطبيق." else "This clears the app's temporary cache folder.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    busy = true
                    scope.launch {
                        try {
                            val cleaned = withContext(Dispatchers.IO) { DeviceCare.clearAppCache(context) }
                            snapshot = withContext(Dispatchers.IO) { DeviceCare.inspect(context) }
                            val freed = size(cleaned.freedBytes)
                            result = if (arabic) {
                                "تم تحرير $freed. تعذّر مسح ${cleaned.failedEntries}."
                            } else {
                                "$freed freed. ${cleaned.failedEntries} entries could not be cleared."
                            }
                        } finally {
                            busy = false
                        }
                    }
                }) { Text(if (arabic) "مسح" else "Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text(if (arabic) "إلغاء" else "Cancel") }
            }
        )
    }
}
