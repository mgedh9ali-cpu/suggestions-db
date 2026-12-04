package com.example.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.local.AutomationRule
import com.example.data.local.TriggerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

object FlashlightHelper {
    private var currentTorchState = false

    fun setFlashlight(context: Context, enable: Boolean): Boolean {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            cm.setTorchMode(cameraId, enable)
            currentTorchState = enable
            true
        } catch (e: Exception) {
            Log.w("FlashlightHelper", "Torch control failed", e)
            false
        }
    }

    fun isTorchOn(): Boolean = currentTorchState
}

class TriggerMonitorHelper(
    private val context: Context,
    private val scope: CoroutineScope,
    private val runner: RoutineRunner
) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var wifiCallback: ConnectivityManager.NetworkCallback? = null
    private val wifiNetworks = mutableSetOf<Network>()
    private var powerReceiver: BroadcastReceiver? = null
    private var scheduleJob: Job? = null
    private var rules = emptyList<AutomationRule>()
    private val lastRunMinute = mutableMapOf<Long, String>()

    fun updateRules(activeRules: List<AutomationRule>) {
        rules = activeRules
        val scheduledIds = rules.filter { it.triggerType == TriggerType.SCHEDULED_TIME.key }.map { it.id }.toSet()
        lastRunMinute.keys.retainAll(scheduledIds)
        if (rules.any { it.triggerType == TriggerType.WIFI_CONNECTED.key }) {
            if (wifiCallback == null) registerWifiMonitor()
        } else {
            wifiCallback?.let { connectivity?.unregisterNetworkCallback(it) }
            wifiCallback = null
            wifiNetworks.clear()
        }
        if (rules.any { it.triggerType == TriggerType.POWER_CONNECTED.key }) {
            if (powerReceiver == null) registerPowerMonitor()
        } else {
            powerReceiver?.let(context::unregisterReceiver)
            powerReceiver = null
        }
        if (rules.any { it.triggerType == TriggerType.SCHEDULED_TIME.key }) {
            if (scheduleJob == null) startTimeScheduleLoop()
        } else {
            scheduleJob?.cancel()
            scheduleJob = null
        }
    }

    private fun registerWifiMonitor() {
        val manager = connectivity ?: return
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        class WifiMonitor : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch {
                    if (wifiCallback !== this@WifiMonitor) return@launch
                    if (wifiNetworks.add(network) && wifiNetworks.size == 1) {
                        runMatching(TriggerType.WIFI_CONNECTED, "Wi-Fi Connected")
                    }
                }
            }

            override fun onLost(network: Network) {
                scope.launch {
                    if (wifiCallback === this@WifiMonitor) wifiNetworks.remove(network)
                }
            }
        }
        val callback = WifiMonitor()
        runCatching { manager.registerNetworkCallback(request, callback) }
            .onSuccess { wifiCallback = callback }
            .onFailure { Log.w("TriggerMonitor", "Wi-Fi monitoring unavailable", it) }
    }

    private fun registerPowerMonitor() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_POWER_CONNECTED) {
                    scope.launch { runMatching(TriggerType.POWER_CONNECTED, "Charger Connected") }
                }
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(Intent.ACTION_POWER_CONNECTED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        powerReceiver = receiver
    }

    private suspend fun runMatching(trigger: TriggerType, source: String) {
        for (rule in rules.filter { it.triggerType == trigger.key }) {
            if (rule !in rules) continue
            runner.run(rule, VpnDesiredState.CONNECT, source, automatic = true) { rule in rules }
        }
    }

    private fun startTimeScheduleLoop() {
        scheduleJob = scope.launch {
            while (true) {
                val time = Calendar.getInstance()
                val hour = time.get(Calendar.HOUR_OF_DAY)
                val minute = time.get(Calendar.MINUTE)
                val minuteKey = "${time.get(Calendar.YEAR)}:${time.get(Calendar.DAY_OF_YEAR)}:$hour:$minute"
                val matching = rules.filter {
                    it.triggerType == TriggerType.SCHEDULED_TIME.key &&
                        it.scheduledHour == hour && it.scheduledMinute == minute
                }
                for (rule in matching) {
                    if (rule !in rules || lastRunMinute[rule.id] == minuteKey) continue
                    lastRunMinute[rule.id] = minuteKey
                    scope.launch {
                        runner.run(rule, VpnDesiredState.CONNECT, "Daily Schedule", automatic = true) { rule in rules }
                    }
                }
                delay(60_000L - (time.timeInMillis % 60_000L))
            }
        }
    }

    fun stop() = updateRules(emptyList())
}
