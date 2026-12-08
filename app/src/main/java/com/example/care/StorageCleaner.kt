package com.example.care

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import java.io.File

data class StorageSummary(val totalBytes: Long, val freeBytes: Long) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0L)
    val usedPercent: Int get() = if (totalBytes <= 0) 0 else ((usedBytes * 100) / totalBytes).toInt()
}

data class AppCacheInfo(val packageName: String, val label: String, val cacheBytes: Long)

/**
 * Cleaning that Android actually allows a normal app to do:
 *  - this app's own cache,
 *  - junk files in shared storage (needs "All files access"),
 *  - reporting other apps' cache sizes (needs "Usage access"); clearing those is only possible
 *    from the system's app info screen, so the UI deep-links there.
 */
class StorageCleaner(private val context: Context) {

    fun root(): File = Environment.getExternalStorageDirectory()

    fun hasFilesAccess(): Boolean = CarePermissions.hasAllFilesAccess(context)

    fun summary(): StorageSummary {
        val stat = StatFs(Environment.getDataDirectory().path)
        return StorageSummary(totalBytes = stat.totalBytes, freeBytes = stat.availableBytes)
    }

    fun scanSharedStorage(): StorageScanResult =
        StorageScanner(root(), isApkInstalled = ::isApkInstalled).scan()

    fun deleteJunk(category: JunkCategory, items: List<JunkItem>): DeleteResult =
        StorageDeleter(root()).delete(category, items)

    fun ownCacheBytes(): Long = ownCacheDirs().sumOf { sizeOf(it) }

    /** Clears this app's cache folders. Returns how many bytes were freed. */
    fun clearOwnCache(): Long {
        var freed = 0L
        for (dir in ownCacheDirs()) {
            dir.listFiles()?.forEach { child ->
                val size = sizeOf(child)
                if (deleteWithoutFollowingLinks(child)) freed += size
            }
        }
        return freed
    }

    /** Biggest caches first. Empty when usage access is missing or the OS is older than 8.0. */
    fun appCaches(limit: Int = 15): List<AppCacheInfo> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return emptyList()
        if (!CarePermissions.hasUsageAccess(context)) return emptyList()
        val stats = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
            ?: return emptyList()
        val pm = context.packageManager

        @Suppress("DEPRECATION")
        val apps = try {
            pm.getInstalledApplications(0)
        } catch (e: Exception) {
            return emptyList()
        }
        val result = ArrayList<AppCacheInfo>()
        for (app in apps) {
            if ((app.flags and ApplicationInfo.FLAG_SYSTEM) != 0 && (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0) {
                continue
            }
            try {
                val cache = stats.queryStatsForPackage(
                    StorageManager.UUID_DEFAULT,
                    app.packageName,
                    Process.myUserHandle()
                ).cacheBytes
                if (cache > 0) {
                    result += AppCacheInfo(app.packageName, pm.getApplicationLabel(app).toString(), cache)
                }
            } catch (e: Exception) {
                // Package vanished or stats unavailable for this app; skip it.
            }
        }
        return result.sortedByDescending { it.cacheBytes }.take(limit)
    }

    private fun ownCacheDirs(): List<File> =
        listOfNotNull(context.cacheDir, context.externalCacheDir)

    private fun sizeOf(file: File): Long {
        if (StorageScanner.isSymbolicLink(file)) return 0L
        if (file.isFile) return file.length()
        var total = 0L
        file.listFiles()?.forEach { total += sizeOf(it) }
        return total
    }

    private fun deleteWithoutFollowingLinks(file: File): Boolean {
        if (StorageScanner.isSymbolicLink(file)) return file.delete()
        if (file.isDirectory) {
            var ok = true
            file.listFiles()?.forEach { ok = deleteWithoutFollowingLinks(it) && ok }
            return file.delete() && ok
        }
        return file.delete()
    }

    @Suppress("DEPRECATION")
    private fun isApkInstalled(apk: File): Boolean {
        val pm = context.packageManager
        return try {
            val pkg = pm.getPackageArchiveInfo(apk.path, 0)?.packageName ?: return false
            pm.getApplicationInfo(pkg, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        } catch (e: Exception) {
            false
        }
    }
}
