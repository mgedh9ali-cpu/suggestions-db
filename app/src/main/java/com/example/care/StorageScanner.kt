package com.example.care

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale

enum class JunkCategory { TEMP_FILES, THUMBNAILS, APK_FILES, EMPTY_FOLDERS, DUPLICATES }

data class JunkItem(
    val path: String,
    val sizeBytes: Long,
    val isDirectory: Boolean = false,
    /** For duplicates: the copy that is kept. For APKs: "installed" when the app is already on the phone. */
    val note: String? = null
)

data class JunkGroup(val category: JunkCategory, val items: List<JunkItem>) {
    val totalBytes: Long get() = items.sumOf { it.sizeBytes }
    val count: Int get() = items.size
}

data class StorageScanResult(
    val groups: Map<JunkCategory, JunkGroup>,
    val largeFiles: List<JunkItem>,
    val filesScanned: Int,
    val truncated: Boolean,
    val durationMs: Long
) {
    fun group(category: JunkCategory): JunkGroup =
        groups[category] ?: JunkGroup(category, emptyList())

    val reclaimableBytes: Long get() = groups.values.sumOf { it.totalBytes }
}

data class DeleteResult(
    val deletedCount: Int,
    val freedBytes: Long,
    val failedPaths: List<String>,
    val refusedPaths: List<String>
)

/**
 * Walks [root] once and groups files into categories a person can safely clear. It never
 * follows symbolic links and never enters the top-level "Android" folder, where other apps keep
 * their private data. It only reads; deleting is done by [StorageDeleter] after the user confirms.
 *
 * Only uses java.io so it can run (and be tested) on a plain JVM.
 */
class StorageScanner(
    root: File,
    private val isApkInstalled: (File) -> Boolean = { false },
    private val maxEntries: Int = 600_000,
    private val timeBudgetMs: Long = 25_000L,
    private val tempMinAgeMs: Long = 3L * 24 * 60 * 60 * 1000,
    private val largeFileThresholdBytes: Long = 100L * 1024 * 1024,
    private val duplicateMinBytes: Long = 1L * 1024 * 1024,
    private val maxDuplicateHashBytes: Long = 6L * 1024 * 1024 * 1024,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val root: File = root.canonicalFile
    private val startedAt = clock()

    private var entries = 0
    private var truncated = false

    private val tempFiles = ArrayList<JunkItem>()
    private val thumbnails = ArrayList<JunkItem>()
    private val apks = ArrayList<JunkItem>()
    private val emptyFolders = ArrayList<JunkItem>()
    private val largeFiles = ArrayList<JunkItem>()
    private val duplicateCandidates = HashMap<Long, MutableList<File>>()
    private var filesScanned = 0

    fun scan(): StorageScanResult {
        walk(root, depth = 0)
        val duplicates = findDuplicates()
        return StorageScanResult(
            groups = mapOf(
                JunkCategory.TEMP_FILES to JunkGroup(JunkCategory.TEMP_FILES, tempFiles),
                JunkCategory.THUMBNAILS to JunkGroup(JunkCategory.THUMBNAILS, thumbnails),
                JunkCategory.APK_FILES to JunkGroup(JunkCategory.APK_FILES, apks),
                JunkCategory.EMPTY_FOLDERS to JunkGroup(
                    JunkCategory.EMPTY_FOLDERS,
                    pruneNestedFolders(emptyFolders)
                ),
                JunkCategory.DUPLICATES to JunkGroup(JunkCategory.DUPLICATES, duplicates)
            ),
            largeFiles = largeFiles.sortedByDescending { it.sizeBytes }.take(MAX_LARGE_FILES),
            filesScanned = filesScanned,
            truncated = truncated,
            durationMs = clock() - startedAt
        )
    }

    private fun overBudget(): Boolean {
        if (truncated) return true
        if (entries >= maxEntries || clock() - startedAt > timeBudgetMs) {
            truncated = true
        }
        return truncated
    }

    /** Returns true when the directory (and everything below it) holds no files at all. */
    private fun walk(dir: File, depth: Int): Boolean {
        if (overBudget() || depth > MAX_DEPTH) return false

        val children = dir.listFiles() ?: return false
        var hasContent = false

        for (child in children) {
            if (overBudget()) return false
            entries++

            if (isSymbolicLink(child)) {
                hasContent = true
                continue
            }

            if (child.isDirectory) {
                if (depth == 0 && child.name.equals("Android", ignoreCase = true)) {
                    hasContent = true
                    continue
                }
                if (child.name == ".thumbnails") {
                    thumbnails += JunkItem(child.path, directorySize(child), isDirectory = true)
                    hasContent = true
                    continue
                }
                val childEmpty = walk(child, depth + 1)
                if (childEmpty) {
                    // Top-level folders (Download, DCIM, ...) are never offered, even when empty.
                    if (depth >= 1) {
                        emptyFolders += JunkItem(child.path, 0L, isDirectory = true)
                    }
                } else {
                    hasContent = true
                }
            } else if (child.isFile) {
                hasContent = true
                filesScanned++
                classifyFile(child)
            } else {
                hasContent = true
            }
        }
        return !hasContent
    }

    private fun classifyFile(file: File) {
        val size = file.length()
        val ext = file.extension.lowercase(Locale.ROOT)
        val age = clock() - file.lastModified()

        when {
            ext == "apk" -> apks += JunkItem(
                path = file.path,
                sizeBytes = size,
                note = if (isApkInstalled(file)) NOTE_INSTALLED else null
            )
            ext in TEMP_EXTENSIONS && age >= tempMinAgeMs -> tempFiles += JunkItem(file.path, size)
        }

        if (size >= largeFileThresholdBytes) {
            largeFiles += JunkItem(file.path, size)
        }
        if (size >= duplicateMinBytes && ext !in TEMP_EXTENSIONS) {
            duplicateCandidates.getOrPut(size) { ArrayList() } += file
        }
    }

    /** Drops folders that sit inside another listed empty folder; deleting the parent removes them. */
    private fun pruneNestedFolders(folders: List<JunkItem>): List<JunkItem> {
        val kept = ArrayList<JunkItem>()
        for (item in folders.sortedBy { it.path.length }) {
            val nested = kept.any { item.path.startsWith(it.path + File.separator) }
            if (!nested) kept += item
        }
        return kept
    }

    private fun directorySize(dir: File): Long {
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.addLast(dir)
        var visited = 0
        while (stack.isNotEmpty() && visited < 50_000) {
            val current = stack.removeLast()
            val list = current.listFiles() ?: continue
            for (item in list) {
                visited++
                if (isSymbolicLink(item)) continue
                if (item.isDirectory) stack.addLast(item) else total += item.length()
            }
        }
        return total
    }

    private fun findDuplicates(): List<JunkItem> {
        val result = ArrayList<JunkItem>()
        var hashedBytes = 0L

        val sameSize = duplicateCandidates.values.filter { it.size > 1 }
            .sortedByDescending { it[0].length() }

        for (candidates in sameSize) {
            if (clock() - startedAt > timeBudgetMs * 2 || hashedBytes > maxDuplicateHashBytes) {
                truncated = true
                break
            }
            val size = candidates[0].length()
            val byHash = HashMap<String, MutableList<File>>()
            for (file in candidates) {
                val hash = try {
                    sha256(file)
                } catch (e: IOException) {
                    continue
                }
                hashedBytes += size
                byHash.getOrPut(hash) { ArrayList() } += file
            }
            for (same in byHash.values) {
                if (same.size < 2) continue
                // Keep the oldest copy (the original); ties keep the shortest path.
                val ordered = same.sortedWith(
                    compareBy<File> { it.lastModified() }.thenBy { it.path.length }.thenBy { it.path }
                )
                val keep = ordered.first()
                ordered.drop(1).forEach {
                    result += JunkItem(it.path, size, note = keep.path)
                }
            }
        }
        return result
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(64 * 1024).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val NOTE_INSTALLED = "installed"
        private const val MAX_DEPTH = 40
        private const val MAX_LARGE_FILES = 25

        val TEMP_EXTENSIONS = setOf(
            "tmp", "temp", "crdownload", "part", "partial", "dmp", "log", "bak", "old"
        )

        /**
         * A symbolic link makes the canonical path differ from the absolute path of an entry
         * that was listed from an already-canonical parent.
         */
        fun isSymbolicLink(file: File): Boolean = try {
            val parent = file.parentFile
            val canonicalParent = parent?.canonicalFile ?: return false
            File(canonicalParent, file.name).canonicalPath != File(canonicalParent, file.name).absolutePath
        } catch (e: IOException) {
            true
        }
    }
}

/**
 * Deletes items found by [StorageScanner]. Every item is checked again right before it is
 * removed, so a stale or tampered list can never delete anything outside [root] or any file
 * that no longer matches its category.
 */
class StorageDeleter(root: File) {
    private val root: File = root.canonicalFile
    private val rootPrefix: String = this.root.path + File.separator

    fun delete(category: JunkCategory, items: List<JunkItem>): DeleteResult {
        var deleted = 0
        var freed = 0L
        val failed = ArrayList<String>()
        val refused = ArrayList<String>()

        for (item in items) {
            val file = File(item.path)
            if (!isDeletable(category, file, item)) {
                refused += item.path
                continue
            }
            val size = if (file.isDirectory) item.sizeBytes else file.length()
            val ok = if (file.isDirectory) deleteTree(file) else file.delete()
            if (ok) {
                deleted++
                freed += size
            } else {
                failed += item.path
            }
        }
        return DeleteResult(deleted, freed, failed, refused)
    }

    private fun isDeletable(category: JunkCategory, file: File, item: JunkItem): Boolean {
        if (!file.exists()) return false
        if (StorageScanner.isSymbolicLink(file)) return false

        val canonical = try {
            file.canonicalFile
        } catch (e: IOException) {
            return false
        }
        if (!canonical.path.startsWith(rootPrefix)) return false

        val relative = canonical.path.removePrefix(rootPrefix)
        val topLevel = relative.substringBefore(File.separatorChar)
        if (topLevel.equals("Android", ignoreCase = true)) return false
        if (!relative.contains(File.separatorChar) && category == JunkCategory.EMPTY_FOLDERS) return false

        val ext = canonical.extension.lowercase(Locale.ROOT)
        return when (category) {
            JunkCategory.TEMP_FILES -> canonical.isFile && ext in StorageScanner.TEMP_EXTENSIONS
            JunkCategory.APK_FILES -> canonical.isFile && ext == "apk"
            JunkCategory.THUMBNAILS -> canonical.isDirectory && canonical.name == ".thumbnails"
            JunkCategory.EMPTY_FOLDERS -> canonical.isDirectory && isEmptyTree(canonical, 0)
            JunkCategory.DUPLICATES ->
                canonical.isFile && canonical.length() == item.sizeBytes &&
                    item.note != null && File(item.note).isFile
        }
    }

    private fun isEmptyTree(dir: File, depth: Int): Boolean {
        if (depth > 40) return false
        val children = dir.listFiles() ?: return false
        return children.all {
            !StorageScanner.isSymbolicLink(it) && it.isDirectory && isEmptyTree(it, depth + 1)
        }
    }

    /** Deletes a directory tree without ever following a symbolic link out of it. */
    private fun deleteTree(dir: File): Boolean {
        val children = dir.listFiles() ?: return false
        var ok = true
        for (child in children) {
            ok = if (StorageScanner.isSymbolicLink(child)) {
                child.delete() && ok
            } else if (child.isDirectory) {
                deleteTree(child) && ok
            } else {
                child.delete() && ok
            }
        }
        return dir.delete() && ok
    }
}
