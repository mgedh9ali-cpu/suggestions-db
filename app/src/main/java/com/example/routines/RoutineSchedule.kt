package com.example.routines

import java.util.Calendar
import java.util.TimeZone

/** Pure date math for time triggers and time-based conditions, so it can be tested on a plain JVM. */
object RoutineSchedule {

    /**
     * The first moment strictly after [after] at which [trigger] fires, or null when [trigger.days]
     * holds only invalid values. An empty day set means every day.
     */
    fun nextOccurrence(
        trigger: RoutineTrigger.TimeOfDay,
        after: Long,
        zone: TimeZone = TimeZone.getDefault()
    ): Long? {
        val cal = Calendar.getInstance(zone).apply { timeInMillis = after }
        // Looks up to 8 days ahead so that a weekly trigger is always found, even right after it fired.
        for (offset in 0..8) {
            val day = (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, trigger.hour)
                set(Calendar.MINUTE, trigger.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (day.timeInMillis <= after) continue
            if (trigger.days.isEmpty() || day.get(Calendar.DAY_OF_WEEK) in trigger.days) {
                return day.timeInMillis
            }
        }
        return null
    }

    /** The latest moment at or before [before] at which [trigger] fired, or null if none in 8 days. */
    fun previousOccurrence(
        trigger: RoutineTrigger.TimeOfDay,
        before: Long,
        zone: TimeZone = TimeZone.getDefault()
    ): Long? {
        val cal = Calendar.getInstance(zone).apply { timeInMillis = before }
        for (offset in 0..8) {
            val day = (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -offset)
                set(Calendar.HOUR_OF_DAY, trigger.hour)
                set(Calendar.MINUTE, trigger.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (day.timeInMillis > before) continue
            if (trigger.days.isEmpty() || day.get(Calendar.DAY_OF_WEEK) in trigger.days) {
                return day.timeInMillis
            }
        }
        return null
    }

    /** Earliest next time among all time triggers of [routines] that are enabled. */
    fun nextWakeUp(routines: List<Routine>, after: Long, zone: TimeZone = TimeZone.getDefault()): Long? =
        routines.asSequence()
            .filter { it.enabled }
            .flatMap { it.triggers.asSequence() }
            .filterIsInstance<RoutineTrigger.TimeOfDay>()
            .mapNotNull { nextOccurrence(it, after, zone) }
            .minOrNull()

    /**
     * Time triggers of [routine] that were due since the routine last ran, allowing [graceMs] for
     * alarms the system delivered late (battery optimization can delay them by several minutes).
     */
    fun dueOccurrence(
        routine: Routine,
        now: Long,
        graceMs: Long = 15L * 60 * 1000,
        zone: TimeZone = TimeZone.getDefault()
    ): Long? = routine.triggers
        .filterIsInstance<RoutineTrigger.TimeOfDay>()
        .mapNotNull { previousOccurrence(it, now, zone) }
        .filter { it > routine.lastRunAt && now - it <= graceMs }
        .maxOrNull()

    /** Snapshot of the phone state needed to judge conditions. */
    data class Context(
        val now: Long,
        val batteryPercent: Int,
        val charging: Boolean,
        val wifiSsid: String?,
        val zone: TimeZone = TimeZone.getDefault()
    )

    fun conditionHolds(condition: RoutineCondition, ctx: Context): Boolean = when (condition) {
        is RoutineCondition.TimeBetween -> {
            val cal = Calendar.getInstance(ctx.zone).apply { timeInMillis = ctx.now }
            val minutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            val start = condition.startMinutes
            val end = condition.endMinutes
            when {
                start == end -> true
                start < end -> minutes in start until end
                else -> minutes >= start || minutes < end // crosses midnight
            }
        }
        is RoutineCondition.DaysOfWeek -> {
            val cal = Calendar.getInstance(ctx.zone).apply { timeInMillis = ctx.now }
            condition.days.isEmpty() || cal.get(Calendar.DAY_OF_WEEK) in condition.days
        }
        is RoutineCondition.BatteryAbove -> ctx.batteryPercent > condition.percent
        is RoutineCondition.BatteryBelow -> ctx.batteryPercent < condition.percent
        RoutineCondition.Charging -> ctx.charging
        RoutineCondition.NotCharging -> !ctx.charging
        is RoutineCondition.OnWifi -> namesMatch(condition.ssid, ctx.wifiSsid)
    }

    fun allConditionsHold(conditions: List<RoutineCondition>, ctx: Context): Boolean =
        conditions.all { conditionHolds(it, ctx) }
}
