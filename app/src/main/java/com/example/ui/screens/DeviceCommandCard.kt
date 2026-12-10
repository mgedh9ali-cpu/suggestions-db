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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
    if (Regex("(^| )(لا|مو|مش|ما|not|don t|never|كيف|ليش|لماذا|هل|how|why|what)( |$)").containsMatchIn(text)) return null
    fun has(vararg words: String) = words.any { text.contains(it) }
    val matches = buildList {
        if (has("كلمه المرور", "كلمه السر", "رمز القفل", "باسورد", "قفل الشاشه", "password", "screen lock")) add(DeviceCommand.PASSWORD)
        if (has("واي فاي", "وايفاي", "wifi", "wi fi", "شبكه لاسلكيه", "الشبكه اللاسلكيه")) add(DeviceCommand.WIFI)
        if (has("بلوتوث", "bluetooth")) add(DeviceCommand.BLUETOOTH)
        if (has("بطاري", "battery")) add(DeviceCommand.BATTERY)
        if (has("اشعار", "notification")) add(DeviceCommand.NOTIFICATIONS)
        if (has("صلاحيات", "امكانيه الوصول", "accessibility", "permissions")) add(DeviceCommand.ACCESSIBILITY)
        if (has("تخزين", "مساحه", "storage")) add(DeviceCommand.STORAGE)
        if (has("امان", "حمايه", "security")) add(DeviceCommand.SECURITY)
        if (has("تطبيقات", "apps", "applications")) add(DeviceCommand.APPS)
    }
    return matches.singleOrNull()
}

@Composable
fun DeviceCommandCard(onBattery: () -> Unit, onPermissions: () -> Unit) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(), label = "voicePress")
    fun execute(raw: String) {
        input = raw
        status = ""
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
        listening = false
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !spoken.isNullOrBlank()) { input = spoken; status = "راجع النص ثم اضغط تنفيذ." }
        else status = "لم يتم التقاط أمر. يمكنك كتابته."
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                CommandOrbit(listening || pressed)
                Column(Modifier.weight(1f)) {
                    Text("مساعد مدار", style = MaterialTheme.typography.headlineSmall)
                    Text(if (listening) "بانتظار صوتك" else "جاهز للأوامر", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                }
            }
            Text("احكِ أو اكتب ما تريد فتحه على هاتفك. لا نغيّر رمز القفل تلقائياً.", style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(value = input, onValueChange = { input = it; status = "" }, label = { Text("مثلاً: بدي غير كلمة المرور") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    try {
                        listening = true
                        speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SY")
                            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                        })
                    } catch (_: Exception) { listening = false; status = "التعرف الصوتي غير متاح. استخدم الكتابة." }
                }, enabled = !listening, interactionSource = interaction, modifier = Modifier.weight(1f).scale(pressScale)) {
                    Icon(Icons.Default.Mic, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("تحدث")
                }
                FilledTonalButton(onClick = { execute(input) }, enabled = input.isNotBlank(), modifier = Modifier.weight(1f)) { Text("تنفيذ") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { execute("كلمة المرور") }, modifier = Modifier.weight(1f)) { Text("رمز القفل") }
                FilledTonalButton(onClick = { execute("واي فاي") }, modifier = Modifier.weight(1f)) { Text("Wi-Fi") }
            }
            androidx.compose.animation.AnimatedVisibility(visible = status.isNotBlank()) {
                Text(status, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun CommandOrbit(active: Boolean) {
    val progress by animateFloatAsState(if (active) 1f else 0f, spring(), label = "orbit")
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary
    Canvas(Modifier.size(64.dp)) {
        val radius = size.minDimension * 0.48f
        drawCircle(Brush.radialGradient(listOf(primary.copy(alpha = 0.26f), primary.copy(alpha = 0.04f))), radius)
        drawCircle(primary.copy(alpha = 0.45f), radius * (0.72f + progress * 0.15f), style = Stroke(1.5.dp.toPx()))
        drawCircle(secondary.copy(alpha = 0.65f), radius * 0.52f, style = Stroke(1.dp.toPx()))
        drawCircle(primary, radius * (0.19f + progress * 0.09f))
        drawCircle(secondary, 3.dp.toPx(), Offset(center.x + radius * 0.65f, center.y - radius * 0.31f))
    }
}
