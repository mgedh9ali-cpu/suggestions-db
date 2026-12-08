package com.example.routines

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class RoutineModelsTest {

    private val everything = Routine(
        id = "r1", name = "نوم / Sleep", iconKey = "moon", revertWhenEnds = true, runCount = 3, lastRunAt = 99L,
        triggers = listOf(
            RoutineTrigger.TimeOfDay(23, 30, setOf(Calendar.MONDAY, Calendar.FRIDAY)),
            RoutineTrigger.AppOpened("org.telegram.messenger"), RoutineTrigger.AppClosed("a.b"),
            RoutineTrigger.WifiConnected("Home"), RoutineTrigger.WifiDisconnected(null),
            RoutineTrigger.ChargerConnected, RoutineTrigger.ChargerDisconnected, RoutineTrigger.BatteryBelow(20),
            RoutineTrigger.BluetoothConnected("Car"), RoutineTrigger.BluetoothDisconnected(null),
            RoutineTrigger.HeadphonesConnected, RoutineTrigger.HeadphonesDisconnected, RoutineTrigger.ScreenUnlocked,
            RoutineTrigger.AirplaneOn, RoutineTrigger.AirplaneOff, RoutineTrigger.Shake, RoutineTrigger.Manual
        ),
        conditions = listOf(
            RoutineCondition.TimeBetween(1320, 360), RoutineCondition.DaysOfWeek(setOf(2, 3)),
            RoutineCondition.BatteryAbove(30), RoutineCondition.BatteryBelow(80),
            RoutineCondition.Charging, RoutineCondition.NotCharging, RoutineCondition.OnWifi("Home")
        ),
        actions = listOf(
            RoutineAction.SetBrightness(10), RoutineAction.SetMediaVolume(30), RoutineAction.SetRingVolume(0),
            RoutineAction.SetRingerMode(1), RoutineAction.SetDnd(true), RoutineAction.Flashlight(2),
            RoutineAction.OpenApp("com.x"), RoutineAction.OpenUrl("https://example.com"),
            RoutineAction.ShowNotification("عنوان", "نص \"quoted\" \n line2"), RoutineAction.Speak("hi"),
            RoutineAction.Vibrate(300), RoutineAction.Wait(5), RoutineAction.SetScreenTimeout(15),
            RoutineAction.BatterySaver(true), RoutineAction.OpenSystemPanel(RoutineAction.PANEL_WIFI),
            RoutineAction.RunVpnRule("Work VPN", true), RoutineAction.FreeMemory, RoutineAction.ClearOwnCache,
            RoutineAction.SecurityScan, RoutineAction.RunRoutine("r2")
        )
    )

    @Test
    fun everyTriggerConditionAndAction_survivesAJsonRoundTrip() {
        val back = Routine.fromJson(JSONObject(everything.toJson().toString()))
        assertEquals(everything, back)
    }

    @Test
    fun brokenOrHostileJson_isCleanedInsteadOfCrashing() {
        val parsed = Routine.fromJson(
            JSONObject(
                """{"id":"x","name":"n","triggers":[{"type":"nope"},{"type":"app_opened"},{"type":"time","hour":99,"minute":-5}],
                   "actions":[{"type":"wait","value":999999},{"type":"panel","panel":"evil"},{"type":"vibrate","value":-1}]}"""
            )
        )!!
        assertEquals(listOf<RoutineTrigger>(RoutineTrigger.TimeOfDay(23, 0)), parsed.triggers)
        assertEquals(listOf<RoutineAction>(RoutineAction.Wait(600), RoutineAction.Vibrate(10)), parsed.actions)
        assertNull(Routine.fromJson(JSONObject("""{"name":"no id"}""")))
    }

    @Test
    fun batteryTrigger_firesOnceWhenCrossingTheThreshold() {
        val t = RoutineTrigger.BatteryBelow(20)
        assertTrue(t.matches(RoutineEvent.BatteryLevel(20, 21)))
        assertFalse(t.matches(RoutineEvent.BatteryLevel(19, 20)))
        assertFalse(t.matches(RoutineEvent.BatteryLevel(25, 26)))
    }

    @Test
    fun wifiTriggers_matchAnyNetworkOrASpecificOne() {
        assertTrue(RoutineTrigger.WifiConnected(null).matches(RoutineEvent.WifiConnected("Any")))
        assertFalse(RoutineTrigger.WifiConnected("Home").matches(RoutineEvent.WifiConnected("Cafe")))
        assertTrue(RoutineTrigger.WifiConnected("home").matches(RoutineEvent.WifiConnected("\"Home\"")))
    }

    @Test
    fun endEvents_pairUpWithTheirStartTriggers() {
        assertTrue(RoutineTrigger.ChargerConnected.isEndedBy(RoutineEvent.ChargerDisconnected))
        assertFalse(RoutineTrigger.ChargerConnected.isEndedBy(RoutineEvent.ChargerConnected))
        assertTrue(RoutineTrigger.AppOpened("a").isEndedBy(RoutineEvent.AppClosed("a")))
        assertFalse(RoutineTrigger.AppOpened("a").isEndedBy(RoutineEvent.AppClosed("b")))
    }

    @Test
    fun manualTriggers_neverMatchEvents_andRevertNeedsATriggerWithAnEnd() {
        assertFalse(RoutineTrigger.Manual.matches(RoutineEvent.Shake))
        assertTrue(RoutineTrigger.Shake.matches(RoutineEvent.Shake))
        assertFalse(Routine(name = "x", revertWhenEnds = true, triggers = listOf(RoutineTrigger.Shake)).canRevert)
        assertTrue(Routine(name = "x", revertWhenEnds = true, triggers = listOf(RoutineTrigger.ChargerConnected)).canRevert)
    }
}
