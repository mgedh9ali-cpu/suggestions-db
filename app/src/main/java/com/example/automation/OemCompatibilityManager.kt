package com.example.automation

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.data.local.FailedReasonCode

data class DeviceHealthStatus(
    val manufacturer: String,
    val model: String,
    val androidVersion: Int,
    val isAccessibilityEnabled: Boolean,
    val isIgnoringBatteryOptimization: Boolean,
    val isNotificationsGranted: Boolean,
    val isOverlayGranted: Boolean,
    val isNotificationListenerEnabled: Boolean,
    val isWriteSettingsGranted: Boolean,
    val isDndPolicyGranted: Boolean,
    val oemFamily: OemFamily,
    val hasDirectOemSettingsIntent: Boolean
)

enum class OemFamily {
    XIAOMI,
    SAMSUNG,
    OPPO_REALME,
    VIVO,
    HUAWEI,
    STOCK_OTHER
}

class OemCompatibilityManager(private val context: Context) {

    fun inspectDeviceHealth(): DeviceHealthStatus {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val oem = detectOemFamily(manufacturer)
        return DeviceHealthStatus(
            manufacturer = manufacturer.ifEmpty { "Android" },
            model = model,
            androidVersion = Build.VERSION.SDK_INT,
            isAccessibilityEnabled = isAccessibilityServiceEnabled(),
            isIgnoringBatteryOptimization = isIgnoringBatteryOptimizations(),
            isNotificationsGranted = isNotificationsPermissionGranted(),
            isOverlayGranted = isOverlayPermissionGranted(),
            isNotificationListenerEnabled = isNotificationListenerEnabled(),
            isWriteSettingsGranted = isWriteSettingsGranted(),
            isDndPolicyGranted = isDndPolicyGranted(),
            oemFamily = oem,
            hasDirectOemSettingsIntent = resolveOemAutostartIntent(oem) != null
        )
    }

    fun detectOemFamily(manufacturer: String = Build.MANUFACTURER.orEmpty()): OemFamily {
        val m = manufacturer.lowercase()
        return when {
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> OemFamily.XIAOMI
            m.contains("samsung") -> OemFamily.SAMSUNG
            m.contains("oppo") || m.contains("realme") || m.contains("oneplus") -> OemFamily.OPPO_REALME
            m.contains("vivo") || m.contains("iqoo") -> OemFamily.VIVO
            m.contains("huawei") || m.contains("honor") -> OemFamily.HUAWEI
            else -> OemFamily.STOCK_OTHER
        }
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        )
        val targetComponent = ComponentName(context, AppMonitorAccessibilityService::class.java)
        return enabledServices.any { info ->
            val id = info.resolveInfo?.serviceInfo
            id != null && id.packageName == targetComponent.packageName &&
                id.name == targetComponent.className
        } || AutomationRuntimeState.status.value.isAccessibilityConnected
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isNotificationsPermissionGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isOverlayPermissionGranted(): Boolean = Settings.canDrawOverlays(context)

    fun isNotificationListenerEnabled(): Boolean {
        return NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)
    }

    fun isWriteSettingsGranted(): Boolean = Settings.System.canWrite(context)

    fun isDndPolicyGranted(): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        return nm.isNotificationPolicyAccessGranted
    }

    fun openAccessibilitySettings(): Boolean {
        return launchIntentSafe(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimization(): Boolean {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        return launchIntentSafe(direct) ||
            launchIntentSafe(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    fun openOverlaySettings(): Boolean {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        return launchIntentSafe(intent)
    }

    fun openAppNotificationSettings(): Boolean {
        if (Build.VERSION.SDK_INT >= 26 && launchIntentSafe(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            )) return true
        return launchIntentSafe(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    }

    fun openNotificationListenerSettings(): Boolean {
        return launchIntentSafe(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    fun openWriteSettings(): Boolean {
        val intent = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
        return launchIntentSafe(intent)
    }

    fun openDndPolicySettings(): Boolean {
        return launchIntentSafe(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    }

    fun fixPermissionByReasonCode(code: FailedReasonCode): Boolean {
        return when (code) {
            FailedReasonCode.ACCESSIBILITY_OFF -> openAccessibilitySettings()
            FailedReasonCode.BATTERY_RESTRICTED -> requestIgnoreBatteryOptimization()
            FailedReasonCode.OVERLAY_OFF -> openOverlaySettings()
            FailedReasonCode.NOTIFICATION_ACCESS_OFF -> openNotificationListenerSettings()
            FailedReasonCode.WRITE_SETTINGS_OFF -> openWriteSettings()
            FailedReasonCode.DND_POLICY_OFF -> openDndPolicySettings()
            FailedReasonCode.VPN_BUTTON_NOT_FOUND -> openAccessibilitySettings()
            FailedReasonCode.NONE -> false
        }
    }

    fun openOemAutostartSettings(): Boolean {
        val oem = detectOemFamily()
        val intent = resolveOemAutostartIntent(oem)
        if (intent != null && launchIntentSafe(intent)) {
            return true
        }
        val appDetails = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        return launchIntentSafe(appDetails)
    }

    fun getOemInstructions(oem: OemFamily, isArabic: Boolean): List<String> {
        return if (isArabic) {
            when (oem) {
                OemFamily.XIAOMI -> listOf(
                    "افتح تطبيق الحماية (Security) ← الأذونات ← التشغيل التلقائي (Autostart) وفعّل VpnFlow.",
                    "من شاشة التطبيقات الحديثة (Recents)، اضغط مطولاً على VpnFlow واختر رمز القفل 🔒.",
                    "في معلومات التطبيق ← موفر البطارية، اختر «لا توجد قيود» (No restrictions)."
                )
                OemFamily.SAMSUNG -> listOf(
                    "افتح الإعدادات ← البطارية ← حدود استخدام الخلفية ← التطبيقات التي لا تدخل في السكون أبداً، وأضف VpnFlow.",
                    "في معلومات التطبيق ← البطارية، اختر «غير مقيّد» (Unrestricted)."
                )
                OemFamily.OPPO_REALME -> listOf(
                    "افتح معلومات التطبيق ← استخدام البطارية ← فعّل «السماح بالنشاط في الخلفية» و«السماح بالتشغيل التلقائي».",
                    "اسحب بطاقة التطبيق للأسفل من شاشة المهام الحديثة لقفلها في الذاكرة."
                )
                OemFamily.VIVO -> listOf(
                    "افتح iManager ← إدارة التطبيقات ← التشغيل التلقائي ← فعّل VpnFlow.",
                    "من الإعدادات ← البطارية ← استهلاك الطاقة في الخلفية ← اختر «استهلاك مرتفع للخلفية»."
                )
                OemFamily.HUAWEI -> listOf(
                    "افتح الإعدادات ← البطارية ← تشغيل التطبيقات ← أوقف الإدارة التلقائية لـ VpnFlow وفعّل الخيارات الثلاثة يدوياً."
                )
                OemFamily.STOCK_OTHER -> listOf(
                    "من معلومات التطبيق ← البطارية، اختر «غير مقيّد» (Unrestricted).",
                    "تأكد من تفعيل خدمة إمكانية الوصول والإشعارات المستمرة."
                )
            }
        } else {
            when (oem) {
                OemFamily.XIAOMI -> listOf(
                    "Open Security app -> Permissions -> Autostart -> Enable VpnFlow.",
                    "In Recent Apps, long-press VpnFlow and tap the Lock icon.",
                    "In App Info -> Battery saver, select 'No restrictions'."
                )
                OemFamily.SAMSUNG -> listOf(
                    "Open Settings -> Battery -> Background usage limits -> Never sleeping apps -> Add VpnFlow.",
                    "In App Info -> Battery, choose 'Unrestricted'."
                )
                OemFamily.OPPO_REALME -> listOf(
                    "Open App Info -> Battery usage -> Enable 'Allow background activity' and 'Allow auto-launch'.",
                    "Lock VpnFlow in Recent Apps so ColorOS never kills the monitor."
                )
                OemFamily.VIVO -> listOf(
                    "Open iManager -> App manager -> Autostart -> Enable VpnFlow.",
                    "In Settings -> Battery -> Background power consumption -> Select 'High background power usage'."
                )
                OemFamily.HUAWEI -> listOf(
                    "Open Settings -> Battery -> App launch -> Switch VpnFlow to Manage manually and enable all 3 toggles."
                )
                OemFamily.STOCK_OTHER -> listOf(
                    "In App Info -> Battery, choose 'Unrestricted'.",
                    "Keep Accessibility Service and Persistent Notification enabled."
                )
            }
        }
    }

    private fun resolveOemAutostartIntent(oem: OemFamily): Intent? {
        val candidates: List<Intent> = when (oem) {
            OemFamily.XIAOMI -> listOf(
                Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
                Intent().setComponent(
                    ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                )
            )
            OemFamily.SAMSUNG -> listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.samsung.android.lool",
                        "com.samsung.android.sm.battery.ui.BatteryActivity"
                    )
                ),
                Intent().setComponent(
                    ComponentName(
                        "com.samsung.android.sm",
                        "com.samsung.android.sm.battery.ui.BatteryActivity"
                    )
                )
            )
            OemFamily.OPPO_REALME -> listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.coloros.safecenter",
                        "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                    )
                ),
                Intent().setComponent(
                    ComponentName(
                        "com.oplus.safecenter",
                        "com.oplus.safecenter.startupapp.StartupAppListActivity"
                    )
                )
            )
            OemFamily.VIVO -> listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.iqoo.secure",
                        "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"
                    )
                ),
                Intent().setComponent(
                    ComponentName(
                        "com.vivo.permissionmanager",
                        "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
                    )
                )
            )
            OemFamily.HUAWEI -> listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.huawei.systemmanager",
                        "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                    )
                )
            )
            OemFamily.STOCK_OTHER -> emptyList()
        }

        val pm = context.packageManager
        return candidates.firstOrNull { candidate ->
            candidate.resolveActivity(pm) != null
        }
    }

    private fun launchIntentSafe(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
