package com.example.care

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.Settings

/** How much a finding lowers the device score. */
enum class Severity(val weight: Int) {
    INFO(0),
    LOW(2),
    MEDIUM(5),
    HIGH(9),
    CRITICAL(18)
}

enum class FindingCategory { DEVICE, APP, PRIVILEGED_ACCESS }

/**
 * What the user can tap to fix a finding. Android does not let a normal app change most of
 * these settings itself, so every fix opens the right system screen.
 */
sealed class FixAction {
    object None : FixAction()
    data class OpenScreen(val action: String, val packageName: String? = null) : FixAction()
    data class Uninstall(val packageName: String) : FixAction()
}

fun FixAction.toIntent(): Intent? = when (this) {
    FixAction.None -> null
    is FixAction.OpenScreen -> Intent(action).apply {
        if (packageName != null) data = Uri.parse("package:$packageName")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    is FixAction.Uninstall -> Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/** Opens the intent and reports whether any activity handled it. */
fun Context.launchFix(fix: FixAction): Boolean {
    val intent = fix.toIntent() ?: return false
    return try {
        startActivity(intent)
        true
    } catch (e: Exception) {
        false
    }
}

data class SecurityFinding(
    /** Stable id such as "device.no_screen_lock"; the UI maps it to localized text. */
    val id: String,
    val category: FindingCategory,
    val severity: Severity,
    val packageName: String? = null,
    val appLabel: String? = null,
    val evidence: List<String> = emptyList(),
    val fix: FixAction = FixAction.None
)

enum class SecurityGrade { EXCELLENT, GOOD, FAIR, POOR }

data class ScanReport(
    val score: Int,
    val grade: SecurityGrade,
    val findings: List<SecurityFinding>,
    val appsScanned: Int,
    val durationMs: Long,
    val scannedAt: Long
) {
    val criticalCount: Int get() = findings.count { it.severity == Severity.CRITICAL }
    val highCount: Int get() = findings.count { it.severity == Severity.HIGH }
    val mediumCount: Int get() = findings.count { it.severity == Severity.MEDIUM }
}

/** Runtime checks for the special access the Care tools can use. */
object CarePermissions {

    @Suppress("DEPRECATION")
    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            ops.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasAllFilesAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    fun usageAccessFix(): FixAction = FixAction.OpenScreen(Settings.ACTION_USAGE_ACCESS_SETTINGS)

    fun allFilesAccessFix(context: Context): FixAction {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            FixAction.OpenScreen(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                context.packageName
            )
        } else {
            FixAction.OpenScreen(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, context.packageName)
        }
    }
}
