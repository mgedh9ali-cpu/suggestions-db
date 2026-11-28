package com.example

import android.content.Context
import android.os.BatteryManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiAutomationRepository
import com.example.automation.BatteryHealthCode
import com.example.automation.BatteryHealthMonitor
import com.example.automation.ChargeSourceCode
import com.example.automation.OemCompatibilityManager
import com.example.automation.OemFamily
import com.example.automation.SystemBatteryTelemetry
import com.example.data.local.AppDatabase
import com.example.data.local.AutomationRule
import com.example.data.local.RoomTypeConverters
import com.example.data.local.TriggerType
import com.example.data.local.VpnExecutionStrategy
import com.example.data.repository.AutomationRuleRepository
import com.example.data.share.WorkflowShareManager
import com.example.data.templates.StarterTemplatesProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun `workflow share manager round trip preserves trigger and auto restore fields`() {
        val original = AutomationRule(
            ruleName = "Night Reading",
            triggerType = TriggerType.SCHEDULED_TIME.key,
            scheduledHour = 21,
            scheduledMinute = 30,
            targetAppPackages = listOf("com.google.android.youtube"),
            vpnAppPackage = "",
            vpnAppLabel = "",
            connectOnOpen = false,
            disconnectOnClose = false,
            autoReturnToTarget = false,
            delayMs = 1800L,
            strategy = VpnExecutionStrategy.GEMINI_VISION_CLICK,
            autoRestoreState = true,
            targetBrightnessPercent = 35,
            enableDndOnOpen = true,
            targetMediaVolumePercent = 60,
            toggleFlashlightOnOpen = true,
            showFloatingBubble = true,
            floatingQuickReplyText = "Be right back"
        )
        val json = WorkflowShareManager.exportRuleToJson(original)
        val importedResult = WorkflowShareManager.importRuleFromJson(json)
        assertTrue(importedResult.isSuccess)
        val imported = importedResult.getOrThrow()
        assertEquals(original.ruleName, imported.ruleName)
        assertEquals(TriggerType.SCHEDULED_TIME.key, imported.triggerType)
        assertEquals(21, imported.scheduledHour)
        assertEquals(30, imported.scheduledMinute)
        assertEquals(VpnExecutionStrategy.GEMINI_VISION_CLICK, imported.strategy)
        assertEquals(35, imported.targetBrightnessPercent)
        assertEquals(true, imported.enableDndOnOpen)
        assertEquals(60, imported.targetMediaVolumePercent)
        assertEquals(true, imported.toggleFlashlightOnOpen)
        assertEquals("Be right back", imported.floatingQuickReplyText)
    }

    @Test
    fun `starter templates provider returns arabic and english templates`() {
        val templates = StarterTemplatesProvider.getTemplates()
        assertTrue(templates.size >= 5)
        assertTrue(templates.any { !it.isNotificationTemplate })
        assertTrue(templates.any { it.isNotificationTemplate })
    }

    @Test
    fun `automation rule repository bulk deletes selected rule ids`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = AutomationRuleRepository(db.automationRuleDao())
            val id1 = repo.saveRule(
                AutomationRule(
                    ruleName = "Rule 1",
                    targetAppPackages = listOf("org.telegram.messenger"),
                    vpnAppPackage = "com.wireguard.android",
                    vpnAppLabel = "WireGuard"
                )
            )
            val id2 = repo.saveRule(
                AutomationRule(
                    ruleName = "Rule 2",
                    targetAppPackages = listOf("com.google.android.youtube"),
                    vpnAppPackage = "com.wireguard.android",
                    vpnAppLabel = "WireGuard"
                )
            )
            val id3 = repo.saveRule(
                AutomationRule(
                    ruleName = "Rule 3",
                    targetAppPackages = listOf("com.whatsapp"),
                    vpnAppPackage = "com.wireguard.android",
                    vpnAppLabel = "WireGuard"
                )
            )

            repo.deleteRulesByIds(listOf(id1, id3))
            val remaining = repo.getAllRulesSync()
            assertEquals(1, remaining.size)
            assertEquals(id2, remaining.first().id)
            assertEquals("Rule 2", remaining.first().ruleName)
        } finally {
            db.close()
        }
    }

    @Test
    fun `battery health monitor computes survival score and oem checklist`() {
        val optimalScore = BatteryHealthMonitor.computeReliabilityScore(
            isIgnoringBatteryOptimization = true,
            isBackgroundRestricted = false,
            isPowerSaveMode = false,
            isDeviceIdleMode = false,
            levelPercent = 82,
            healthStatus = BatteryHealthCode.GOOD
        )
        assertEquals(100, optimalScore)

        val restrictedScore = BatteryHealthMonitor.computeReliabilityScore(
            isIgnoringBatteryOptimization = false,
            isBackgroundRestricted = true,
            isPowerSaveMode = true,
            isDeviceIdleMode = false,
            levelPercent = 12,
            healthStatus = BatteryHealthCode.GOOD
        )
        assertEquals(5, restrictedScore)

        assertEquals(BatteryHealthCode.OVERHEAT, BatteryHealthMonitor.mapHealthCode(BatteryManager.BATTERY_HEALTH_OVERHEAT))
        val (charging, source) = BatteryHealthMonitor.mapChargeSource(
            status = BatteryManager.BATTERY_STATUS_CHARGING,
            plugged = BatteryManager.BATTERY_PLUGGED_AC
        )
        assertTrue(charging)
        assertEquals(ChargeSourceCode.AC, source)

        val sampleTelemetry = SystemBatteryTelemetry(
            levelPercent = 70,
            isCharging = false,
            chargeSource = ChargeSourceCode.BATTERY,
            temperatureCelsius = 33.5f,
            voltageMv = 3950,
            healthStatus = BatteryHealthCode.GOOD,
            isPowerSaveMode = false,
            isIgnoringBatteryOptimization = false,
            isBackgroundRestricted = false,
            isDeviceIdleMode = false,
            reliabilityScore = 65,
            oemFamily = OemFamily.XIAOMI,
            manufacturer = "Xiaomi",
            model = "Redmi Note",
            androidVersion = 35
        )
        val checklistEn = BatteryHealthMonitor.getOemBatteryChecklist(sampleTelemetry, isArabic = false)
        assertTrue(checklistEn.any { it.title.contains("Xiaomi") })
        assertTrue(checklistEn.any { it.isWarning })
    }

    @Test
    fun `ai repository matches existing rules by voice query`() {
        val repo = AiAutomationRepository()
        val rules = listOf(
            AutomationRule(
                id = 1L,
                ruleName = "Telegram VPN",
                targetAppPackages = listOf("org.telegram.messenger"),
                vpnAppPackage = "com.wireguard.android",
                vpnAppLabel = "WireGuard"
            ),
            AutomationRule(
                id = 2L,
                ruleName = "حماية تيك توك",
                targetAppPackages = listOf("com.zhiliaoapp.musically"),
                vpnAppPackage = "com.wireguard.android",
                vpnAppLabel = "WireGuard"
            )
        )

        val exact = repo.findMatchingExistingRule("Telegram VPN", rules)
        assertNotNull(exact)
        assertEquals(1L, exact?.id)

        val partial = repo.findMatchingExistingRule("تيك توك", rules)
        assertNotNull(partial)
        assertEquals(2L, partial?.id)

        val missing = repo.findMatchingExistingRule("Spotify", rules)
        assertNull(missing)
    }
}
