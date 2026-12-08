package com.example.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalCommandGuardTest {

    @Test
    fun newToken_is48RandomHexCharacters() {
        val a = ExternalCommandGuard.newToken()
        val b = ExternalCommandGuard.newToken()
        assertEquals(48, a.length)
        assertTrue(a.all { it in "0123456789abcdef" })
        assertNotEquals(a, b)
    }

    @Test
    fun constantTimeEquals_acceptsOnlyAnExactMatch() {
        val token = ExternalCommandGuard.newToken()
        assertTrue(ExternalCommandGuard.constantTimeEquals(token, token))
        assertFalse(ExternalCommandGuard.constantTimeEquals(token, ExternalCommandGuard.newToken()))
        assertFalse(ExternalCommandGuard.constantTimeEquals(token, token.dropLast(1)))
        assertFalse(ExternalCommandGuard.constantTimeEquals(token, ""))
    }

    @Test
    fun highImpact_coversAllRulesAndDeviceActions() {
        assertTrue(ExternalCommandGuard.isHighImpact("", "toggle"))
        assertTrue(ExternalCommandGuard.isHighImpact("all", "enable"))
        assertTrue(ExternalCommandGuard.isHighImpact("Work", "connect"))
        assertTrue(ExternalCommandGuard.isHighImpact("Work", "disconnect"))
        assertFalse(ExternalCommandGuard.isHighImpact("Work", "toggle"))
        assertFalse(ExternalCommandGuard.isHighImpact("Work", "enable"))
    }
}
