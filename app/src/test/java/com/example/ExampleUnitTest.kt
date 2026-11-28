package com.example

import android.os.BatteryManager
import com.example.ai.AiAutomationRepository
import com.example.automation.BatteryHealthCode
import com.example.automation.BatteryHealthMonitor
import com.example.automation.ChargeSourceCode
import com.example.automation.OemFamily
import com.example.automation.SystemBatteryTelemetry
import com.example.automation.VpnAutomationExecutor
import com.example.data.local.AutomationRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for VpnFlow logic.
 */
class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun batteryHealthMonitorComputesSurvivalScoreAndOemChecklist() {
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

        assertEquals(
            BatteryHealthCode.OVERHEAT,
            BatteryHealthMonitor.mapHealthCode(BatteryManager.BATTERY_HEALTH_OVERHEAT)
        )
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
    fun aiRepositoryMatchesExistingRulesByVoiceQuery() {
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

    @Test
    fun vpnExecutorKeywordMatchingExcludesDisconnect() {
        val connectKeywords = listOf("connect", "اتصال", "start")
        val disconnectKeywords = listOf("disconnect", "قطع الاتصال", "stop")

        assertFalse(
            VpnAutomationExecutor.matchesKeywordsSafely(
                text = "Disconnect",
                desc = "",
                viewId = "",
                keywords = connectKeywords,
                excludedKeywords = disconnectKeywords
            )
        )
        assertFalse(
            VpnAutomationExecutor.matchesKeywordsSafely(
                text = "قطع الاتصال",
                desc = "",
                viewId = "",
                keywords = connectKeywords,
                excludedKeywords = disconnectKeywords
            )
        )
        assertTrue(
            VpnAutomationExecutor.matchesKeywordsSafely(
                text = "Connect",
                desc = "",
                viewId = "",
                keywords = connectKeywords,
                excludedKeywords = disconnectKeywords
            )
        )
    }
}
