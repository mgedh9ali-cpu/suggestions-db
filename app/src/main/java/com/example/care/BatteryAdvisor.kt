package com.example.care

import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import java.util.concurrent.TimeUnit

data class AppUsageEntry(
    val packageName: String,
    val label: String,
    val foregroundMs: Long,
    val foregroundServiceMs: Long
)

data class BatteryTip(
    /** Stable id such as "battery.saver_off_low"; the UI maps it to localized text. */
    val id: String,
    val severity: Severity,
    val evidence: List<String> = emptyList(),
    val fix: FixAction = FixAction.None
)

data class BatteryCareReport(
    val levelPercent: Int,
    val charging: Boolean,
    val temperatureC: Float,
    val powerSaveOn: Boolean,
    val usageAccess: Boolean,
    val topApps: List<AppUsageEntry>,
    val tips: List<BatteryTip>
)

/**
 * Explains where battery goes using only data Android exposes: screen time per app, foreground
 * service time, battery optimization exemptions and a few settings that are known to cost power.
 * It does not invent a "boost" percentage; changes are made by the user through the shown screens.
 */
class BatteryAdvisor(private val context: Context) {

    private val pm: PackageManager = context.packageManager

    fun analyze(): BatteryCareReport {
        val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempC = (sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f

        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val saveOn = power.isPowerSaveMode

        val usageGranted = CarePermissions.hasUsageAccess(context)
        val topApps = if (usageGranted) loadTopApps() else emptyList()

        val tips = ArrayList<BatteryTip>()

        if (!usageGranted) {
            tips += BatteryTip("battery.need_usage_access", Severity.INFO, fix = CarePermissions.usageAccessFix())
        }
        if (percent in 0..20 && !charging && !saveOn) {
            tips += BatteryTip(
                "battery.saver_off_low", Severity.MEDIUM,
                evidence = listOf("$percent"),
                fix = FixAction.OpenScreen(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            )
        }
        if (tempC >= 42f) {
            tips += BatteryTip(
                "battery.hot", Severity.MEDIUM,
                evidence = listOf(String.format("%.1f", tempC))
            )
        }

        val timeout = settingsSystemInt(Settings.System.SCREEN_OFF_TIMEOUT, 30_000)
        if (timeout > 60_000) {
            tips += BatteryTip(
                "battery.screen_timeout_long", Severity.LOW,
                evidence = listOf("${timeout / 1000}"),
                fix = FixAction.OpenScreen(Settings.ACTION_DISPLAY_SETTINGS)
            )
        }
        val manualBrightness = settingsSystemInt(
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        ) == Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        val brightness = settingsSystemInt(Settings.System.SCREEN_BRIGHTNESS, 128)
        if (manualBrightness && brightness > 200) {
            tips += BatteryTip(
                "battery.brightness_high", Severity.LOW,
                fix = FixAction.OpenScreen(Settings.ACTION_DISPLAY_SETTINGS)
            )
        }

        val exempt = appsIgnoringOptimization(power)
        if (exempt.size >= 3) {
            tips += BatteryTip(
                "battery.optimization_exempt",
                if (exempt.size >= 8) Severity.MEDIUM else Severity.LOW,
                evidence = exempt.take(15),
                fix = FixAction.OpenScreen(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            )
        }

        val heavyService = topApps.filter { it.foregroundServiceMs >= TimeUnit.HOURS.toMillis(2) }
        if (heavyService.isNotEmpty()) {
            tips += BatteryTip(
                "battery.foreground_service_heavy", Severity.MEDIUM,
                evidence = heavyService.map { it.label },
                fix = FixAction.OpenScreen(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS, heavyService.first().packageName
                )
            )
        }

        return BatteryCareReport(
            levelPercent = percent,
            charging = charging,
            temperatureC = tempC,
            powerSaveOn = saveOn,
            usageAccess = usageGranted,
            topApps = topApps.take(8),
            tips = tips.sortedByDescending { it.severity.weight }
        )
    }

    private fun settingsSystemInt(name: String, default: Int): Int = try {
        Settings.System.getInt(context.contentResolver, name, default)
    } catch (e: Exception) {
        default
    }

    private fun loadTopApps(): List<AppUsageEntry> {
        val usage = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()
        val now = System.currentTimeMillis()
        val stats: List<UsageStats> = runCatching {
            usage.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - TimeUnit.DAYS.toMillis(1), now)
        }.getOrNull().orEmpty()

        return stats.groupBy { it.packageName }
            .map { (pkg, list) ->
                val fgService = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    list.sumOf { it.totalTimeForegroundServiceUsed }
                } else 0L
                AppUsageEntry(
                    packageName = pkg,
                    label = labelOf(pkg),
                    foregroundMs = list.sumOf { it.totalTimeInForeground },
                    foregroundServiceMs = fgService
                )
            }
            .filter { (it.foregroundMs > 0 || it.foregroundServiceMs > 0) && it.packageName != context.packageName }
            .sortedByDescending { it.foregroundMs + it.foregroundServiceMs }
    }

    private fun appsIgnoringOptimization(power: PowerManager): List<String> {
        @Suppress("DEPRECATION")
        val apps = try {
            pm.getInstalledApplications(0)
        } catch (e: Exception) {
            return emptyList()
        }
        return apps
            .filter {
                (it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) == 0 &&
                    it.packageName != context.packageName &&
                    power.isIgnoringBatteryOptimizations(it.packageName)
            }
            .map { pm.getApplicationLabel(it).toString() }
            .sorted()
    }

    private fun labelOf(pkg: String): String = try {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }
}
