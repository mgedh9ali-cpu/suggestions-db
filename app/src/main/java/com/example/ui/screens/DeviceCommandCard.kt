package com.example.ui.screens

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

internal enum class DeviceCommand { PASSWORD, WIFI, BLUETOOTH, BATTERY, APPS, NOTIFICATIONS, ACCESSIBILITY, SECURITY, STORAGE }

internal fun parseDeviceCommand(input: String): DeviceCommand? {
    val text = input.lowercase().replace(Regex("[\\u064B-\\u065F\\u0640]"), "")
        .replace(Regex("[أإآ]"), "ا").replace('ى', 'ي').replace('ة', 'ه')
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    if (Regex("(^| )(لا|مو|مش|ما|not|don t|never)( |$)").containsMatchIn(text)) return null
    fun has(vararg words: String) = words.any { text.contains(it) }
    return when {
        has("كلمه المرور", "كلمه السر", "رمز القفل", "password", "screen lock") -> DeviceCommand.PASSWORD
        has("واي فاي", "وايفاي", "wifi", "wi fi") -> DeviceCommand.WIFI
        has("بلوتوث", "bluetooth") -> DeviceCommand.BLUETOOTH
        has("بطاري", "battery") -> DeviceCommand.BATTERY
        has("اشعار", "notification") -> DeviceCommand.NOTIFICATIONS
        has("صلاحيات", "امكانيه الوصول", "accessibility", "permissions") -> DeviceCommand.ACCESSIBILITY
        has("تخزين", "مساحه", "storage") -> DeviceCommand.STORAGE
        has("امان", "حمايه", "security") -> DeviceCommand.SECURITY
        has("تطبيقات", "apps", "applications") -> DeviceCommand.APPS
        else -> null
    }
}

@Composable
fun DeviceCommandCard(onBattery: () -> Unit, onPermissions: () -> Unit) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    fun execute(raw: String) {
        input = raw
        val command = parseDeviceCommand(raw)
        if (command == null) {
            status = "لم أفهم الأمر. جرّب: افتح الواي فاي أو غيّر كلمة المرور."
            return
        }
        if (command == DeviceCommand.BATTERY) { onBattery(); return }
        if (command == DeviceCommand.ACCESSIBILITY) { onPermissions(); return }
        val action = when (command) {
            DeviceCommand.PASSWORD -> DevicePolicyManager.ACTION_SET_NEW_PASSWORD
            DeviceCommand.WIFI -> Settings.ACTION_WIFI_SETTINGS
            DeviceCommand.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            DeviceCommand.APPS -> Settings.ACTION_APPLICATION_SETTINGS
            DeviceCommand.NOTIFICATIONS -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
            DeviceCommand.SECURITY -> Settings.ACTION_SECURITY_SETTINGS
            DeviceCommand.STORAGE -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            DeviceCommand.BATTERY, DeviceCommand.ACCESSIBILITY -> return
        }
        try {
            context.startActivity(Intent(action).apply {
                if (command == DeviceCommand.NOTIFICATIONS) putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            })
            status = "تم فتح إعدادات الهاتف."
        } catch (_: ActivityNotFoundException) {
            try {
                context.startActivity(Intent(if (command == DeviceCommand.PASSWORD) Settings.ACTION_SECURITY_SETTINGS else Settings.ACTION_SETTINGS))
                status = "تم فتح الإعدادات البديلة."
            } catch (_: Exception) { status = "هذه الإعدادات غير متاحة على جهازك." }
        } catch (_: SecurityException) { status = "لا يسمح النظام بفتح هذه الإعدادات." }
    }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !spoken.isNullOrBlank()) execute(spoken)
        else status = "لم يتم التقاط أمر. يمكنك كتابته."
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("مساعد مدار", style = MaterialTheme.typography.headlineSmall)
            Text("احكِ أو اكتب ما تريد فتحه على هاتفك. لا نغيّر رمز القفل تلقائياً.", style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text("مثلاً: بدي غير كلمة المرور") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    try {
                        speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
                            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                        })
                    } catch (_: Exception) { status = "التعرف الصوتي غير متاح. استخدم الكتابة." }
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Mic, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("تحدث")
                }
                FilledTonalButton(onClick = { execute(input) }, enabled = input.isNotBlank(), modifier = Modifier.weight(1f)) { Text("تنفيذ") }
            }
            androidx.compose.animation.AnimatedVisibility(visible = status.isNotBlank()) {
                Text(status, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
