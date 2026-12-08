package com.example.routines

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Starts routines when something happens, checks their conditions, runs their steps one after
 * the other and, for routines that work like a mode, puts settings back when the situation ends.
 */
object RoutineEngine {
    private const val TAG = "RoutineEngine"
    private const val DEBOUNCE_MS = 2_000L
    private const val MAX_CHAIN_DEPTH = 3
    private const val MAX_STEPS = 50

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lastFiredAt = ConcurrentHashMap<String, Long>()

    @Volatile
    private var lastForegroundPackage: String? = null

    /** Set once by the application class; keeps this engine independent of the rules database. */
    @Volatile
    var hostProvider: ((Context) -> RoutineHost)? = null

    private fun host(context: Context): RoutineHost =
        hostProvider?.invoke(context.applicationContext)
            ?: error("RoutineEngine.hostProvider must be set in Application.onCreate")

    // ------------------------------------------------------------------------- entry points

    fun fire(context: Context, event: RoutineEvent) = fireAll(context, listOf(event))

    /** Handles several events in order, so "app closed" is always processed before "app opened". */
    fun fireAll(context: Context, events: List<RoutineEvent>) {
        val app = context.applicationContext
        scope.launch {
            for (event in events) {
                try {
                    handleEvent(app, event)
                } catch (e: Exception) {
                    Log.w(TAG, "Event ${event.key} failed", e)
                }
            }
        }
    }

    /** Reported by the accessibility service whenever another app comes to the foreground. */
    fun onForegroundPackage(context: Context, packageName: String) {
        val previous = lastForegroundPackage
        if (previous == packageName) return
        lastForegroundPackage = packageName
        val events = ArrayList<RoutineEvent>(2)
        if (previous != null) events += RoutineEvent.AppClosed(previous)
        events += RoutineEvent.AppOpened(packageName)
        fireAll(context, events)
    }

    /** Runs a routine because the user asked, from the app or from a launcher shortcut. */
    fun runNow(context: Context, routineId: String, onFinished: (() -> Unit)? = null) {
        val app = context.applicationContext
        scope.launch {
            try {
                RoutineStore.get(app).get(routineId)?.let { execute(app, it, source = "manual", forced = true) }
            } catch (e: Exception) {
                Log.w(TAG, "Manual run failed", e)
            } finally {
                onFinished?.invoke()
            }
        }
    }

    /** Called when the time-of-day alarm fires. [onFinished] lets the receiver end its async work. */
    fun onAlarm(context: Context, onFinished: () -> Unit) {
        val app = context.applicationContext
        scope.launch {
            try {
                val store = RoutineStore.get(app)
                val now = System.currentTimeMillis()
                for (routine in store.all()) {
                    if (!routine.enabled) continue
                    if (RoutineSchedule.dueOccurrence(routine, now) != null) {
                        execute(app, routine, source = "time", forced = false)
                    }
                }
                RoutineAlarms.reschedule(app, store.all())
            } catch (e: Exception) {
                Log.w(TAG, "Alarm handling failed", e)
            } finally {
                onFinished()
            }
        }
    }

    /** After a reboot, app update or clock change: re-arm the alarm and restart the trigger service. */
    fun onSystemRestart(context: Context) {
        val app = context.applicationContext
        scope.launch {
            val routines = RoutineStore.get(app).all()
            RoutineAlarms.reschedule(app, routines)
            val needsService = routines.any { r ->
                r.enabled && r.triggers.any { it !is RoutineTrigger.TimeOfDay && it != RoutineTrigger.Manual }
            }
            // The service only runs while the automation engine is on; never start it behind a pause.
            if (needsService && host(app).isEngineEnabled()) {
                runCatching { com.example.automation.VpnMonitorForegroundService.start(app) }
            }
        }
    }

    // ------------------------------------------------------------------------- internals

    private suspend fun handleEvent(app: Context, event: RoutineEvent) {
        val store = RoutineStore.get(app)
        val routines = store.all().filter { it.enabled }

        for (routine in routines) {
            if (routine.canRevert && routine.triggers.any { it.isEndedBy(event) }) revert(app, routine)
        }
        for (routine in routines) {
            if (routine.triggers.any { it.matches(event) }) {
                execute(app, routine, source = event.key, forced = false)
            }
        }
    }

    private suspend fun execute(
        app: Context,
        routine: Routine,
        source: String,
        forced: Boolean,
        depth: Int = 0
    ) {
        val host = host(app)
        val store = RoutineStore.get(app)

        if (!forced) {
            val now = SystemClock.elapsedRealtime()
            val previous = lastFiredAt.put(routine.id, now)
            if (previous != null && now - previous < DEBOUNCE_MS) return
            if (!host.isEngineEnabled()) {
                host.log("Routine '${routine.name}' skipped: automation engine is paused")
                return
            }
        }

        val battery = DeviceState.battery(app)
        val conditionContext = RoutineSchedule.Context(
            now = System.currentTimeMillis(),
            batteryPercent = battery.percent,
            charging = battery.charging,
            wifiSsid = DeviceState.wifiSsid(app)
        )
        if (!forced && !RoutineSchedule.allConditionsHold(routine.conditions, conditionContext)) {
            host.log("Routine '${routine.name}' skipped: conditions not met")
            return
        }

        val runner = RoutineActionRunner(app, host)
        val actions = routine.actions.take(MAX_STEPS)

        // Remember the settings only once, so a repeated trigger cannot overwrite the original state.
        if (routine.canRevert && source != "manual" && !store.hasSnapshot(routine.id)) {
            store.saveSnapshot(routine.id, runner.captureSnapshot(actions))
        }

        var succeeded = 0
        val problems = ArrayList<String>()
        for (action in actions) {
            val result = if (action is RoutineAction.RunRoutine) {
                runChained(app, action, depth)
            } else {
                runner.run(action)
            }
            if (result.ok) succeeded++ else problems += "${action.typeKey}: ${result.message}"
        }

        store.recordRun(routine.id, System.currentTimeMillis())
        val summary = "Routine '${routine.name}': $succeeded/${actions.size} steps" +
            if (problems.isEmpty()) "" else " (${problems.joinToString("; ")})"
        host.log(summary)
    }

    private suspend fun runChained(app: Context, action: RoutineAction.RunRoutine, depth: Int): ActionResult {
        if (depth + 1 >= MAX_CHAIN_DEPTH) return ActionResult(false, "chain_too_deep")
        val target = RoutineStore.get(app).get(action.routineId) ?: return ActionResult(false, "routine_not_found")
        execute(app, target, source = "chained", forced = true, depth = depth + 1)
        return ActionResult(true, "ok")
    }

    private suspend fun revert(app: Context, routine: Routine) {
        val snapshot = RoutineStore.get(app).takeSnapshot(routine.id) ?: return
        RoutineActionRunner(app, host(app)).restore(snapshot)
        host(app).log("Routine '${routine.name}' ended: settings restored")
    }
}

/**
 * Listens for the system events that routine triggers need. It only registers what the enabled
 * routines actually use, so with no event-based routines it costs no battery. Owned by the
 * foreground service that already keeps the app alive.
 */
class RoutineTriggerHub(private val context: Context) {
    private val app = context.applicationContext
    private val store = RoutineStore.get(app)
    private val listener: (List<Routine>) -> Unit = { refresh(it) }

    private var receiver: BroadcastReceiver? = null
    private var receiverKeys: Set<String> = emptySet()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var sensorListener: SensorEventListener? = null

    private var lastBattery = -1
    private var wifiConnected = false
    private var lastSsid: String? = null

    @Synchronized
    fun start() {
        lastBattery = DeviceState.battery(app).percent
        store.addListener(listener)
        refresh(store.all())
    }

    @Synchronized
    fun stop() {
        store.removeListener(listener)
        unregisterReceiver()
        unregisterWifi()
        unregisterShake()
    }

    @Synchronized
    private fun refresh(routines: List<Routine>) {
        RoutineAlarms.reschedule(app, routines)

        val triggers = routines.filter { it.enabled }.flatMap { it.triggers }
        val keys = HashSet<String>()
        for (t in triggers) {
            when (t) {
                RoutineTrigger.ChargerConnected, RoutineTrigger.ChargerDisconnected -> keys += "power"
                is RoutineTrigger.BatteryBelow -> keys += "battery"
                is RoutineTrigger.BluetoothConnected, is RoutineTrigger.BluetoothDisconnected -> keys += "bluetooth"
                RoutineTrigger.HeadphonesConnected, RoutineTrigger.HeadphonesDisconnected -> keys += "headset"
                RoutineTrigger.ScreenUnlocked -> keys += "unlock"
                RoutineTrigger.AirplaneOn, RoutineTrigger.AirplaneOff -> keys += "airplane"
                else -> Unit
            }
        }
        if (keys != receiverKeys) {
            unregisterReceiver()
            if (keys.isNotEmpty()) registerReceiver(keys)
        }

        val needsWifi = triggers.any { it is RoutineTrigger.WifiConnected || it is RoutineTrigger.WifiDisconnected }
        if (needsWifi && networkCallback == null) registerWifi()
        if (!needsWifi && networkCallback != null) unregisterWifi()

        val needsShake = triggers.any { it == RoutineTrigger.Shake }
        if (needsShake && sensorListener == null) registerShake()
        if (!needsShake && sensorListener != null) unregisterShake()
    }

    // ---------------------------------------------------------------- broadcasts

    private fun registerReceiver(keys: Set<String>) {
        val filter = IntentFilter()
        if ("power" in keys) {
            filter.addAction(Intent.ACTION_POWER_CONNECTED)
            filter.addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        if ("battery" in keys) filter.addAction(Intent.ACTION_BATTERY_CHANGED)
        if ("bluetooth" in keys) {
            filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        if ("headset" in keys) filter.addAction(Intent.ACTION_HEADSET_PLUG)
        if ("unlock" in keys) filter.addAction(Intent.ACTION_USER_PRESENT)
        if ("airplane" in keys) filter.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)

        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) = handleBroadcast(intent)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(r, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            app.registerReceiver(r, filter)
        }
        receiver = r
        receiverKeys = keys
    }

    private fun unregisterReceiver() {
        receiver?.let { runCatching { app.unregisterReceiver(it) } }
        receiver = null
        receiverKeys = emptySet()
    }

    private fun handleBroadcast(intent: Intent) {
        val event: RoutineEvent = when (intent.action) {
            Intent.ACTION_POWER_CONNECTED -> RoutineEvent.ChargerConnected
            Intent.ACTION_POWER_DISCONNECTED -> RoutineEvent.ChargerDisconnected
            Intent.ACTION_HEADSET_PLUG ->
                if (intent.getIntExtra("state", 0) == 1) RoutineEvent.HeadphonesConnected
                else RoutineEvent.HeadphonesDisconnected
            Intent.ACTION_USER_PRESENT -> RoutineEvent.ScreenUnlocked
            Intent.ACTION_AIRPLANE_MODE_CHANGED ->
                if (intent.getBooleanExtra("state", false)) RoutineEvent.AirplaneOn else RoutineEvent.AirplaneOff
            BluetoothDevice.ACTION_ACL_CONNECTED -> RoutineEvent.BluetoothConnected(bluetoothName(intent))
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> RoutineEvent.BluetoothDisconnected(bluetoothName(intent))
            Intent.ACTION_BATTERY_CHANGED -> {
                val level = intent.getIntExtra("level", -1)
                val scale = intent.getIntExtra("scale", 100)
                val percent = if (level >= 0 && scale > 0) (level * 100) / scale else return
                val previous = lastBattery
                lastBattery = percent
                if (previous < 0 || previous == percent) return
                RoutineEvent.BatteryLevel(percent, previous)
            }
            else -> return
        }
        RoutineEngine.fire(app, event)
    }

    @Suppress("DEPRECATION")
    private fun bluetoothName(intent: Intent): String? = try {
        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        device?.name
    } catch (e: SecurityException) {
        // Android 12+ hides device names until the Bluetooth permission is granted.
        null
    }

    // ---------------------------------------------------------------- Wi-Fi

    private fun registerWifi() {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                // The callback also reports a network that was already connected; only real changes count.
                if (wifiConnected) return
                wifiConnected = true
                lastSsid = DeviceState.wifiSsid(app)
                RoutineEngine.fire(app, RoutineEvent.WifiConnected(lastSsid))
            }

            override fun onLost(network: Network) {
                if (!wifiConnected) return
                wifiConnected = false
                val ssid = lastSsid
                lastSsid = null
                RoutineEngine.fire(app, RoutineEvent.WifiDisconnected(ssid))
            }
        }
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        try {
            cm.registerNetworkCallback(request, callback)
            networkCallback = callback
        } catch (e: SecurityException) {
            Log.w("RoutineTriggerHub", "Wi-Fi monitoring not permitted", e)
        }
    }

    private fun unregisterWifi() {
        val cb = networkCallback ?: return
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        runCatching { cm?.unregisterNetworkCallback(cb) }
        networkCallback = null
        wifiConnected = false
        lastSsid = null
    }

    // ---------------------------------------------------------------- shake

    private fun registerShake() {
        val sensors = app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        val gesture = ShakeGesture()
        val l = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (gesture.onAcceleration(event.values[0], event.values[1], event.values[2], SystemClock.elapsedRealtime())) {
                    RoutineEngine.fire(app, RoutineEvent.Shake)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensors.registerListener(l, accelerometer, SensorManager.SENSOR_DELAY_UI)
        sensorListener = l
    }

    private fun unregisterShake() {
        val l = sensorListener ?: return
        (app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)?.unregisterListener(l)
        sensorListener = null
    }
}
