package com.example.data.maintenance

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class AppReview(
    val packageName: String,
    val label: String,
    val grantedSensitivePermissions: List<String>,
    val hasLegacyTarget: Boolean,
    val installerUnknown: Boolean
)

data class DeviceReview(
    val inspectedApps: Int,
    val appsToReview: List<AppReview>,
    val hasScreenLock: Boolean?,
    val securityPatch: String
)

data class StorageSummary(val cacheBytes: Long, val availableBytes: Long)
data class CleanupResult(val removedBytes: Long, val removedFiles: Int, val failedFiles: Int)

class DeviceMaintenance(private val context: Context) {
    private val sensitivePermissions = setOf(
        Manifest.permission.CAMERA,
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.READ_SMS,
        Manifest.permission.RECEIVE_SMS,
        Manifest.permission.READ_CALL_LOG
    )

    suspend fun inspectApps(onProgress: (done: Int, total: Int) -> Unit): DeviceReview = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
            .filter { it.packageName != context.packageName && it.applicationInfo != null }
        val flagged = mutableListOf<AppReview>()
        onProgress(0, packages.size)
        packages.forEachIndexed { index, pkg ->
            currentCoroutineContext().ensureActive()
            review(pm, pkg)?.let(flagged::add)
            if ((index + 1) % 8 == 0 || index == packages.lastIndex) onProgress(index + 1, packages.size)
        }
        DeviceReview(
            inspectedApps = packages.size,
            appsToReview = flagged.sortedWith(
                compareByDescending<AppReview> { it.hasLegacyTarget || it.installerUnknown }
                    .thenByDescending { it.grantedSensitivePermissions.size }
                    .thenBy { it.label.lowercase() }
            ),
            hasScreenLock = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure,
            securityPatch = Build.VERSION.SECURITY_PATCH.orEmpty()
        )
    }

    private fun review(pm: PackageManager, pkg: PackageInfo): AppReview? {
        val app = pkg.applicationInfo ?: return null
        if (!app.enabled || app.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0) {
            return null
        }
        val permissionFlags = pkg.requestedPermissionsFlags
        val granted = pkg.requestedPermissions.orEmpty().filterIndexed { index, permission ->
            permission in sensitivePermissions && (permissionFlags?.getOrNull(index) ?: 0) and
                PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
        }
        val legacy = app.targetSdkVersion < Build.VERSION_CODES.P
        val unknownSource = runCatching {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) pm.getInstallSourceInfo(pkg.packageName).installingPackageName == null
            else pm.getInstallerPackageName(pkg.packageName) == null
        }.getOrDefault(false)
        if (granted.isEmpty() && !legacy && !unknownSource) return null
        val label = runCatching { pm.getApplicationLabel(app).toString() }.getOrDefault(pkg.packageName)
        return AppReview(pkg.packageName, label, granted, legacy, unknownSource)
    }

    suspend fun inspectStorage(): StorageSummary = withContext(Dispatchers.IO) {
        var bytes = 0L
        cacheFiles().forEach { file ->
            currentCoroutineContext().ensureActive()
            bytes += file.length()
        }
        StorageSummary(bytes, StatFs(context.filesDir.path).availableBytes)
    }

    suspend fun cleanCache(): CleanupResult = withContext(Dispatchers.IO) {
        var removedBytes = 0L
        var removedFiles = 0
        var failedFiles = 0
        cacheFiles().forEach { file ->
            currentCoroutineContext().ensureActive()
            if (!file.isFile || !isDirectPath(file)) return@forEach
            val bytes = file.length()
            if (file.delete()) {
                removedBytes += bytes
                removedFiles++
            } else if (file.exists()) {
                failedFiles++
            }
        }
        CleanupResult(removedBytes, removedFiles, failedFiles)
    }

    private fun cacheFiles(): Sequence<File> {
        val cache = context.cacheDir.absoluteFile
        return cache.walkTopDown()
            .onEnter(::isDirectPath)
            .filter { it.isFile && isDirectPath(it) }
    }

    private fun isDirectPath(file: File): Boolean =
        runCatching { file.canonicalFile == file.absoluteFile }.getOrDefault(false)
}
