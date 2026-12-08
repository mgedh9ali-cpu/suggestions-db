package com.example.care

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityManager

data class MemorySnapshot(
    val totalBytes: Long,
    val availableBytes: Long,
    val thresholdBytes: Long,
    val lowMemory: Boolean
) {
    val usedBytes: Long get() = (totalBytes - availableBytes).coerceAtLeast(0L)
    val usedPercent: Int get() = if (totalBytes <= 0) 0 else ((usedBytes * 100) / totalBytes).toInt()
}

data class BoostCandidate(
    val packageName: String,
    val label: String,
    /** 0 when usage access is not granted and the real value is unknown. */
    val lastUsedMs: Long
)

data class BoostResult(
    val before: MemorySnapshot,
    val after: MemorySnapshot,
    val appsAsked: Int
) {
    /** Can be zero or negative: Android restarts some processes right away. */
    val freedBytes: Long get() = after.availableBytes - before.availableBytes
}

/**
 * Android manages memory on its own, and apps that promise to "boost RAM" mostly shuffle it
 * around. What a normal app can really do is ask the system to stop the *background* processes
 * of specific apps. That frees memory for a moment; the system may restart those apps later.
 * This class does exactly that, protects apps the phone needs, and measures the result.
 */
class MemoryBooster(
    private val context: Context,
    private val extraProtected: () -> Set<String> = { emptySet() }
) {
    private val pm: PackageManager = context.packageManager
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun snapshot(): MemorySnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return MemorySnapshot(info.totalMem, info.availMem, info.threshold, info.lowMemory)
    }

    fun whitelist(): Set<String> = prefs.getStringSet(KEY_WHITELIST, emptySet()).orEmpty().toSet()

    fun setWhitelisted(packageName: String, whitelisted: Boolean) {
        val updated = whitelist().toMutableSet()
        if (whitelisted) updated += packageName else updated -= packageName
        prefs.edit().putStringSet(KEY_WHITELIST, updated).apply()
    }

    /** Apps the phone, the user or this app's own automation depends on. Never stopped. */
    fun protectedPackages(): Set<String> {
        val out = HashSet<String>()
        out += context.packageName
        out += whitelist()
        out += extraProtected()

        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        @Suppress("DEPRECATION")
        pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            ?.let { out += it }

        Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.let { ComponentName.unflattenFromString(it)?.packageName }
            ?.let { out += it }

        runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()?.let { out += it }
        runCatching {
            (context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager)?.defaultDialerPackage
        }.getOrNull()?.let { out += it }

        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        runCatching {
            am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.mapNotNull { it.resolveInfo?.serviceInfo?.packageName }
        }.getOrNull()?.let { out += it }

        Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            ?.split(":")
            ?.mapNotNull { ComponentName.unflattenFromString(it)?.packageName }
            ?.let { out += it }

        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        dpm?.activeAdmins?.forEach { out += it.packageName }
        return out
    }

    /** User apps worth stopping: used recently when usage access exists, otherwise all launchable apps. */
    fun candidates(): List<BoostCandidate> {
        val protectedSet = protectedPackages()
        val lastUsed = recentlyUsed()
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

        @Suppress("DEPRECATION")
        val launchable = pm.queryIntentActivities(launcher, 0)
            .mapNotNull { it.activityInfo?.applicationInfo }
            .distinctBy { it.packageName }

        return launchable
            .filter { app ->
                app.packageName !in protectedSet &&
                    (app.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) == 0 &&
                    (lastUsed == null || app.packageName in lastUsed)
            }
            .map { app ->
                BoostCandidate(
                    packageName = app.packageName,
                    label = pm.getApplicationLabel(app).toString(),
                    lastUsedMs = lastUsed?.get(app.packageName) ?: 0L
                )
            }
            .sortedByDescending { it.lastUsedMs }
    }

    /** Blocks for about 1.5 s to let the system settle, so call it from a background thread. */
    fun boost(packages: Collection<String>): BoostResult {
        val before = snapshot()
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val protectedSet = protectedPackages()
        var asked = 0
        for (pkg in packages) {
            if (pkg in protectedSet) continue
            try {
                am.killBackgroundProcesses(pkg)
                asked++
            } catch (e: SecurityException) {
                // KILL_BACKGROUND_PROCESSES missing; nothing to do for this package.
            }
        }
        try {
            Thread.sleep(SETTLE_MS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        return BoostResult(before, snapshot(), asked)
    }

    private fun recentlyUsed(): Map<String, Long>? {
        if (!CarePermissions.hasUsageAccess(context)) return null
        val usage = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val stats = runCatching {
            usage.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - DAY_MS, now)
        }.getOrNull() ?: return null
        return stats.filter { it.lastTimeUsed > 0 }
            .groupBy { it.packageName }
            .mapValues { (_, list) -> list.maxOf { it.lastTimeUsed } }
    }

    companion object {
        private const val PREFS = "vpnflow_care"
        private const val KEY_WHITELIST = "boost_whitelist"
        private const val SETTLE_MS = 1500L
        private const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
