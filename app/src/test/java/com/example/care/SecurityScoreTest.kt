package com.example.care

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityScoreTest {

    private fun device(severity: Severity, id: String = "device.x") =
        SecurityFinding(id, FindingCategory.DEVICE, severity)

    private fun app(pkg: String, severity: Severity, id: String = "app.risky_combination") =
        SecurityFinding(id, FindingCategory.APP, severity, packageName = pkg)

    @Test
    fun noFindings_isPerfect() {
        assertEquals(100, SecurityScanner.computeScore(emptyList()))
    }

    @Test
    fun missingScreenLock_costsEighteenPoints() {
        assertEquals(82, SecurityScanner.computeScore(listOf(device(Severity.CRITICAL))))
    }

    @Test
    fun deviceProblems_areCappedSoTheScoreStaysMeaningful() {
        val many = List(10) { device(Severity.CRITICAL, "device.$it") }
        assertEquals(45, SecurityScanner.computeScore(many))
    }

    @Test
    fun manyNoisyApps_cannotDropTheScoreBelowTheAppCap() {
        val noisy = (1..40).map { app("pkg$it", Severity.HIGH) }
        assertEquals(55, SecurityScanner.computeScore(noisy))
    }

    @Test
    fun severalFindingsForOneApp_countTheWorstFullyAndTheRestAQuarter() {
        val findings = listOf(
            app("a", Severity.HIGH),
            app("a", Severity.MEDIUM, "access.notification_listener"),
            app("a", Severity.MEDIUM, "app.debuggable")
        )
        // 9 + (5 + 5) * 0.25 = 11.5 -> 88.5 -> 88
        assertEquals(88, SecurityScanner.computeScore(findings))
    }

    @Test
    fun grades_followTheThresholds() {
        assertEquals(SecurityGrade.EXCELLENT, SecurityScanner.gradeOf(85))
        assertEquals(SecurityGrade.GOOD, SecurityScanner.gradeOf(84))
        assertEquals(SecurityGrade.GOOD, SecurityScanner.gradeOf(70))
        assertEquals(SecurityGrade.FAIR, SecurityScanner.gradeOf(50))
        assertEquals(SecurityGrade.POOR, SecurityScanner.gradeOf(49))
    }

    @Test
    fun trustedInstallers_includeTheStoresARedmiPhoneUses() {
        assertTrue("com.android.vending" in SecurityScanner.TRUSTED_INSTALLERS)
        assertTrue("com.xiaomi.mipicks" in SecurityScanner.TRUSTED_INSTALLERS)
        // The package installer UIs mean "installed from a file", so they must not count as stores.
        assertTrue("com.google.android.packageinstaller" !in SecurityScanner.TRUSTED_INSTALLERS)
        assertTrue("com.miui.packageinstaller" !in SecurityScanner.TRUSTED_INSTALLERS)
    }
}
