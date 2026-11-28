package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.automation.OemCompatibilityManager
import com.example.automation.OemFamily
import com.example.data.local.RoomTypeConverters
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("VpnFlow", appName)
    }

    @Test
    fun `room type converters round trip package list`() {
        val converters = RoomTypeConverters()
        val packages = listOf("org.telegram.messenger", "com.zhiliaoapp.musically")
        val encoded = converters.fromPackageList(packages)
        val decoded = converters.toPackageList(encoded)
        assertEquals(packages, decoded)
    }

    @Test
    fun `oem compatibility manager detects major manufacturers`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val oem = OemCompatibilityManager(context)
        assertEquals(OemFamily.XIAOMI, oem.detectOemFamily("Xiaomi"))
        assertEquals(OemFamily.XIAOMI, oem.detectOemFamily("POCO"))
        assertEquals(OemFamily.SAMSUNG, oem.detectOemFamily("samsung"))
        assertEquals(OemFamily.OPPO_REALME, oem.detectOemFamily("Realme"))
        assertEquals(OemFamily.VIVO, oem.detectOemFamily("vivo"))
    }
}
