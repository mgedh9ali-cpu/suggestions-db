package com.example.care

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class StorageScannerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var root: File
    private val old = System.currentTimeMillis() - 10L * 24 * 3600 * 1000

    @Before
    fun setUp() {
        root = tmp.newFolder("sdcard").canonicalFile
    }

    private fun file(path: String, bytes: Int, mtime: Long = old, fill: Byte = 1): File {
        val f = File(root, path)
        f.parentFile!!.mkdirs()
        f.writeBytes(ByteArray(bytes) { fill })
        f.setLastModified(mtime)
        return f
    }

    @Test
    fun temporaryFiles_onlyOldOnesAreListed_andAndroidFolderIsIgnored() {
        file("Download/a.tmp", 100)
        file("Download/fresh.tmp", 100, System.currentTimeMillis())
        file("Download/keep.txt", 50)
        file("Android/data/com.x/cache/x.tmp", 10)

        val names = StorageScanner(root).scan().group(JunkCategory.TEMP_FILES).items.map { File(it.path).name }
        assertEquals(listOf("a.tmp"), names)
    }

    @Test
    fun thumbnails_areMeasuredAsOneDirectory() {
        file("DCIM/.thumbnails/t1", 300)
        file("DCIM/.thumbnails/t2", 400)
        file("DCIM/photo.jpg", 10)

        val item = StorageScanner(root).scan().group(JunkCategory.THUMBNAILS).items.single()
        assertEquals(700L, item.sizeBytes)
        assertTrue(item.isDirectory)
    }

    @Test
    fun apkFiles_areMarkedWhenAlreadyInstalled() {
        file("Download/app.apk", 2000)
        val result = StorageScanner(root, isApkInstalled = { true }).scan()
        assertEquals(StorageScanner.NOTE_INSTALLED, result.group(JunkCategory.APK_FILES).items.single().note)
    }

    @Test
    fun emptyFolders_nestedAreMerged_andTopLevelIsNeverOffered() {
        File(root, "Docs/Old/Empty/Deeper").mkdirs()
        file("Docs/keepme.txt", 1)
        File(root, "Music").mkdirs()

        val paths = StorageScanner(root).scan().group(JunkCategory.EMPTY_FOLDERS).items
            .map { it.path.removePrefix(root.path) }
        assertEquals(listOf("/Docs/Old"), paths)
    }

    @Test
    fun duplicates_keepTheOldestCopy_andIgnoreSameSizeDifferentContent() {
        val mb2 = 2 * 1024 * 1024
        file("Pictures/orig.bin", mb2, old - 1000, 7)
        file("Download/copy.bin", mb2, old, 7)
        file("Download/other.bin", mb2, old, 9)

        val dups = StorageScanner(root).scan().group(JunkCategory.DUPLICATES).items
        assertEquals(1, dups.size)
        assertEquals("copy.bin", File(dups[0].path).name)
        assertEquals("orig.bin", File(dups[0].note!!).name)
    }

    @Test
    fun deleter_refusesEverythingThatIsNotExactlyWhatWasScanned() {
        file("Download/keep.txt", 50)
        file("Android/data/com.x/cache/x.tmp", 10)
        File(root, "Music").mkdirs()
        file("Docs/a.txt", 1)
        val outside = tmp.newFolder("outside")
        File(outside, "secret.tmp").apply { writeText("do not touch"); setLastModified(old) }
        val deleter = StorageDeleter(root)

        assertEquals(0, deleter.delete(JunkCategory.TEMP_FILES, listOf(JunkItem(File(root, "Download/keep.txt").path, 50))).deletedCount)
        assertEquals(0, deleter.delete(JunkCategory.TEMP_FILES, listOf(JunkItem(File(outside, "secret.tmp").path, 12))).deletedCount)
        assertTrue(File(outside, "secret.tmp").exists())
        assertEquals(0, deleter.delete(JunkCategory.TEMP_FILES, listOf(JunkItem(File(root, "Android/data/com.x/cache/x.tmp").path, 10))).deletedCount)
        val folders = listOf(JunkItem(File(root, "Music").path, 0, true), JunkItem(File(root, "Docs").path, 0, true))
        assertEquals(0, deleter.delete(JunkCategory.EMPTY_FOLDERS, folders).deletedCount)
    }

    @Test
    fun deleter_neverFollowsASymbolicLinkOutOfStorage() {
        val outside = tmp.newFolder("outside2")
        File(outside, "secret.tmp").apply { writeText("do not touch"); setLastModified(old) }
        File(root, "Download").mkdirs()
        val created = try {
            Files.createSymbolicLink(File(root, "Download/link").toPath(), outside.toPath())
            true
        } catch (e: Exception) {
            false
        }
        assumeTrue("symbolic links not supported here", created)

        val scan = StorageScanner(root).scan()
        assertTrue(scan.group(JunkCategory.TEMP_FILES).items.isEmpty())
        val viaLink = JunkItem(File(root, "Download/link/secret.tmp").path, 12)
        assertEquals(0, StorageDeleter(root).delete(JunkCategory.TEMP_FILES, listOf(viaLink)).deletedCount)
        assertTrue(File(outside, "secret.tmp").exists())
    }

    @Test
    fun deletion_removesOnlyWhatEachCategoryAllows() {
        val mb2 = 2 * 1024 * 1024
        file("DCIM/.thumbnails/t1", 300)
        file("DCIM/photo.jpg", 10)
        file("Pictures/orig.bin", mb2, old - 1000, 7)
        file("Download/copy.bin", mb2, old, 7)
        file("Download/a.tmp", 100)
        file("Download/fresh.tmp", 100, System.currentTimeMillis())
        File(root, "Docs/Old/Empty").mkdirs()
        file("Docs/keepme.txt", 1)

        val scan = StorageScanner(root).scan()
        val deleter = StorageDeleter(root)
        assertEquals(1, deleter.delete(JunkCategory.THUMBNAILS, scan.group(JunkCategory.THUMBNAILS).items).deletedCount)
        assertFalse(File(root, "DCIM/.thumbnails").exists())
        assertTrue(File(root, "DCIM/photo.jpg").exists())

        assertEquals(1, deleter.delete(JunkCategory.DUPLICATES, scan.group(JunkCategory.DUPLICATES).items).deletedCount)
        assertTrue(File(root, "Pictures/orig.bin").exists())
        assertFalse(File(root, "Download/copy.bin").exists())

        assertEquals(1, deleter.delete(JunkCategory.EMPTY_FOLDERS, scan.group(JunkCategory.EMPTY_FOLDERS).items).deletedCount)
        assertFalse(File(root, "Docs/Old").exists())
        assertTrue(File(root, "Docs/keepme.txt").exists())

        assertEquals(1, deleter.delete(JunkCategory.TEMP_FILES, scan.group(JunkCategory.TEMP_FILES).items).deletedCount)
        assertTrue(File(root, "Download/fresh.tmp").exists())
        assertNotNull(scan.largeFiles)
    }
}
