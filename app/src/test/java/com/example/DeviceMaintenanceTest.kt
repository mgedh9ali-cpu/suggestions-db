package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.maintenance.DeviceMaintenance
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeviceMaintenanceTest {
    @Test
    fun cleansOnlyRegularCacheFilesAndKeepsUserData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val userData = context.filesDir.resolve("saved-routines").apply { writeText("keep") }
        val cache = context.cacheDir.resolve("test-preview").apply { writeText("12345") }
        val link = context.cacheDir.resolve("link-to-routines")
        Files.createSymbolicLink(link.toPath(), userData.toPath())

        val maintenance = DeviceMaintenance(context)
        val before = maintenance.inspectStorage()
        val result = maintenance.cleanCache()
        val after = maintenance.inspectStorage()

        assertFalse(cache.exists())
        assertTrue(Files.isSymbolicLink(link.toPath()))
        assertEquals("keep", userData.readText())
        assertTrue(result.removedFiles >= 1)
        assertTrue(result.removedBytes >= 5)
        assertEquals(before.cacheBytes - result.removedBytes, after.cacheBytes)
    }
}
