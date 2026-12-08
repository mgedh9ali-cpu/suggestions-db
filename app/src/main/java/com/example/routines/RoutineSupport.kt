package com.example.routines

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import kotlin.math.sqrt

/**
 * Everything the routines engine needs from the rest of the app. Keeping it an interface means the
 * engine knows nothing about the VPN rules database, and can be tested on its own.
 */
interface RoutineHost {
    /** False while the user has paused the Automation Engine (the master switch or panic mode). */
    suspend fun isEngineEnabled(): Boolean

    /** Runs an existing VPN rule and returns a short human-readable result. */
    suspend fun runVpnRule(ruleName: String, connect: Boolean): String

    /** Apps that must never be stopped by "Free memory", such as the VPN apps used by rules. */
    suspend fun protectedPackages(): Set<String>

    /** [mode]: 0 off, 1 on, 2 toggle. Returns false when the torch is unavailable. */
    fun setFlashlight(mode: Int): Boolean

    fun log(message: String)
}

/** Reads the small bits of phone state that conditions and triggers depend on. */
object DeviceState {

    data class Battery(val percent: Int, val charging: Boolean)

    fun battery(context: Context): Battery {
        val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        return Battery(percent, charging)
    }

    /**
     * Name of the connected Wi-Fi network, or null when not on Wi-Fi or when Android hides it.
     * Android only reveals the name to apps that hold the location permission.
     */
    @Suppress("DEPRECATION")
    fun wifiSsid(context: Context): String? {
        return try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val raw = wifi?.connectionInfo?.ssid ?: return null
            val clean = raw.trim().trim('"')
            if (clean.isEmpty() || clean == WifiManager.UNKNOWN_SSID || clean == "<unknown ssid>") null else clean
        } catch (e: SecurityException) {
            null
        }
    }
}

/**
 * Turns phone movement into a "shake" gesture. The math is separate from the sensor so it can be
 * tested: feed it the acceleration magnitude in g and the time, and it says when a shake happened.
 */
class ShakeGesture(
    private val thresholdG: Float = 2.7f,
    private val windowMs: Long = 900L,
    private val cooldownMs: Long = 1_500L,
    private val requiredJolts: Int = 3
) {
    private var firstJoltAt = 0L
    private var lastJoltAt = 0L
    private var jolts = 0
    private var lastShakeAt = Long.MIN_VALUE / 2

    /** Returns true exactly once per shake. */
    fun onAcceleration(x: Float, y: Float, z: Float, now: Long): Boolean {
        val g = sqrt(x * x + y * y + z * z) / GRAVITY
        if (g < thresholdG) return false
        if (now - lastShakeAt < cooldownMs) return false
        // Ignore the same jolt being reported by several consecutive sensor samples.
        if (now - lastJoltAt < MIN_JOLT_GAP_MS) return false
        lastJoltAt = now

        if (jolts == 0 || now - firstJoltAt > windowMs) {
            jolts = 1
            firstJoltAt = now
            return false
        }
        jolts++
        if (jolts >= requiredJolts) {
            jolts = 0
            lastShakeAt = now
            return true
        }
        return false
    }

    private companion object {
        const val GRAVITY = 9.80665f
        const val MIN_JOLT_GAP_MS = 80L
    }
}

/** Sets one system alarm for the next time-of-day trigger, and re-arms it after every change. */
object RoutineAlarms {
    const val ACTION_ALARM = "com.example.routines.ALARM"
    private const val REQUEST_CODE = 7301

    fun reschedule(context: Context, routines: List<Routine>) {
        val app = context.applicationContext
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = pendingIntent(app)
        val next = RoutineSchedule.nextWakeUp(routines, System.currentTimeMillis())
        if (next == null) {
            alarmManager.cancel(pending)
            return
        }
        try {
            val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (exactAllowed) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
            } else {
                // Without the exact-alarm permission the system may delay this by several minutes.
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
            }
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        }
    }

    fun cancel(context: Context) {
        val app = context.applicationContext
        (app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.cancel(pendingIntent(app))
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, RoutineAlarmReceiver::class.java).setAction(ACTION_ALARM)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class RoutineAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != RoutineAlarms.ACTION_ALARM) return
        val pending = goAsync()
        RoutineEngine.onAlarm(context) { pending.finish() }
    }
}

/** Re-arms alarms and restarts the trigger service after a reboot, an update or a clock change. */
class RoutineBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED -> RoutineEngine.onSystemRestart(context)
        }
    }
}
