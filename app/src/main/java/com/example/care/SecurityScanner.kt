package com.example.care

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Looks at the device configuration and at the installed apps and reports concrete,
 * verifiable problems. It is NOT an antivirus: it has no malware signature database and
 * cannot read other apps' code. Everything it reports comes from system APIs.
 */
class SecurityScanner(private val context: Context) {

    private val pm: PackageManager = context.packageManager
    private val ownPackage: String = context.packageName

    fun scan(): ScanReport {
        val started = SystemClock.elapsedRealtime()
        val findings = ArrayList<SecurityFinding>()

        findings += checkDevice()

        val packages = loadPackages()
        val userApps = packages.filter { !isSystem(it) && it.packageName != ownPackage }
        val privileged = checkPrivilegedAccess()
        findings += privileged.findings
        findings += checkApps(userApps, privileged.packages)

        val sorted = findings.sortedWith(
            compareByDescending<SecurityFinding> { it.severity.weight }.thenBy { it.id }
        )
        val score = computeScore(sorted)
        return ScanReport(
            score = score,
            grade = gradeOf(score),
            findings = sorted,
            appsScanned = userApps.size,
            durationMs = SystemClock.elapsedRealtime() - started,
            scannedAt = System.currentTimeMillis()
        )
    }

    // ---------------------------------------------------------------- device posture

    private fun checkDevice(): List<SecurityFinding> {
        val out = ArrayList<SecurityFinding>()
        val resolver = context.contentResolver

        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard != null && !keyguard.isDeviceSecure) {
            out += device(
                "device.no_screen_lock", Severity.CRITICAL,
                fix = FixAction.OpenScreen(Settings.ACTION_SECURITY_SETTINGS)
            )
        }

        val patch = Build.VERSION.SECURITY_PATCH
        val patchAgeDays = patchAgeInDays(patch)
        if (patchAgeDays != null) {
            val severity = when {
                patchAgeDays > 365 -> Severity.HIGH
                patchAgeDays > 180 -> Severity.MEDIUM
                patchAgeDays > 90 -> Severity.LOW
                else -> null
            }
            if (severity != null) {
                out += device(
                    "device.patch_old", severity,
                    evidence = listOf(patch, "$patchAgeDays"),
                    fix = FixAction.OpenScreen(Settings.ACTION_DEVICE_INFO_SETTINGS)
                )
            }
        }

        val adb = safeGlobalInt(Settings.Global.ADB_ENABLED)
        val wirelessAdb = safeGlobalInt("adb_wifi_enabled")
        if (wirelessAdb == 1) {
            out += device(
                "device.wireless_debugging", Severity.HIGH,
                fix = FixAction.OpenScreen(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            )
        } else if (adb == 1) {
            out += device(
                "device.usb_debugging", Severity.MEDIUM,
                fix = FixAction.OpenScreen(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            )
        } else if (safeGlobalInt(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED) == 1) {
            out += device(
                "device.developer_options", Severity.INFO,
                fix = FixAction.OpenScreen(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            )
        }

        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        if (dpm != null && dpm.storageEncryptionStatus == DevicePolicyManager.ENCRYPTION_STATUS_INACTIVE) {
            out += device(
                "device.not_encrypted", Severity.HIGH,
                fix = FixAction.OpenScreen(Settings.ACTION_SECURITY_SETTINGS)
            )
        }

        val rootEvidence = rootIndicators()
        if (rootEvidence.isNotEmpty()) {
            out += device("device.root_signs", Severity.MEDIUM, evidence = rootEvidence)
        }

        if (verifiedBootState() == "orange") {
            out += device("device.bootloader_unlocked", Severity.MEDIUM)
        }

        if (Build.TAGS?.contains("test-keys") == true) {
            out += device("device.test_keys_build", Severity.LOW)
        }
        return out
    }

    private fun device(
        id: String,
        severity: Severity,
        evidence: List<String> = emptyList(),
        fix: FixAction = FixAction.None
    ) = SecurityFinding(
        id = id,
        category = FindingCategory.DEVICE,
        severity = severity,
        evidence = evidence,
        fix = fix
    )

    private fun safeGlobalInt(name: String): Int = try {
        Settings.Global.getInt(context.contentResolver, name, 0)
    } catch (e: Exception) {
        0
    }

    private fun patchAgeInDays(patch: String?): Long? {
        if (patch.isNullOrBlank()) return null
        return try {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(patch) ?: return null
            val diff = System.currentTimeMillis() - parsed.time
            if (diff < 0) 0 else TimeUnit.MILLISECONDS.toDays(diff)
        } catch (e: Exception) {
            null
        }
    }

    private fun rootIndicators(): List<String> {
        val evidence = ArrayList<String>()
        val suPaths = listOf(
            "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su",
            "/system/app/Superuser.apk", "/system/bin/.ext/.su"
        )
        suPaths.filter { File(it).exists() }.forEach { evidence += it }
        val managers = listOf(
            "com.topjohnwu.magisk", "eu.chainfire.supersu", "me.weishu.kernelsu",
            "com.koushikdutta.superuser", "com.noshufou.android.su"
        )
        managers.filter { isInstalled(it) }.forEach { evidence += it }
        return evidence
    }

    private fun verifiedBootState(): String? = try {
        val process = ProcessBuilder("getprop", "ro.boot.verifiedbootstate")
            .redirectErrorStream(true)
            .start()
        val line = process.inputStream.bufferedReader().use { it.readLine() }
        process.destroy()
        line?.trim()?.lowercase(Locale.US)
    } catch (e: Exception) {
        null
    }

    // ---------------------------------------------------------------- privileged access

    private class PrivilegedResult(
        val findings: List<SecurityFinding>,
        val packages: Set<String>
    )

    private fun checkPrivilegedAccess(): PrivilegedResult {
        val findings = ArrayList<SecurityFinding>()
        val flagged = HashSet<String>()

        // Accessibility services can read the screen and tap for the user.
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val services = try {
            am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).orEmpty()
        } catch (e: Exception) {
            emptyList()
        }
        for (info in services) {
            val pkg = info.resolveInfo?.serviceInfo?.packageName ?: continue
            if (pkg == ownPackage || isSystemPackage(pkg)) continue
            val canRead = (info.capabilities and
                AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT) != 0
            val canGesture = (info.capabilities and
                AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES) != 0
            findings += privileged(
                id = "access.accessibility",
                severity = if (canRead) Severity.HIGH else Severity.MEDIUM,
                pkg = pkg,
                evidence = buildList {
                    if (canRead) add("read_screen")
                    if (canGesture) add("perform_gestures")
                },
                fix = FixAction.OpenScreen(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            )
            flagged += pkg
        }

        // Notification listeners can read every notification, including one-time codes.
        val listeners = try {
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        } catch (e: Exception) {
            null
        }
        listeners?.split(":")
            ?.mapNotNull { ComponentName.unflattenFromString(it)?.packageName }
            ?.distinct()
            ?.forEach { pkg ->
                if (pkg == ownPackage || isSystemPackage(pkg)) return@forEach
                findings += privileged(
                    id = "access.notification_listener",
                    severity = Severity.MEDIUM,
                    pkg = pkg,
                    fix = FixAction.OpenScreen(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                )
                flagged += pkg
            }

        // Device administrators can lock the device, wipe it and block uninstall.
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        dpm?.activeAdmins?.map { it.packageName }?.distinct()?.forEach { pkg ->
            if (pkg == ownPackage || isSystemPackage(pkg)) return@forEach
            findings += privileged(
                id = "access.device_admin",
                severity = Severity.HIGH,
                pkg = pkg,
                fix = FixAction.OpenScreen(Settings.ACTION_SECURITY_SETTINGS)
            )
            flagged += pkg
        }
        return PrivilegedResult(findings, flagged)
    }

    private fun privileged(
        id: String,
        severity: Severity,
        pkg: String,
        evidence: List<String> = emptyList(),
        fix: FixAction
    ) = SecurityFinding(
        id = id,
        category = FindingCategory.PRIVILEGED_ACCESS,
        severity = severity,
        packageName = pkg,
        appLabel = labelOf(pkg),
        evidence = evidence,
        fix = fix
    )

    // ---------------------------------------------------------------- installed apps

    private fun checkApps(apps: List<PackageInfo>, alreadyPrivileged: Set<String>): List<SecurityFinding> {
        val out = ArrayList<SecurityFinding>()
        val sideloaded = ArrayList<String>()
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager

        for (info in apps) {
            val pkg = info.packageName
            val appInfo = info.applicationInfo ?: continue
            val label = labelOf(pkg)
            val granted = grantedPermissions(info)
            val fromStore = installerOf(pkg) in TRUSTED_INSTALLERS
            if (!fromStore) sideloaded += "$label ($pkg)"

            // Points describe how much sensitive data the app can reach.
            val reasons = ArrayList<String>()
            var points = 0
            fun add(p: Int, reason: String) {
                points += p
                reasons += reason
            }
            if (granted.any { it in SMS_PERMISSIONS }) add(4, "sms")
            if (granted.any { it in CALL_PERMISSIONS }) add(3, "calls")
            if ("android.permission.RECORD_AUDIO" in granted) add(2, "microphone")
            if ("android.permission.CAMERA" in granted) add(1, "camera")
            if ("android.permission.ACCESS_BACKGROUND_LOCATION" in granted) add(3, "background_location")
            else if ("android.permission.ACCESS_FINE_LOCATION" in granted) add(1, "location")
            if ("android.permission.READ_CONTACTS" in granted) add(1, "contacts")
            if (pkg in alreadyPrivileged) add(4, "privileged_access")
            if (hasOverlay(appOps, info)) add(2, "overlay")
            if (canInstallApps(appOps, info)) add(2, "install_apps")

            val hiddenIcon = points > 0 && pm.getLaunchIntentForPackage(pkg) == null
            if (hiddenIcon) add(3, "no_launcher_icon")
            if (!fromStore && points > 0) add(3, "not_from_store")
            val oldTarget = appInfo.targetSdkVersion < Build.VERSION_CODES.M
            if (oldTarget && points > 0) add(1, "old_target_sdk")

            // Apps that came from a store are only reported at extreme levels, which keeps
            // false alarms low for messengers and social apps that legitimately ask a lot.
            val severity = when {
                points >= 14 -> Severity.HIGH
                !fromStore && points >= 9 -> Severity.HIGH
                !fromStore && points >= 6 -> Severity.MEDIUM
                hiddenIcon && points >= 6 -> Severity.MEDIUM
                else -> null
            }
            if (severity != null) {
                out += SecurityFinding(
                    id = "app.risky_combination",
                    category = FindingCategory.APP,
                    severity = severity,
                    packageName = pkg,
                    appLabel = label,
                    evidence = reasons,
                    fix = FixAction.OpenScreen(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
                )
            }

            if ((appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                out += SecurityFinding(
                    id = "app.debuggable",
                    category = FindingCategory.APP,
                    severity = Severity.MEDIUM,
                    packageName = pkg,
                    appLabel = label,
                    fix = FixAction.Uninstall(pkg)
                )
            }
        }

        if (sideloaded.isNotEmpty()) {
            out += SecurityFinding(
                id = "app.sideloaded_summary",
                category = FindingCategory.APP,
                severity = if (sideloaded.size > 15) Severity.MEDIUM else Severity.LOW,
                evidence = sideloaded.sorted().take(40),
                fix = FixAction.None
            )
        }
        return out
    }

    private fun grantedPermissions(info: PackageInfo): Set<String> {
        val names = info.requestedPermissions ?: return emptySet()
        val flags = info.requestedPermissionsFlags ?: return emptySet()
        val granted = HashSet<String>()
        for (i in names.indices) {
            if (i < flags.size && (flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0) {
                granted += names[i]
            }
        }
        return granted
    }

    private fun hasOverlay(ops: AppOpsManager?, info: PackageInfo): Boolean {
        if (info.requestedPermissions?.contains("android.permission.SYSTEM_ALERT_WINDOW") != true) return false
        val uid = info.applicationInfo?.uid ?: return false
        return when (opMode(ops, "android:system_alert_window", uid, info.packageName)) {
            AppOpsManager.MODE_ALLOWED -> true
            AppOpsManager.MODE_DEFAULT ->
                pm.checkPermission("android.permission.SYSTEM_ALERT_WINDOW", info.packageName) ==
                    PackageManager.PERMISSION_GRANTED
            else -> false
        }
    }

    private fun canInstallApps(ops: AppOpsManager?, info: PackageInfo): Boolean {
        if (info.requestedPermissions?.contains("android.permission.REQUEST_INSTALL_PACKAGES") != true) return false
        val uid = info.applicationInfo?.uid ?: return false
        return opMode(ops, "android:request_install_packages", uid, info.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }

    @Suppress("DEPRECATION")
    private fun opMode(ops: AppOpsManager?, op: String, uid: Int, pkg: String): Int {
        if (ops == null) return AppOpsManager.MODE_ERRORED
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ops.unsafeCheckOpNoThrow(op, uid, pkg)
            } else {
                ops.checkOpNoThrow(op, uid, pkg)
            }
        } catch (e: Exception) {
            AppOpsManager.MODE_ERRORED
        }
    }

    // ---------------------------------------------------------------- helpers

    @Suppress("DEPRECATION")
    private fun loadPackages(): List<PackageInfo> {
        val flags = PackageManager.GET_PERMISSIONS
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                pm.getInstalledPackages(flags)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun isSystem(info: PackageInfo): Boolean {
        val flags = info.applicationInfo?.flags ?: return false
        return (flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
    }

    private fun isSystemPackage(pkg: String): Boolean = try {
        val flags = pm.getApplicationInfo(pkg, 0).flags
        (flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
    } catch (e: Exception) {
        false
    }

    private fun isInstalled(pkg: String): Boolean = try {
        pm.getApplicationInfo(pkg, 0)
        true
    } catch (e: Exception) {
        false
    }

    private fun labelOf(pkg: String): String = try {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }

    @Suppress("DEPRECATION")
    private fun installerOf(pkg: String): String? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(pkg).installingPackageName
        } else {
            pm.getInstallerPackageName(pkg)
        }
    } catch (e: Exception) {
        null
    }

    companion object {
        private val SMS_PERMISSIONS = setOf(
            "android.permission.READ_SMS",
            "android.permission.RECEIVE_SMS",
            "android.permission.SEND_SMS"
        )
        private val CALL_PERMISSIONS = setOf(
            "android.permission.READ_CALL_LOG",
            "android.permission.PROCESS_OUTGOING_CALLS",
            "android.permission.ANSWER_PHONE_CALLS"
        )

        /** Stores whose review process we treat as a basic trust signal. */
        val TRUSTED_INSTALLERS = setOf(
            "com.android.vending",
            "com.xiaomi.mipicks",
            "com.xiaomi.market",
            "com.sec.android.app.samsungapps",
            "com.huawei.appmarket",
            "com.amazon.venezia",
            "org.fdroid.fdroid"
        )

        /**
         * Device-level problems count in full (up to 55 points). Per app, the worst finding
         * counts fully and the others count a quarter, with the app total capped at 45 points,
         * so a phone with many mildly noisy apps does not drop to zero.
         */
        fun computeScore(findings: List<SecurityFinding>): Int {
            val deviceLoss = findings
                .filter { it.category == FindingCategory.DEVICE }
                .sumOf { it.severity.weight }
                .coerceAtMost(55)

            val byApp = findings
                .filter { it.category != FindingCategory.DEVICE }
                .groupBy { it.packageName ?: "" }
            var appLoss = 0.0
            for ((_, list) in byApp) {
                val weights = list.map { it.severity.weight }.sortedDescending()
                if (weights.isEmpty()) continue
                appLoss += weights.first() + weights.drop(1).sum() * 0.25
            }
            val total = deviceLoss + appLoss.coerceAtMost(45.0)
            return (100 - total).toInt().coerceIn(0, 100)
        }

        fun gradeOf(score: Int): SecurityGrade = when {
            score >= 85 -> SecurityGrade.EXCELLENT
            score >= 70 -> SecurityGrade.GOOD
            score >= 50 -> SecurityGrade.FAIR
            else -> SecurityGrade.POOR
        }
    }
}
