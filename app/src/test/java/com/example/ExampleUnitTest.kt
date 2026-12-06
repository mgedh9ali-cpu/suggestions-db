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
import com.example.data.local.ExecutionLogEntity
import com.example.data.local.ExecutionStatus
import com.example.data.share.RuleBackupCrypto
import com.example.data.share.WorkflowShareManager
import com.example.domain.usecase.ComputeAnalyticsUseCase
import com.example.domain.usecase.LogFilterCategory
import com.example.domain.usecase.RuleFilterCategory
import com.example.domain.usecase.filterAutomationRules
import com.example.domain.usecase.filterExecutionLogs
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

    @Test
    fun computeAnalyticsSummarizesSevenDayWindowAndTopWorkflows() {
        val now = 1_700_000_000_000L
        val eightDaysAgo = now - (8L * 24L * 60L * 60L * 1000L)
        val oneHourAgo = now - (60L * 60L * 1000L)

        val rules = listOf(
            AutomationRule(
                id = 1L,
                ruleName = "Telegram VPN",
                targetAppPackages = listOf("org.telegram.messenger"),
                vpnAppPackage = "com.wireguard.android",
                vpnAppLabel = "WireGuard",
                isEnabled = true,
                autoRestoreState = true
            ),
            AutomationRule(
                id = 2L,
                ruleName = "Reading Mode",
                targetAppPackages = listOf("org.read"),
                vpnAppPackage = "",
                vpnAppLabel = "",
                isEnabled = false,
                autoRestoreState = false
            )
        )

        val logs = listOf(
            ExecutionLogEntity(
                id = 1L,
                timestamp = oneHourAgo,
                workflowName = "Telegram VPN",
                actionType = "Connect",
                status = ExecutionStatus.SUCCESS.name,
                detailMessage = "OK"
            ),
            ExecutionLogEntity(
                id = 2L,
                timestamp = oneHourAgo,
                workflowName = "Telegram VPN",
                actionType = "Restore",
                status = ExecutionStatus.RESTORED.name,
                detailMessage = "Restored"
            ),
            ExecutionLogEntity(
                id = 3L,
                timestamp = oneHourAgo,
                workflowName = "Reading Mode",
                actionType = "Connect",
                status = ExecutionStatus.FAILED.name,
                detailMessage = "Failed"
            ),
            ExecutionLogEntity(
                id = 4L,
                timestamp = eightDaysAgo,
                workflowName = "Old Rule",
                actionType = "Connect",
                status = ExecutionStatus.FAILED.name,
                detailMessage = "Expired outside 7 days"
            )
        )

        val summary = ComputeAnalyticsUseCase()(rules, logs, nowMs = now)
        assertEquals(2, summary.totalRules)
        assertEquals(1, summary.activeRules)
        assertEquals(1, summary.pausedRules)
        assertEquals(1, summary.autoRestoreRules)
        assertEquals(3, summary.totalRuns7d)
        assertEquals(1, summary.successCount7d)
        assertEquals(1, summary.restoredCount7d)
        assertEquals(1, summary.failedCount7d)
        assertEquals(66, summary.successRatePercent)
        assertEquals(7, summary.days.size)
        assertEquals(summary.totalRuns7d, summary.days.sumOf { it.total })
        assertEquals(1, summary.days.last().failures)
        assertEquals("Telegram VPN", summary.topWorkflows.firstOrNull()?.workflowName)
        assertEquals(2, summary.topWorkflows.firstOrNull()?.runCount)
    }

    @Test
    fun encryptedRuleExportAndImportRoundTripWorksAndRejectsWrongPassword() {
        val rule = AutomationRule(
            id = 10L,
            ruleName = "حماية تيليغرام المشفرة",
            targetAppPackages = listOf("org.telegram.messenger"),
            vpnAppPackage = "com.wireguard.android",
            vpnAppLabel = "WireGuard",
            autoRestoreState = true,
            targetBrightnessPercent = 75,
            recordedTapX = 0.2f,
            recordedTapY = 0.8f
        )

        assertTrue(WorkflowShareManager.exportEncryptedRuleJson(rule, "short-pass").isFailure)
        val encryptedResult = WorkflowShareManager.exportEncryptedRuleJson(rule, "secret-123456")
        assertTrue(encryptedResult.isSuccess)
        val payload = encryptedResult.getOrThrow()

        assertTrue(RuleBackupCrypto.isEncryptedPayload(payload))
        assertTrue(WorkflowShareManager.isEncryptedPayload(payload))

        // Importing without password fails
        assertTrue(WorkflowShareManager.importRuleFromJson(payload, null).isFailure)
        // Importing with wrong password fails
        assertTrue(WorkflowShareManager.importRuleFromJson(payload, "wrong-pass").isFailure)

        // Importing with right password restores original Arabic name & settings
        val imported = WorkflowShareManager.importRuleFromJson(payload, "secret-123456")
        assertTrue(imported.isSuccess)
        val decoded = imported.getOrThrow()
        assertTrue(!decoded.isEnabled)
        assertEquals("حماية تيليغرام المشفرة", decoded.ruleName)
        assertEquals("com.wireguard.android", decoded.vpnAppPackage)
        assertEquals(75, decoded.targetBrightnessPercent)
        assertEquals(0.2f, decoded.recordedTapX)
        assertEquals(0.8f, decoded.recordedTapY)
    }

    @Test
    fun ruleAndLogFilterPredicatesFilterCorrectly() {
        val activeVpn = AutomationRule(
            id = 1L,
            ruleName = "VPN Rule",
            targetAppPackages = listOf("a"),
            vpnAppPackage = "com.wireguard.android",
            vpnAppLabel = "WG",
            isEnabled = true,
            autoRestoreState = false
        )
        val pausedRestore = AutomationRule(
            id = 2L,
            ruleName = "Brightness Rule",
            targetAppPackages = listOf("b"),
            vpnAppPackage = "",
            vpnAppLabel = "",
            isEnabled = false,
            autoRestoreState = true,
            targetBrightnessPercent = 90
        )
        val rules = listOf(activeVpn, pausedRestore)

        assertEquals(2, filterAutomationRules(rules, RuleFilterCategory.ALL).size)
        assertEquals(listOf(activeVpn), filterAutomationRules(rules, RuleFilterCategory.ACTIVE))
        assertEquals(listOf(pausedRestore), filterAutomationRules(rules, RuleFilterCategory.PAUSED))
        assertEquals(listOf(activeVpn), filterAutomationRules(rules, RuleFilterCategory.VPN_ONLY))
        assertEquals(listOf(pausedRestore), filterAutomationRules(rules, RuleFilterCategory.AUTO_RESTORE))

        val sLog = ExecutionLogEntity(id = 1L, workflowName = "A", actionType = "Run", status = ExecutionStatus.SUCCESS.name, detailMessage = "ok")
        val rLog = ExecutionLogEntity(id = 2L, workflowName = "A", actionType = "Rev", status = ExecutionStatus.RESTORED.name, detailMessage = "rev")
        val fLog = ExecutionLogEntity(id = 3L, workflowName = "B", actionType = "Run", status = ExecutionStatus.FAILED.name, detailMessage = "err")
        val logs = listOf(sLog, rLog, fLog)

        assertEquals(3, filterExecutionLogs(logs, LogFilterCategory.ALL).size)
        assertEquals(listOf(sLog), filterExecutionLogs(logs, LogFilterCategory.SUCCESS))
        assertEquals(listOf(rLog), filterExecutionLogs(logs, LogFilterCategory.RESTORED))
        assertEquals(listOf(fLog), filterExecutionLogs(logs, LogFilterCategory.FAILED))
    }
}
