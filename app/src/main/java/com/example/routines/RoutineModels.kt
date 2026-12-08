package com.example.routines

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * A routine combines what Apple Shortcuts calls an automation (a trigger, then a list of steps)
 * with what Samsung calls a mode (conditions that must hold, and settings that are restored
 * when the situation ends).
 */
data class Routine(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val iconKey: String = "bolt",
    val enabled: Boolean = true,
    /** Any one of these starts the routine. */
    val triggers: List<RoutineTrigger> = listOf(RoutineTrigger.Manual),
    /** All of these must be true at that moment, otherwise the routine is skipped. */
    val conditions: List<RoutineCondition> = emptyList(),
    val actions: List<RoutineAction> = emptyList(),
    /** Samsung-style mode: put brightness, volume, DND and similar back when the trigger ends. */
    val revertWhenEnds: Boolean = false,
    val runCount: Int = 0,
    val lastRunAt: Long = 0L
) {
    val hasTimeTrigger: Boolean get() = triggers.any { it is RoutineTrigger.TimeOfDay }
    val canRevert: Boolean get() = revertWhenEnds && triggers.any { it.endKey() != null }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("icon", iconKey)
        put("enabled", enabled)
        put("revert", revertWhenEnds)
        put("runCount", runCount)
        put("lastRunAt", lastRunAt)
        put("triggers", JSONArray(triggers.map { it.toJson() }))
        put("conditions", JSONArray(conditions.map { it.toJson() }))
        put("actions", JSONArray(actions.map { it.toJson() }))
    }

    companion object {
        fun fromJson(o: JSONObject): Routine? {
            val id = o.optString("id").ifBlank { return null }
            return Routine(
                id = id,
                name = o.optString("name", ""),
                iconKey = o.optString("icon", "bolt"),
                enabled = o.optBoolean("enabled", true),
                revertWhenEnds = o.optBoolean("revert", false),
                runCount = o.optInt("runCount", 0),
                lastRunAt = o.optLong("lastRunAt", 0L),
                triggers = o.optJSONArray("triggers").mapObjects(RoutineTrigger::fromJson),
                conditions = o.optJSONArray("conditions").mapObjects(RoutineCondition::fromJson),
                actions = o.optJSONArray("actions").mapObjects(RoutineAction::fromJson)
            )
        }
    }
}

private fun <T> JSONArray?.mapObjects(parse: (JSONObject) -> T?): List<T> {
    if (this == null) return emptyList()
    val out = ArrayList<T>(length())
    for (i in 0 until length()) {
        val item = optJSONObject(i) ?: continue
        parse(item)?.let { out += it }
    }
    return out
}

private fun JSONObject.stringOrNull(key: String): String? =
    if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null

private fun daysToJson(days: Set<Int>): JSONArray = JSONArray(days.sorted())

private fun JSONObject.days(key: String): Set<Int> {
    val arr = optJSONArray(key) ?: return emptySet()
    return (0 until arr.length()).map { arr.optInt(it) }.filter { it in 1..7 }.toSet()
}

// ------------------------------------------------------------------------------------ triggers

sealed class RoutineTrigger {
    /** [days] uses java.util.Calendar numbers (SUNDAY = 1 ... SATURDAY = 7); empty means every day. */
    data class TimeOfDay(val hour: Int, val minute: Int, val days: Set<Int> = emptySet()) : RoutineTrigger()
    data class AppOpened(val packageName: String) : RoutineTrigger()
    data class AppClosed(val packageName: String) : RoutineTrigger()
    /** A null name means any Wi-Fi network. */
    data class WifiConnected(val ssid: String? = null) : RoutineTrigger()
    data class WifiDisconnected(val ssid: String? = null) : RoutineTrigger()
    object ChargerConnected : RoutineTrigger()
    object ChargerDisconnected : RoutineTrigger()
    data class BatteryBelow(val percent: Int) : RoutineTrigger()
    data class BluetoothConnected(val deviceName: String? = null) : RoutineTrigger()
    data class BluetoothDisconnected(val deviceName: String? = null) : RoutineTrigger()
    object HeadphonesConnected : RoutineTrigger()
    object HeadphonesDisconnected : RoutineTrigger()
    object ScreenUnlocked : RoutineTrigger()
    object AirplaneOn : RoutineTrigger()
    object AirplaneOff : RoutineTrigger()
    object Shake : RoutineTrigger()
    /** Started by the user from the app, a launcher shortcut or a quick-settings tile. */
    object Manual : RoutineTrigger()

    val typeKey: String
        get() = when (this) {
            is TimeOfDay -> "time"
            is AppOpened -> "app_opened"
            is AppClosed -> "app_closed"
            is WifiConnected -> "wifi_connected"
            is WifiDisconnected -> "wifi_disconnected"
            ChargerConnected -> "charger_connected"
            ChargerDisconnected -> "charger_disconnected"
            is BatteryBelow -> "battery_below"
            is BluetoothConnected -> "bt_connected"
            is BluetoothDisconnected -> "bt_disconnected"
            HeadphonesConnected -> "headphones_connected"
            HeadphonesDisconnected -> "headphones_disconnected"
            ScreenUnlocked -> "screen_unlocked"
            AirplaneOn -> "airplane_on"
            AirplaneOff -> "airplane_off"
            Shake -> "shake"
            Manual -> "manual"
        }

    /**
     * The event that ends the situation this trigger describes, or null when it has no clear end.
     * Used by routines that restore settings when the situation is over.
     */
    fun endKey(): String? = when (this) {
        is AppOpened -> "app_closed"
        is WifiConnected -> "wifi_disconnected"
        ChargerConnected -> "charger_disconnected"
        is BluetoothConnected -> "bt_disconnected"
        HeadphonesConnected -> "headphones_disconnected"
        AirplaneOn -> "airplane_off"
        else -> null
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("type", typeKey)
        when (this@RoutineTrigger) {
            is TimeOfDay -> {
                put("hour", hour); put("minute", minute); put("days", daysToJson(days))
            }
            is AppOpened -> put("package", packageName)
            is AppClosed -> put("package", packageName)
            is WifiConnected -> ssid?.let { put("ssid", it) }
            is WifiDisconnected -> ssid?.let { put("ssid", it) }
            is BatteryBelow -> put("percent", percent)
            is BluetoothConnected -> deviceName?.let { put("device", it) }
            is BluetoothDisconnected -> deviceName?.let { put("device", it) }
            else -> Unit
        }
    }

    companion object {
        fun fromJson(o: JSONObject): RoutineTrigger? = when (o.optString("type")) {
            "time" -> TimeOfDay(
                hour = o.optInt("hour", 8).coerceIn(0, 23),
                minute = o.optInt("minute", 0).coerceIn(0, 59),
                days = o.days("days")
            )
            "app_opened" -> o.stringOrNull("package")?.let(::AppOpened)
            "app_closed" -> o.stringOrNull("package")?.let(::AppClosed)
            "wifi_connected" -> WifiConnected(o.stringOrNull("ssid"))
            "wifi_disconnected" -> WifiDisconnected(o.stringOrNull("ssid"))
            "charger_connected" -> ChargerConnected
            "charger_disconnected" -> ChargerDisconnected
            "battery_below" -> BatteryBelow(o.optInt("percent", 20).coerceIn(1, 99))
            "bt_connected" -> BluetoothConnected(o.stringOrNull("device"))
            "bt_disconnected" -> BluetoothDisconnected(o.stringOrNull("device"))
            "headphones_connected" -> HeadphonesConnected
            "headphones_disconnected" -> HeadphonesDisconnected
            "screen_unlocked" -> ScreenUnlocked
            "airplane_on" -> AirplaneOn
            "airplane_off" -> AirplaneOff
            "shake" -> Shake
            "manual" -> Manual
            else -> null
        }
    }
}

// ---------------------------------------------------------------------------------- conditions

sealed class RoutineCondition {
    /** Minutes after midnight. The range may cross midnight, for example 22:00 to 06:00. */
    data class TimeBetween(val startMinutes: Int, val endMinutes: Int) : RoutineCondition()
    data class DaysOfWeek(val days: Set<Int>) : RoutineCondition()
    data class BatteryAbove(val percent: Int) : RoutineCondition()
    data class BatteryBelow(val percent: Int) : RoutineCondition()
    object Charging : RoutineCondition()
    object NotCharging : RoutineCondition()
    data class OnWifi(val ssid: String) : RoutineCondition()

    val typeKey: String
        get() = when (this) {
            is TimeBetween -> "time_between"
            is DaysOfWeek -> "days"
            is BatteryAbove -> "battery_above"
            is BatteryBelow -> "battery_below"
            Charging -> "charging"
            NotCharging -> "not_charging"
            is OnWifi -> "on_wifi"
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("type", typeKey)
        when (this@RoutineCondition) {
            is TimeBetween -> { put("start", startMinutes); put("end", endMinutes) }
            is DaysOfWeek -> put("days", daysToJson(days))
            is BatteryAbove -> put("percent", percent)
            is BatteryBelow -> put("percent", percent)
            is OnWifi -> put("ssid", ssid)
            else -> Unit
        }
    }

    companion object {
        fun fromJson(o: JSONObject): RoutineCondition? = when (o.optString("type")) {
            "time_between" -> TimeBetween(
                o.optInt("start", 0).coerceIn(0, 1439),
                o.optInt("end", 0).coerceIn(0, 1439)
            )
            "days" -> DaysOfWeek(o.days("days"))
            "battery_above" -> BatteryAbove(o.optInt("percent", 50).coerceIn(0, 100))
            "battery_below" -> BatteryBelow(o.optInt("percent", 50).coerceIn(0, 100))
            "charging" -> Charging
            "not_charging" -> NotCharging
            "on_wifi" -> o.stringOrNull("ssid")?.let(::OnWifi)
            else -> null
        }
    }
}

// -------------------------------------------------------------------------------------- actions

sealed class RoutineAction {
    /** 1..100 sets a level; 0 switches adaptive brightness on. */
    data class SetBrightness(val percent: Int) : RoutineAction()
    data class SetMediaVolume(val percent: Int) : RoutineAction()
    data class SetRingVolume(val percent: Int) : RoutineAction()
    /** Uses AudioManager constants: 0 silent, 1 vibrate, 2 normal. */
    data class SetRingerMode(val mode: Int) : RoutineAction()
    data class SetDnd(val on: Boolean) : RoutineAction()
    /** 0 off, 1 on, 2 toggle. */
    data class Flashlight(val mode: Int) : RoutineAction()
    data class OpenApp(val packageName: String) : RoutineAction()
    data class OpenUrl(val url: String) : RoutineAction()
    data class ShowNotification(val title: String, val text: String) : RoutineAction()
    data class Speak(val text: String) : RoutineAction()
    data class Vibrate(val millis: Int) : RoutineAction()
    data class Wait(val seconds: Int) : RoutineAction()
    data class SetScreenTimeout(val seconds: Int) : RoutineAction()
    /** Needs a one-time ADB grant; without it the system battery saver screen opens instead. */
    data class BatterySaver(val on: Boolean) : RoutineAction()
    /** One of [PANEL_WIFI], [PANEL_BLUETOOTH], [PANEL_NFC], [PANEL_AIRPLANE], [PANEL_LOCATION]. */
    data class OpenSystemPanel(val panel: String) : RoutineAction()
    data class RunVpnRule(val ruleName: String, val connect: Boolean) : RoutineAction()
    object FreeMemory : RoutineAction()
    object ClearOwnCache : RoutineAction()
    object SecurityScan : RoutineAction()
    data class RunRoutine(val routineId: String) : RoutineAction()

    val typeKey: String
        get() = when (this) {
            is SetBrightness -> "brightness"
            is SetMediaVolume -> "media_volume"
            is SetRingVolume -> "ring_volume"
            is SetRingerMode -> "ringer_mode"
            is SetDnd -> "dnd"
            is Flashlight -> "flashlight"
            is OpenApp -> "open_app"
            is OpenUrl -> "open_url"
            is ShowNotification -> "notify"
            is Speak -> "speak"
            is Vibrate -> "vibrate"
            is Wait -> "wait"
            is SetScreenTimeout -> "screen_timeout"
            is BatterySaver -> "battery_saver"
            is OpenSystemPanel -> "panel"
            is RunVpnRule -> "vpn_rule"
            FreeMemory -> "free_memory"
            ClearOwnCache -> "clear_cache"
            SecurityScan -> "security_scan"
            is RunRoutine -> "run_routine"
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("type", typeKey)
        when (this@RoutineAction) {
            is SetBrightness -> put("value", percent)
            is SetMediaVolume -> put("value", percent)
            is SetRingVolume -> put("value", percent)
            is SetRingerMode -> put("value", mode)
            is SetDnd -> put("on", on)
            is Flashlight -> put("value", mode)
            is OpenApp -> put("package", packageName)
            is OpenUrl -> put("url", url)
            is ShowNotification -> { put("title", title); put("text", text) }
            is Speak -> put("text", text)
            is Vibrate -> put("value", millis)
            is Wait -> put("value", seconds)
            is SetScreenTimeout -> put("value", seconds)
            is BatterySaver -> put("on", on)
            is OpenSystemPanel -> put("panel", panel)
            is RunVpnRule -> { put("rule", ruleName); put("connect", connect) }
            is RunRoutine -> put("routine", routineId)
            FreeMemory, ClearOwnCache, SecurityScan -> Unit
        }
    }

    companion object {
        const val PANEL_WIFI = "wifi"
        const val PANEL_BLUETOOTH = "bluetooth"
        const val PANEL_NFC = "nfc"
        const val PANEL_AIRPLANE = "airplane"
        const val PANEL_LOCATION = "location"
        val PANELS = listOf(PANEL_WIFI, PANEL_BLUETOOTH, PANEL_NFC, PANEL_AIRPLANE, PANEL_LOCATION)

        const val MAX_WAIT_SECONDS = 600

        fun fromJson(o: JSONObject): RoutineAction? = when (o.optString("type")) {
            "brightness" -> SetBrightness(o.optInt("value", 50).coerceIn(0, 100))
            "media_volume" -> SetMediaVolume(o.optInt("value", 50).coerceIn(0, 100))
            "ring_volume" -> SetRingVolume(o.optInt("value", 50).coerceIn(0, 100))
            "ringer_mode" -> SetRingerMode(o.optInt("value", 2).coerceIn(0, 2))
            "dnd" -> SetDnd(o.optBoolean("on", true))
            "flashlight" -> Flashlight(o.optInt("value", 2).coerceIn(0, 2))
            "open_app" -> o.stringOrNull("package")?.let(::OpenApp)
            "open_url" -> o.stringOrNull("url")?.let(::OpenUrl)
            "notify" -> ShowNotification(o.optString("title", ""), o.optString("text", ""))
            "speak" -> o.stringOrNull("text")?.let(::Speak)
            "vibrate" -> Vibrate(o.optInt("value", 300).coerceIn(10, 5000))
            "wait" -> Wait(o.optInt("value", 5).coerceIn(1, MAX_WAIT_SECONDS))
            "screen_timeout" -> SetScreenTimeout(o.optInt("value", 30).coerceIn(5, 1800))
            "battery_saver" -> BatterySaver(o.optBoolean("on", true))
            "panel" -> o.stringOrNull("panel")?.takeIf { it in PANELS }?.let(::OpenSystemPanel)
            "vpn_rule" -> o.stringOrNull("rule")?.let { RunVpnRule(it, o.optBoolean("connect", true)) }
            "free_memory" -> FreeMemory
            "clear_cache" -> ClearOwnCache
            "security_scan" -> SecurityScan
            "run_routine" -> o.stringOrNull("routine")?.let(::RunRoutine)
            else -> null
        }
    }
}

// --------------------------------------------------------------------------------------- events

/** Something that happened on the phone. A routine starts when an event matches one of its triggers. */
sealed class RoutineEvent {
    data class AppOpened(val packageName: String) : RoutineEvent()
    data class AppClosed(val packageName: String) : RoutineEvent()
    data class WifiConnected(val ssid: String?) : RoutineEvent()
    data class WifiDisconnected(val ssid: String?) : RoutineEvent()
    object ChargerConnected : RoutineEvent()
    object ChargerDisconnected : RoutineEvent()
    data class BatteryLevel(val percent: Int, val previousPercent: Int) : RoutineEvent()
    data class BluetoothConnected(val deviceName: String?) : RoutineEvent()
    data class BluetoothDisconnected(val deviceName: String?) : RoutineEvent()
    object HeadphonesConnected : RoutineEvent()
    object HeadphonesDisconnected : RoutineEvent()
    object ScreenUnlocked : RoutineEvent()
    object AirplaneOn : RoutineEvent()
    object AirplaneOff : RoutineEvent()
    object Shake : RoutineEvent()

    /** Matches [RoutineTrigger.endKey]. */
    val key: String
        get() = when (this) {
            is AppOpened -> "app_opened"
            is AppClosed -> "app_closed"
            is WifiConnected -> "wifi_connected"
            is WifiDisconnected -> "wifi_disconnected"
            ChargerConnected -> "charger_connected"
            ChargerDisconnected -> "charger_disconnected"
            is BatteryLevel -> "battery_level"
            is BluetoothConnected -> "bt_connected"
            is BluetoothDisconnected -> "bt_disconnected"
            HeadphonesConnected -> "headphones_connected"
            HeadphonesDisconnected -> "headphones_disconnected"
            ScreenUnlocked -> "screen_unlocked"
            AirplaneOn -> "airplane_on"
            AirplaneOff -> "airplane_off"
            Shake -> "shake"
        }
}

/** True when [event] is what [trigger] is waiting for. */
fun RoutineTrigger.matches(event: RoutineEvent): Boolean = when (this) {
    is RoutineTrigger.AppOpened -> event is RoutineEvent.AppOpened && event.packageName == packageName
    is RoutineTrigger.AppClosed -> event is RoutineEvent.AppClosed && event.packageName == packageName
    is RoutineTrigger.WifiConnected ->
        event is RoutineEvent.WifiConnected && namesMatch(ssid, event.ssid)
    is RoutineTrigger.WifiDisconnected ->
        event is RoutineEvent.WifiDisconnected && namesMatch(ssid, event.ssid)
    RoutineTrigger.ChargerConnected -> event is RoutineEvent.ChargerConnected
    RoutineTrigger.ChargerDisconnected -> event is RoutineEvent.ChargerDisconnected
    // Fires once when the level crosses the threshold, not on every percent below it.
    is RoutineTrigger.BatteryBelow ->
        event is RoutineEvent.BatteryLevel && event.percent <= percent && event.previousPercent > percent
    is RoutineTrigger.BluetoothConnected ->
        event is RoutineEvent.BluetoothConnected && namesMatch(deviceName, event.deviceName)
    is RoutineTrigger.BluetoothDisconnected ->
        event is RoutineEvent.BluetoothDisconnected && namesMatch(deviceName, event.deviceName)
    RoutineTrigger.HeadphonesConnected -> event is RoutineEvent.HeadphonesConnected
    RoutineTrigger.HeadphonesDisconnected -> event is RoutineEvent.HeadphonesDisconnected
    RoutineTrigger.ScreenUnlocked -> event is RoutineEvent.ScreenUnlocked
    RoutineTrigger.AirplaneOn -> event is RoutineEvent.AirplaneOn
    RoutineTrigger.AirplaneOff -> event is RoutineEvent.AirplaneOff
    RoutineTrigger.Shake -> event is RoutineEvent.Shake
    is RoutineTrigger.TimeOfDay, RoutineTrigger.Manual -> false
}

/** True when [event] ends the situation that [trigger] started, so settings can be restored. */
fun RoutineTrigger.isEndedBy(event: RoutineEvent): Boolean = when (this) {
    is RoutineTrigger.AppOpened ->
        event is RoutineEvent.AppClosed && event.packageName == packageName
    is RoutineTrigger.WifiConnected ->
        event is RoutineEvent.WifiDisconnected && namesMatch(ssid, event.ssid)
    RoutineTrigger.ChargerConnected -> event is RoutineEvent.ChargerDisconnected
    is RoutineTrigger.BluetoothConnected ->
        event is RoutineEvent.BluetoothDisconnected && namesMatch(deviceName, event.deviceName)
    RoutineTrigger.HeadphonesConnected -> event is RoutineEvent.HeadphonesDisconnected
    RoutineTrigger.AirplaneOn -> event is RoutineEvent.AirplaneOff
    else -> false
}

/** A wanted name of null means "any"; names compare ignoring case and surrounding quotes. */
internal fun namesMatch(wanted: String?, actual: String?): Boolean {
    if (wanted == null) return true
    if (actual == null) return false
    fun clean(s: String) = s.trim().trim('"').lowercase()
    return clean(wanted) == clean(actual)
}
