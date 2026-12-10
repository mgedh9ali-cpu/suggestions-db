package com.example.automation

import java.util.Calendar

/** Timing helpers for the once-a-minute scheduled-time check. Pure, so they can be unit tested. */
object MinuteTicker {
    private const val MINUTE_MS = 60_000L

    /** Small margin so the wake-up lands just after the minute changes, never just before it. */
    private const val SAFETY_MS = 250L

    /** How long to sleep so the next check happens right after the next minute starts. */
    fun millisUntilNextMinute(now: Long): Long = MINUTE_MS - (now % MINUTE_MS) + SAFETY_MS

    /**
     * Identifies one specific minute of one specific day. It must include the date: a key made only
     * of hour and minute is identical every day, which made a daily rule fire once and then never again.
     */
    fun minuteKey(cal: Calendar): String =
        "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)} " +
            "${cal.get(Calendar.HOUR_OF_DAY)}:${cal.get(Calendar.MINUTE)}"
}
