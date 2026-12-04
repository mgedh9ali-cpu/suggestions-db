package com.example.automation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.AutomationRule
import com.example.data.local.TriggerType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AutomationRuleRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

@AndroidEntryPoint
class VpnMonitorForegroundService : Service() {
    @Inject lateinit var routineRunner: RoutineRunner

    companion object {
        private const val CHANNEL_ID = "vpnflow_monitor_channel"
        private const val NOTIFICATION_ID = 10042
        const val ACTION_TOGGLE_MASTER = "com.example.action.TOGGLE_MASTER"

        internal fun needsBackgroundMonitor(rule: AutomationRule): Boolean = rule.isEnabled &&
            rule.triggerType in setOf(
                TriggerType.WIFI_CONNECTED.key, TriggerType.POWER_CONNECTED.key, TriggerType.SCHEDULED_TIME.key
            )

        suspend fun startIfNeeded(context: Context) {
            val enabled = UserPreferencesRepository(context).isMasterEnabledSync()
            val rules = AppDatabase.getInstance(context).automationRuleDao().getEnabledRulesSync()
            if (enabled && rules.any(::needsBackgroundMonitor) &&
                !AutomationRuntimeState.status.value.isForegroundServiceRunning
            ) {
                runCatching { start(context) }.onFailure {
                    android.util.Log.w("VpnMonitor", "Background monitor could not start", it)
                }
            }
        }

        private fun start(context: Context) {
            val intent = Intent(context, VpnMonitorForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, VpnMonitorForegroundService::class.java))
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var preferencesRepository: UserPreferencesRepository
    private lateinit var ruleRepository: AutomationRuleRepository
    private lateinit var triggerMonitorHelper: TriggerMonitorHelper

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.getInstance(applicationContext)
        ruleRepository = AutomationRuleRepository(db.automationRuleDao())
        preferencesRepository = UserPreferencesRepository(applicationContext)
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification(activeCount = 0, masterEnabled = true, isArabic = true))
        AutomationRuntimeState.setForegroundServiceRunning(true)
        triggerMonitorHelper = TriggerMonitorHelper(applicationContext, serviceScope, routineRunner)

        serviceScope.launch {
            combine(
                ruleRepository.allRules,
                preferencesRepository.preferencesFlow
            ) { rules, prefs ->
                Triple(rules.filter { needsBackgroundMonitor(it) }, prefs.masterAutomationEnabled, prefs.isArabic)
            }.collect { (activeRules, masterEnabled, isArabic) ->
                triggerMonitorHelper.updateRules(if (masterEnabled) activeRules else emptyList())
                if (activeRules.isEmpty()) {
                    stopSelf()
                    return@collect
                }
                val manager = getSystemService(NotificationManager::class.java)
                manager?.notify(
                    NOTIFICATION_ID,
                    buildNotification(activeRules.size, masterEnabled, isArabic)
                )
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TOGGLE_MASTER) {
            serviceScope.launch {
                val current = preferencesRepository.isMasterEnabledSync()
                preferencesRepository.setMasterEnabled(!current)
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        if (::triggerMonitorHelper.isInitialized) {
            triggerMonitorHelper.stop()
        }
        AutomationRuntimeState.setForegroundServiceRunning(false)
        serviceScope.cancel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.fgs_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.fgs_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        activeCount: Int,
        masterEnabled: Boolean,
        isArabic: Boolean
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, VpnMonitorForegroundService::class.java).apply {
                action = ACTION_TOGGLE_MASTER
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val contentText = if (isArabic) {
            if (masterEnabled) "نشط • $activeCount قواعد مفعّلة في الخلفية"
            else "متوقف مؤقتاً • اضغط للتشغيل"
        } else {
            if (masterEnabled) "Active • $activeCount rule(s) armed"
            else "Paused • Tap action to resume"
        }

        val actionTitle = if (isArabic) {
            if (masterEnabled) "إيقاف مؤقت" else "تشغيل"
        } else {
            if (masterEnabled) "Pause" else "Resume"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_routine_tile)
            .setContentTitle(getString(R.string.fgs_notification_title))
            .setContentText(contentText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, actionTitle, toggleIntent)
            .build()
    }
}
