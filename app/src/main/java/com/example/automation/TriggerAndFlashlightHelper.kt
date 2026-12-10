package com.example.automation

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.local.ExecutionStatus
import com.example.data.local.TriggerType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AutomationRuleRepository
import com.example.data.repository.ExecutionLogRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
    private val scope: CoroutineScope
) {
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var scheduleJob: Job? = null
    private var lastTriggeredMinuteKey: String = ""

    fun start() {
        registerWifiMonitor()
        startTimeScheduleLoop()
    }

    fun stop() {
        networkCallback?.let { runCatching { cm?.unregisterNetworkCallback(it) } }
        networkCallback = null
        scheduleJob?.cancel()
        scheduleJob = null
    }

    private fun registerWifiMonitor() {
        val manager = cm ?: return
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch(Dispatchers.IO) {
                    val prefs = UserPreferencesRepository(context)
                    if (!prefs.isMasterEnabledSync()) return@launch
                    val db = AppDatabase.getInstance(context)
                    val rules = AutomationRuleRepository(db.automationRuleDao()).getEnabledRulesSync()
                    val logRepo = ExecutionLogRepository(db.executionLogDao())
                    rules.filter { it.triggerType == TriggerType.WIFI_CONNECTED.key }.forEach { rule ->
                        val service = AppMonitorAccessibilityService.ServiceRef.current
                        if (service != null && rule.vpnAppPackage.isNotBlank()) {
                            service.triggerManualExecution(rule, VpnDesiredState.CONNECT)
                        }
                        logRepo.log(
                            workflowName = rule.ruleName,
                            actionType = "Wi-Fi Connected Trigger",
                            status = ExecutionStatus.SUCCESS,
                            detailMessage = "Wi-Fi connected; triggered workflow '${rule.ruleName}'."
                        )
                    }
                }
            }
        }
        networkCallback = cb
        runCatching { manager.registerNetworkCallback(request, cb) }
    }

    private fun startTimeScheduleLoop() {
        scheduleJob?.cancel()
        scheduleJob = scope.launch(Dispatchers.IO) {
            while (true) {
                // One wake-up per minute, right after the minute changes. The old loop woke every
                // 30 seconds (twice the work for the same result) and kept "hour:minute" as its
                // only memory, so a daily rule fired once and then never again.
                delay(MinuteTicker.millisUntilNextMinute(System.currentTimeMillis()))
                val prefs = UserPreferencesRepository(context)
                if (!prefs.isMasterEnabledSync()) continue
                val cal = Calendar.getInstance()
                val hour = cal.get(Calendar.HOUR_OF_DAY)
                val minute = cal.get(Calendar.MINUTE)
                val minuteKey = MinuteTicker.minuteKey(cal)
                if (minuteKey == lastTriggeredMinuteKey) continue

                val db = AppDatabase.getInstance(context)
                val rules = AutomationRuleRepository(db.automationRuleDao()).getEnabledRulesSync()
                val logRepo = ExecutionLogRepository(db.executionLogDao())
                val matching = rules.filter {
                    it.triggerType == TriggerType.SCHEDULED_TIME.key &&
                        it.scheduledHour == hour &&
                        it.scheduledMinute == minute
                }
                if (matching.isNotEmpty()) {
                    lastTriggeredMinuteKey = minuteKey
                    matching.forEach { rule ->
                        val service = AppMonitorAccessibilityService.ServiceRef.current
                        if (service != null && rule.vpnAppPackage.isNotBlank()) {
                            service.triggerManualExecution(rule, VpnDesiredState.CONNECT)
                        }
                        if (rule.toggleFlashlightOnOpen) {
                            FlashlightHelper.setFlashlight(context, true)
                        }
                        logRepo.log(
                            workflowName = rule.ruleName,
                            actionType = "Scheduled Time ($hour:%02d)".format(minute),
                            status = ExecutionStatus.SUCCESS,
                            detailMessage = "Triggered scheduled workflow '${rule.ruleName}'."
                        )
                    }
                }
            }
        }
    }
}
