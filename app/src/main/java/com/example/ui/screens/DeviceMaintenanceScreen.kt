package com.example.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.maintenance.AppReview
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.MaintenanceState

@Composable
fun DeviceMaintenanceScreen(
    state: MaintenanceState,
    onScan: () -> Unit,
    onClean: () -> Unit
) {
    val context = LocalContext.current
    val arabic = LocalAppStrings.current.isArabic
    var settingsUnavailable by rememberSaveable { mutableStateOf(false) }
    val completed = state.progress?.first ?: 0
    val total = state.progress?.second ?: 0
    val busy = state.progress != null || state.cleaning || (state.storage == null && !state.failed)
    val progress by animateFloatAsState(
        targetValue = if (total > 0) completed.toFloat() / total else 0f,
        label = "app_review_progress"
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item("scan") {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, contentDescription = null)
                            Text(if (arabic) "فحص التطبيقات" else "App security review", style = MaterialTheme.typography.titleLarge)
                        }
                        Text(
                            if (arabic) "يراجع أذونات التطبيقات المرئية، مصدر تثبيتها، وقفل الشاشة وتاريخ تصحيح الأمان."
                            else "Review visible apps' permissions and install sources, the screen lock, and the security patch date.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = onScan, enabled = !busy) {
                            Text(if (arabic) "ابدأ الفحص" else "Start scan")
                        }
                        AnimatedVisibility(visible = state.progress != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (total > 0) {
                                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                                    Text(if (arabic) "تمت قراءة $completed من $total" else "Read $completed of $total apps")
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Text(if (arabic) "جارٍ قراءة قائمة التطبيقات…" else "Reading app inventory…")
                                }
                            }
                        }
                    }
                }
            }
            item("clean") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CleaningServices, contentDescription = null)
                            Text(if (arabic) "الملفات المؤقتة" else "Temporary files", style = MaterialTheme.typography.titleLarge)
                        }
                        state.storage?.let { storage ->
                            val cache = Formatter.formatFileSize(context, storage.cacheBytes)
                            val free = Formatter.formatFileSize(context, storage.availableBytes)
                            Text(if (arabic) "مؤقتات مدار $cache · المساحة المتاحة $free" else "Madar cache $cache · Available $free")
                        }
                        FilledTonalButton(onClick = onClean, enabled = !busy && (state.storage?.cacheBytes ?: 0) > 0) {
                            Text(if (arabic) "تنظيف مؤقتات مدار" else "Clean Madar cache")
                        }
                        AnimatedVisibility(visible = state.cleaning) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        state.cleanup?.let { result ->
                            val freed = Formatter.formatFileSize(context, result.removedBytes)
                            Text(
                                if (arabic) "تم حذف ${result.removedFiles} ملف مؤقت ($freed)"
                                else "Removed ${result.removedFiles} temporary files ($freed)",
                                Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            )
                            if (result.failedFiles > 0) {
                                Text(if (arabic) "تعذّر حذف ${result.failedFiles} ملف." else "${result.failedFiles} files could not be removed.")
                            }
                        }
                    }
                }
            }
            if (state.failed || settingsUnavailable) {
                item("error") {
                    Text(
                        if (settingsUnavailable) {
                            if (arabic) "تعذّر فتح معلومات التطبيق." else "Android could not open app details."
                        } else {
                            if (arabic) "تعذّر إكمال العملية. حاول مرة ثانية." else "The operation could not finish. Try again."
                        },
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            state.review?.let { review ->
                item("summary") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (arabic) "نتائج الفحص" else "Scan results",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            if (arabic) "حزم مقروءة ${review.inspectedApps} · تطبيقات للمراجعة ${review.appsToReview.size}"
                            else "${review.inspectedApps} packages read · ${review.appsToReview.size} apps to review"
                        )
                        Text(when (review.hasScreenLock) {
                            true -> if (arabic) "قفل الشاشة مفعّل" else "Screen lock is enabled"
                            false -> if (arabic) "قفل الشاشة غير مفعّل" else "Screen lock is not enabled"
                            null -> if (arabic) "تعذّر قراءة حالة قفل الشاشة" else "Screen lock status is unavailable"
                        })
                        if (review.securityPatch.isNotBlank()) {
                            Text(if (arabic) "تصحيح أمان أندرويد ${review.securityPatch}" else "Android security patch ${review.securityPatch}")
                        }
                        Text(
                            if (arabic) "الإشارات للمراجعة فقط. ظهور إذن مثل الكاميرا قد يكون طبيعيًا حسب وظيفة التطبيق."
                            else "Review these indicators in context. A permission such as camera access may be expected.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(review.appsToReview, key = { it.packageName }) { app ->
                    AppReviewRow(app, arabic) {
                        settingsUnavailable = try {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null)))
                            false
                        } catch (_: ActivityNotFoundException) {
                            true
                        } catch (_: SecurityException) {
                            true
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppReviewRow(app: AppReview, arabic: Boolean, onOpen: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(app.label, style = MaterialTheme.typography.titleMedium)
            if (app.grantedSensitivePermissions.isNotEmpty()) {
                Text(
                    app.grantedSensitivePermissions.map { permissionLabel(it, arabic) }.distinct().joinToString(if (arabic) "، " else ", "),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (app.hasLegacyTarget) {
                Text(if (arabic) "يستهدف إصدارًا أقدم من Android 9." else "Targets an Android version older than 9.")
            }
            if (app.installerUnknown) {
                Text(if (arabic) "أندرويد لم يعرض مصدر التثبيت." else "Android did not report an installer.")
            }
            TextButton(onClick = onOpen) { Text(if (arabic) "معلومات التطبيق" else "App details") }
        }
    }
}

private fun permissionLabel(permission: String, arabic: Boolean) = when (permission) {
    Manifest.permission.CAMERA -> if (arabic) "الكاميرا" else "Camera"
    Manifest.permission.RECORD_AUDIO -> if (arabic) "الميكروفون" else "Microphone"
    Manifest.permission.ACCESS_BACKGROUND_LOCATION -> if (arabic) "الموقع في الخلفية" else "Background location"
    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION -> if (arabic) "الموقع" else "Location"
    Manifest.permission.READ_CONTACTS -> if (arabic) "جهات الاتصال" else "Contacts"
    Manifest.permission.READ_CALL_LOG -> if (arabic) "سجل المكالمات" else "Call log"
    else -> if (arabic) "الرسائل النصية" else "SMS"
}
