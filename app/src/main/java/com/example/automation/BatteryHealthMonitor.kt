package com.example.automation

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

enum class BatteryHealthCode {
    GOOD,
    OVERHEAT,
    DEAD,
    OVER_VOLTAGE,
    COLD,
    UNKNOWN
}

enum class ChargeSourceCode {
    AC,
    USB,
    WIRELESS,
    BATTERY
}

enum class BatterySettingsAction {
    IGNORE_BATTERY_OPTIMIZATION,
    OEM_AUTOSTART,
    POWER_SAVER_SETTINGS,
    APP_DETAILS
}

data class OemBatteryActionItem(
    val title: String,
    val detail: String,
    val isWarning: Boolean,
    val actionType: BatterySettingsAction
)

data class SystemBatteryTelemetry(
    val levelPercent: Int,
    val isCharging: Boolean,
    val chargeSource: ChargeSourceCode,
    val temperatureCelsius: Float,
    val voltageMv: Int,
    val healthStatus: BatteryHealthCode,
    val isPowerSaveMode: Boolean,
    val isIgnoringBatteryOptimization: Boolean,
    val isBackgroundRestricted: Boolean,
    val isDeviceIdleMode: Boolean,
    val reliabilityScore: Int,
    val oemFamily: OemFamily,
    val manufacturer: String,
    val model: String,
    val androidVersion: Int
)

class BatteryHealthMonitor(
    private val context: Context,
    private val oemManager: OemCompatibilityManager = OemCompatibilityManager(context)
) {

    fun inspect(): SystemBatteryTelemetry {
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val rawLevel = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val rawScale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val levelPercent = if (rawLevel >= 0 && rawScale > 0) {
            ((rawLevel * 100f) / rawScale).toInt().coerceIn(0, 100)
        } else {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 0
        }

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val (isCharging, chargeSource) = mapChargeSource(status, plugged)

        val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = rawTemp / 10f
        val voltageMv = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0).coerceAtLeast(0)
        val rawHealth = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val healthStatus = mapHealthCode(rawHealth)

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isPowerSaveMode = powerManager?.isPowerSaveMode == true
        val isDeviceIdleMode = powerManager?.isDeviceIdleMode == true
        val isIgnoringBatteryOpt = oemManager.isIgnoringBatteryOptimizations()

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isBackgroundRestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            activityManager?.isBackgroundRestricted == true
        } else {
            false
        }

        val manufacturer = Build.MANUFACTURER.orEmpty().trim().ifEmpty { "Android" }
        val model = Build.MODEL.orEmpty().trim()
        val oemFamily = oemManager.detectOemFamily(manufacturer)

        val reliabilityScore = computeReliabilityScore(
            isIgnoringBatteryOptimization = isIgnoringBatteryOpt,
            isBackgroundRestricted = isBackgroundRestricted,
            isPowerSaveMode = isPowerSaveMode,
            isDeviceIdleMode = isDeviceIdleMode,
            levelPercent = levelPercent,
            healthStatus = healthStatus
        )

        return SystemBatteryTelemetry(
            levelPercent = levelPercent,
            isCharging = isCharging,
            chargeSource = chargeSource,
            temperatureCelsius = tempC,
            voltageMv = voltageMv,
            healthStatus = healthStatus,
            isPowerSaveMode = isPowerSaveMode,
            isIgnoringBatteryOptimization = isIgnoringBatteryOpt,
            isBackgroundRestricted = isBackgroundRestricted,
            isDeviceIdleMode = isDeviceIdleMode,
            reliabilityScore = reliabilityScore,
            oemFamily = oemFamily,
            manufacturer = manufacturer,
            model = model,
            androidVersion = Build.VERSION.SDK_INT
        )
    }

    fun executeAction(action: BatterySettingsAction): Boolean {
        return when (action) {
            BatterySettingsAction.IGNORE_BATTERY_OPTIMIZATION -> oemManager.requestIgnoreBatteryOptimization()
            BatterySettingsAction.OEM_AUTOSTART -> oemManager.openOemAutostartSettings()
            BatterySettingsAction.POWER_SAVER_SETTINGS -> openPowerSaverSettings()
            BatterySettingsAction.APP_DETAILS -> openAppBatteryDetails()
        }
    }

    fun openPowerSaverSettings(): Boolean {
        return launchIntentSafe(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) ||
            launchIntentSafe(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
    }

    fun openAppBatteryDetails(): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        return launchIntentSafe(intent)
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

    companion object {
        fun mapHealthCode(androidHealth: Int): BatteryHealthCode {
            return when (androidHealth) {
                BatteryManager.BATTERY_HEALTH_GOOD -> BatteryHealthCode.GOOD
                BatteryManager.BATTERY_HEALTH_OVERHEAT -> BatteryHealthCode.OVERHEAT
                BatteryManager.BATTERY_HEALTH_DEAD -> BatteryHealthCode.DEAD
                BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> BatteryHealthCode.OVER_VOLTAGE
                BatteryManager.BATTERY_HEALTH_COLD -> BatteryHealthCode.COLD
                else -> BatteryHealthCode.UNKNOWN
            }
        }

        fun mapChargeSource(status: Int, plugged: Int): Pair<Boolean, ChargeSourceCode> {
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                plugged != 0
            val source = when {
                (plugged and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> ChargeSourceCode.AC
                (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> ChargeSourceCode.USB
                (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> ChargeSourceCode.WIRELESS
                else -> ChargeSourceCode.BATTERY
            }
            return isCharging to source
        }

        fun computeReliabilityScore(
            isIgnoringBatteryOptimization: Boolean,
            isBackgroundRestricted: Boolean,
            isPowerSaveMode: Boolean,
            isDeviceIdleMode: Boolean,
            levelPercent: Int,
            healthStatus: BatteryHealthCode
        ): Int {
            var score = 100
            if (!isIgnoringBatteryOptimization) score -= 35
            if (isBackgroundRestricted) score -= 30
            if (isPowerSaveMode) score -= 20
            if (isDeviceIdleMode) score -= 10
            if (levelPercent in 1..15) score -= 10
            if (healthStatus == BatteryHealthCode.OVERHEAT ||
                healthStatus == BatteryHealthCode.DEAD ||
                healthStatus == BatteryHealthCode.OVER_VOLTAGE
            ) {
                score -= 10
            }
            return score.coerceIn(0, 100)
        }

        fun getOemBatteryChecklist(
            telemetry: SystemBatteryTelemetry,
            isArabic: Boolean
        ): List<OemBatteryActionItem> {
            val items = mutableListOf<OemBatteryActionItem>()

            if (isArabic) {
                items += OemBatteryActionItem(
                    title = "استثناء تحسين البطارية (Android Doze)",
                    detail = if (telemetry.isIgnoringBatteryOptimization) {
                        "مفعّل — لن يوقف أندرويد خدمة مراقبة الـ VPN أثناء السكون."
                    } else {
                        "غير مستثنى — قد يوقف النظام خدمة الأتمتة بعد إغلاق الشاشة."
                    },
                    isWarning = !telemetry.isIgnoringBatteryOptimization,
                    actionType = BatterySettingsAction.IGNORE_BATTERY_OPTIMIZATION
                )
                if (telemetry.isBackgroundRestricted) {
                    items += OemBatteryActionItem(
                        title = "تقييد النشاط بالخلفية مفعّل",
                        detail = "افتح معلومات التطبيق ← البطارية واختر «غير مقيّد» للسماح بتشغيل قواعد الـ VPN تلقائياً.",
                        isWarning = true,
                        actionType = BatterySettingsAction.APP_DETAILS
                    )
                }
                if (telemetry.isPowerSaveMode) {
                    items += OemBatteryActionItem(
                        title = "وضع توفير الطاقة نشط حالياً",
                        detail = "توفير الطاقة يجمّد خدمات الخلفية ويبطئ استجابة النقرات الذكية على الـ VPN.",
                        isWarning = true,
                        actionType = BatterySettingsAction.POWER_SAVER_SETTINGS
                    )
                }
                when (telemetry.oemFamily) {
                    OemFamily.XIAOMI -> {
                        items += OemBatteryActionItem(
                            title = "شاومي HyperOS / MIUI: التشغيل التلقائي",
                            detail = "فعّل «التشغيل التلقائي» (Autostart) لـ VpnFlow وتطبيق الـ VPN حتى يعملا بعد إعادة التشغيل.",
                            isWarning = true,
                            actionType = BatterySettingsAction.OEM_AUTOSTART
                        )
                        items += OemBatteryActionItem(
                            title = "شاومي: موفر البطارية «لا توجد قيود»",
                            detail = "في معلومات التطبيق ← موفر البطارية، اختر «لا توجد قيود» واقفل التطبيق في شاشة المهام الحديثة 🔒.",
                            isWarning = false,
                            actionType = BatterySettingsAction.APP_DETAILS
                        )
                    }
                    OemFamily.SAMSUNG -> {
                        items += OemBatteryActionItem(
                            title = "سامسونج OneUI: التطبيقات التي لا تنام أبداً",
                            detail = "أضف VpnFlow وتطبيق الـ VPN إلى «التطبيقات التي لا تدخل في السكون أبداً» من إعدادات البطارية.",
                            isWarning = true,
                            actionType = BatterySettingsAction.OEM_AUTOSTART
                        )
                        items += OemBatteryActionItem(
                            title = "سامسونج: وضع البطارية غير المقيّد",
                            detail = "في معلومات التطبيق ← البطارية اختر «غير مقيّد» (Unrestricted) لمنع توقف الخدمة ليلاً.",
                            isWarning = false,
                            actionType = BatterySettingsAction.APP_DETAILS
                        )
                    }
                    OemFamily.OPPO_REALME -> {
                        items += OemBatteryActionItem(
                            title = "أوبو / ريلمي / ون بلس ColorOS",
                            detail = "فعّل «السماح بالنشاط في الخلفية» و«التشغيل التلقائي» ثم اسحب بطاقة التطبيق للأسفل لقفلها.",
                            isWarning = true,
                            actionType = BatterySettingsAction.OEM_AUTOSTART
                        )
                    }
                    OemFamily.VIVO -> {
                        items += OemBatteryActionItem(
                            title = "فيفو FuntouchOS: استهلاك مرتفع بالخلفية",
                            detail = "فعّل التشغيل التلقائي في iManager واختر «استهلاك مرتفع للخلفية» لضمان عدم قتل المراقب.",
                            isWarning = true,
                            actionType = BatterySettingsAction.OEM_AUTOSTART
                        )
                    }
                    OemFamily.HUAWEI -> {
                        items += OemBatteryActionItem(
                            title = "هواوي EMUI: إدارة تشغيل التطبيقات يدوياً",
                            detail = "أوقف الإدارة التلقائية لـ VpnFlow وفعّل التشغيل التلقائي والثانوي والنشاط بالخلفية.",
                            isWarning = true,
                            actionType = BatterySettingsAction.OEM_AUTOSTART
                        )
                    }
                    OemFamily.STOCK_OTHER -> {
                        items += OemBatteryActionItem(
                            title = "ضبط بطارية التطبيق على «غير مقيّد»",
                            detail = "تأكد من ضبط استخدام البطارية على Unrestricted داخل معلومات التطبيق.",
                            isWarning = false,
                            actionType = BatterySettingsAction.APP_DETAILS
                        )
                    }
                }
            } else {
                items += OemBatteryActionItem(
                    title = "Android Doze Exemption",
                    detail = if (telemetry.isIgnoringBatteryOptimization) {
                        "Granted — Android will not freeze the VPN automation monitor in Doze."
                    } else {
                        "Restricted — System Doze can pause background VPN triggers after screen-off."
                    },
                    isWarning = !telemetry.isIgnoringBatteryOptimization,
                    actionType = BatterySettingsAction.IGNORE_BATTERY_OPTIMIZATION
                )
                if (telemetry.isBackgroundRestricted) {
                    items += OemBatteryActionItem(
                        title = "Background Activity Restricted",
                        detail = "Open App Info -> Battery and switch to 'Unrestricted' so rules fire reliably.",
                        isWarning = true,
                        actionType = BatterySettingsAction.APP_DETAILS
                    )
                }
                if (telemetry.isPowerSaveMode) {
                    items += OemBatteryActionItem(
                        title = "System Power Saver Active",
                        detail = "Battery Saver throttles background services and delays Accessibility VPN clicks.",
                        isWarning = true,
                        actionType = BatterySettingsAction.POWER_SAVER_SETTINGS
                    )
                }
                when (telemetry.oemFamily) {
                    OemFamily.XIAOMI -> {
                        items += OemBatteryActionItem(
                            title = "Xiaomi HyperOS / MIUI: Autostart",
                            detail = "Enable Autostart for both VpnFlow and your VPN client so background triggers survive.",
                            isWarning = true,
                            actionType = BatterySettingsAction.OEM_AUTOSTART
                        )
                        items += OemBatteryActionItem(
                            title = "Xiaomi: 'No restrictions' & Recents Lock",
                            detail = "Set Battery saver to 'No restrictions' in App Info and lock VpnFlow in Recent Apps.",
                            isWarning = false,
                            actionType = BatterySettingsAction.APP_DETAILS
                        )
                    }
                    OemFamily.SAMSUNG -> {
                        items += OemBatteryActionItem(
                            title = "Samsung OneUI: Never Sleeping Apps",
                            detail = "Add VpnFlow and your VPN app to 'Never sleeping apps' under Background usage limits.",
                            isWarning = true,
                            actionType = BatterySettingsAction.OEM_AUTOSTART
                        )
                        items += OemBatteryActionItem(
                            title = "Samsung: Unrestricted Battery Mode",
                            detail = "In App Info -> Battery, select 'Unrestricted' to prevent overnight termination.",
                            isWarning = false,
                            actionType = BatterySettingsAction.APP_DETAILS
                        )
                    }
                    OemFamily.OPPO_REALME -> {
                        items += OemBatteryActionItem(
                            title = "Oppo / Realme / OnePlus ColorOS",
                            detail = "Enable 'Allow background activity' and 'Allow auto-launch', then lock VpnFlow in Recents.",
                            isWarning = true,
                            actionType = BatterySettingsAction.OEM_AUTOSTART
                        )
                    }
                    OemFamily.VIVO -> {
                        items += OemBatteryActionItem(
                            title = "Vivo FuntouchOS: High Background Power",
                            detail = "Enable Autostart in iManager and choose 'High background power usage' for VpnFlow.",
                            isWarning = true,
                            actionType = BatterySettingsAction.OEM_AUTOSTART
                        )
                    }
                    OemFamily.HUAWEI -> {
                        items += OemBatteryActionItem(
                            title = "Huawei EMUI: Manage Manually",
                            detail = "Disable automatic management in App launch and toggle Auto-launch, Secondary launch, and Run in background.",
                            isWarning = true,
                            actionType = BatterySettingsAction.OEM_AUTOSTART
                        )
                    }
                    OemFamily.STOCK_OTHER -> {
                        items += OemBatteryActionItem(
                            title = "Unrestricted App Battery Mode",
                            detail = "Verify App Info -> Battery is set to 'Unrestricted' for continuous VPN monitoring.",
                            isWarning = false,
                            actionType = BatterySettingsAction.APP_DETAILS
                        )
                    }
                }
            }

            return items
        }
    }
}
