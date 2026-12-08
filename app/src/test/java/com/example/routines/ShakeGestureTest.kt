package com.example.routines

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ShakeGestureTest {
    private val g = 9.80665f

    @Test
    fun gravityAlone_isNotAShake() {
        assertFalse(ShakeGesture().onAcceleration(0f, 0f, g, 1000L))
    }

    @Test
    fun threeJoltsInTheWindow_makeExactlyOneShake_andCooldownBlocksTheNext() {
        val s = ShakeGesture()
        var t = 1000L
        var fired = 0
        repeat(3) { t += 200; if (s.onAcceleration(3.5f * g, 0f, 0f, t)) fired++ }
        assertEquals(1, fired)
        repeat(3) { t += 200; if (s.onAcceleration(3.5f * g, 0f, 0f, t)) fired++ }
        assertEquals(1, fired)
    }

    @Test
    fun oneBumpReportedByManySamples_isNotAShake() {
        val s = ShakeGesture()
        var t = 1000L
        var fired = 0
        repeat(10) { t += 10; if (s.onAcceleration(4f * g, 0f, 0f, t)) fired++ }
        assertEquals(0, fired)
    }

    @Test
    fun slowJolts_likeWalking_doNotTrigger() {
        val s = ShakeGesture()
        var t = 1000L
        var fired = 0
        repeat(6) { t += 1500; if (s.onAcceleration(4f * g, 0f, 0f, t)) fired++ }
        assertEquals(0, fired)
    }
}
