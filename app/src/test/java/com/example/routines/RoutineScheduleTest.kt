package com.example.routines

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RoutineScheduleTest {
    private val utc = TimeZone.getTimeZone("UTC")

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
        Calendar.getInstance(utc).apply { clear(); set(y, mo - 1, d, h, mi, 0) }.timeInMillis

    private val wed2200 = at(2026, 12, 2, 22, 0)
    private val daily2300 = RoutineTrigger.TimeOfDay(23, 0)

    @Test
    fun nextOccurrence_isStrictlyAfterTheGivenMoment() {
        assertEquals(at(2026, 12, 2, 23, 0), RoutineSchedule.nextOccurrence(daily2300, wed2200, utc))
        assertEquals(at(2026, 12, 3, 23, 0), RoutineSchedule.nextOccurrence(daily2300, at(2026, 12, 2, 23, 0), utc))
    }

    @Test
    fun weeklyTrigger_findsTheRightWeekday() {
        val mondays = RoutineTrigger.TimeOfDay(8, 0, setOf(Calendar.MONDAY))
        assertEquals(at(2026, 12, 7, 8, 0), RoutineSchedule.nextOccurrence(mondays, wed2200, utc))
    }

    @Test
    fun lateAlarms_areToleratedButVeryLateOnesAreSkipped() {
        val routine = Routine(id = "a", name = "n", triggers = listOf(daily2300))
        assertEquals(at(2026, 12, 2, 23, 0), RoutineSchedule.dueOccurrence(routine, at(2026, 12, 2, 23, 3), zone = utc))
        assertNull(RoutineSchedule.dueOccurrence(routine, at(2026, 12, 2, 23, 40), zone = utc))
    }

    @Test
    fun aRoutineThatAlreadyRan_isNotRunTwiceForTheSameOccurrence() {
        val ran = Routine(id = "a", name = "n", triggers = listOf(daily2300), lastRunAt = at(2026, 12, 2, 23, 0))
        assertNull(RoutineSchedule.dueOccurrence(ran, at(2026, 12, 2, 23, 3), zone = utc))
    }

    @Test
    fun nextWakeUp_picksTheEarliestEnabledRoutine() {
        val a = Routine(id = "a", name = "a", triggers = listOf(daily2300))
        val b = Routine(id = "b", name = "b", triggers = listOf(RoutineTrigger.TimeOfDay(22, 30)))
        val off = Routine(id = "c", name = "c", enabled = false, triggers = listOf(RoutineTrigger.TimeOfDay(22, 10)))
        assertEquals(at(2026, 12, 2, 22, 30), RoutineSchedule.nextWakeUp(listOf(a, b, off), wed2200, utc))
    }

    @Test
    fun aDaylightSavingGap_stillGivesARealMoment() {
        val berlin = TimeZone.getTimeZone("Europe/Berlin")
        val before = Calendar.getInstance(berlin).apply { clear(); set(2026, 2, 28, 12, 0, 0) }.timeInMillis
        assertNotNull(RoutineSchedule.nextOccurrence(RoutineTrigger.TimeOfDay(2, 30), before, berlin))
    }

    private fun ctx(h: Int, mi: Int, battery: Int = 50, charging: Boolean = false, ssid: String? = null) =
        RoutineSchedule.Context(at(2026, 12, 2, h, mi), battery, charging, ssid, utc)

    @Test
    fun timeRange_canCrossMidnight() {
        val night = RoutineCondition.TimeBetween(22 * 60, 6 * 60)
        assertTrue(RoutineSchedule.conditionHolds(night, ctx(23, 0)))
        assertTrue(RoutineSchedule.conditionHolds(night, ctx(5, 59)))
        assertFalse(RoutineSchedule.conditionHolds(night, ctx(6, 0)))
        assertFalse(RoutineSchedule.conditionHolds(night, ctx(12, 0)))
    }

    @Test
    fun otherConditions_behaveAsDescribed() {
        assertTrue(RoutineSchedule.conditionHolds(RoutineCondition.DaysOfWeek(setOf(Calendar.WEDNESDAY)), ctx(1, 0)))
        assertFalse(RoutineSchedule.conditionHolds(RoutineCondition.DaysOfWeek(setOf(Calendar.MONDAY)), ctx(1, 0)))
        assertTrue(RoutineSchedule.conditionHolds(RoutineCondition.OnWifi("home"), ctx(1, 0, ssid = "\"Home\"")))
        assertFalse(RoutineSchedule.conditionHolds(RoutineCondition.OnWifi("Home"), ctx(1, 0, ssid = null)))
        assertTrue(RoutineSchedule.allConditionsHold(listOf(RoutineCondition.Charging, RoutineCondition.BatteryAbove(40)), ctx(1, 0, 50, true)))
        assertFalse(RoutineSchedule.allConditionsHold(listOf(RoutineCondition.Charging, RoutineCondition.BatteryAbove(60)), ctx(1, 0, 50, true)))
    }
}
