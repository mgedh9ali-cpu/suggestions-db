package com.example.automation

import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import java.io.File
import java.time.LocalDate

internal data class DeviceCareSnapshot(
    val availableRam: Long?,
    val totalRam: Long?,
    val lowMemory: Boolean,
    val freeStorage: Long?,
    val cacheBytes: Long,
    val secureLock: Boolean,
    val securityPatch: String?,
    val outdatedPatch: Boolean
)

internal data class CacheCleanup(val freedBytes: Long, val failedEntries: Int)

internal object DeviceCare {
    fun inspect(context: Context): DeviceCareSnapshot {
        val memory = context.getSystemService(ActivityManager::class.java)?.let {
            ActivityManager.MemoryInfo().also(it::getMemoryInfo)
        }
        val patch = Build.VERSION.SECURITY_PATCH?.takeIf { it.isNotBlank() }
        val outdated = if (Build.VERSION.SDK_INT >= 26 && patch != null) {
            runCatching { LocalDate.parse(patch).isBefore(LocalDate.now().minusMonths(3)) }.getOrDefault(false)
        } else {
            false
        }
        return DeviceCareSnapshot(
            availableRam = memory?.availMem,
            totalRam = memory?.totalMem,
            lowMemory = memory?.lowMemory == true,
            freeStorage = runCatching { StatFs(context.filesDir.path).availableBytes }.getOrNull(),
            cacheBytes = visitCache(context.cacheDir, delete = false).freedBytes,
            secureLock = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true,
            securityPatch = patch,
            outdatedPatch = outdated
        )
    }

    fun clearAppCache(context: Context): CacheCleanup = visitCache(context.cacheDir, delete = true)

    private fun visitCache(directory: File, delete: Boolean): CacheCleanup {
        val entries = directory.listFiles() ?: return CacheCleanup(0, if (delete) 1 else 0)
        var bytes = 0L
        var failures = 0
        for (entry in entries) {
            // Only descend into ordinary children of the app's canonical private cache.
            val regularChild = runCatching { entry.canonicalFile == File(directory.canonicalFile, entry.name) }
                .getOrDefault(false)
            if (!regularChild) continue
            if (entry.isDirectory) {
                val result = visitCache(entry, delete)
                bytes += result.freedBytes
                failures += result.failedEntries
                if (delete && !entry.delete() && entry.exists()) failures++
            } else {
                val size = entry.length()
                if (!delete || entry.delete()) bytes += size
                else if (entry.exists()) failures++
            }
        }
        return CacheCleanup(bytes, failures)
    }
}
