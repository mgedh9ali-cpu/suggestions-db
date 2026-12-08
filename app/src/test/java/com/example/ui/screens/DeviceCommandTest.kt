package com.example.ui.screens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceCommandTest {
    @Test fun arabicDialect() {
        assertEquals(DeviceCommand.PASSWORD, parseDeviceCommand("بدي أغيّر كلمة المرور"))
        assertEquals(DeviceCommand.WIFI, parseDeviceCommand("افتح الواي فاي"))
        assertEquals(DeviceCommand.BATTERY, parseDeviceCommand("افحص البطارية"))
        assertEquals(DeviceCommand.ACCESSIBILITY, parseDeviceCommand("افتح الصلاحيات"))
        assertEquals(DeviceCommand.NOTIFICATIONS, parseDeviceCommand("الإشعارات"))
    }
    @Test fun ambiguousAndDialectCommands() {
        assertNull(parseDeviceCommand("افتح الواي فاي والبلوتوث"))
        assertEquals(DeviceCommand.PASSWORD, parseDeviceCommand("بدي غير الباسورد"))
        assertEquals(DeviceCommand.WIFI, parseDeviceCommand("افتح الشبكه اللاسلكيه"))
    }
    @Test fun englishAndUnknown() {
        assertEquals(DeviceCommand.PASSWORD, parseDeviceCommand("change password"))
        assertEquals(DeviceCommand.BLUETOOTH, parseDeviceCommand("Bluetooth"))
        assertNull(parseDeviceCommand("مرحبا"))
        assertNull(parseDeviceCommand("لا تغير كلمة المرور"))
        assertNull(parseDeviceCommand("don't change password"))
    }
}
