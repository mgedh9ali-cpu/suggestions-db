package com.example.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class MinuteTickerTest {

    @Test
    fun wakeUp_landsJustAfterTheNextMinuteStarts() {
        val tenPastNoon = 12L * 3_600_000 + 10 * 60_000
        // Exactly on the minute: wait a full minute (plus the margin), not zero.
        assertEquals(60_250L, MinuteTicker.millisUntilNextMinute(tenPastNoon))
        // 59.9 s into the minute: wait 100 ms + margin.
        assertEquals(350L, MinuteTicker.millisUntilNextMinute(tenPastNoon + 59_900))
        for (offset in 0 until 60_000 step 997) {
            val delay = MinuteTicker.millisUntilNextMinute(tenPastNoon + offset)
            assertEquals(250L, (tenPastNoon + offset + delay) % 60_000)
            assertTrue(delay in 251L..60_250L)
        }
    }

    @Test
    fun theSameClockTimeOnTwoDays_isTwoDifferentKeys() {
        val utc = TimeZone.getTimeZone("UTC")
        fun at(day: Int) = Calendar.getInstance(utc).apply { clear(); set(2026, 11, day, 7, 0, 0) }
        // This is the regression: with an "hour:minute" key, day 2 looked like "already handled".
        assertNotEquals(MinuteTicker.minuteKey(at(2)), MinuteTicker.minuteKey(at(3)))
        assertEquals(MinuteTicker.minuteKey(at(2)), MinuteTicker.minuteKey(at(2)))
    }

    @Test
    fun theSameDayAcrossAYearBoundary_staysDistinct() {
        val utc = TimeZone.getTimeZone("UTC")
        val a = Calendar.getInstance(utc).apply { clear(); set(2026, 0, 1, 7, 0, 0) }
        val b = Calendar.getInstance(utc).apply { clear(); set(2027, 0, 1, 7, 0, 0) }
        assertNotEquals(MinuteTicker.minuteKey(a), MinuteTicker.minuteKey(b))
    }
}
