package com.example.ui.viewmodel

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.automation.VpnMonitorForegroundService
import com.example.care.FixAction
import com.example.data.preferences.UserPreferencesRepository
import com.example.routines.Routine
import com.example.routines.RoutineEngine
import com.example.routines.RoutineStore
import com.example.routines.RoutineTemplate
import com.example.routines.RoutineTrigger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LaunchableApp(val label: String, val packageName: String)

/** Which special accesses routines can use are currently granted. */
data class RoutineAccess(
    val writeSettings: Boolean = false,
    val doNotDisturb: Boolean = false,
    val overlay: Boolean = false,
    val exactAlarm: Boolean = false,
    val notifications: Boolean = false,
    /** Android shows the Wi-Fi network name only to apps that hold the location permission. */
    val location: Boolean = false,
    /** Android 12+ shows Bluetooth device names only after this permission is granted. */
    val bluetooth: Boolean = false
)

class RoutinesViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val store = RoutineStore.get(app)

    private val _routines = MutableStateFlow(store.all())
    val routines: StateFlow<List<Routine>> = _routines.asStateFlow()

    private val listener: (List<Routine>) -> Unit = { _routines.value = it }

    val engineEnabled: StateFlow<Boolean> = UserPreferencesRepository(app).preferencesFlow
        .map { it.masterAutomationEnabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private val _access = MutableStateFlow(RoutineAccess())
    val access: StateFlow<RoutineAccess> = _access.asStateFlow()

    private val _apps = MutableStateFlow<List<LaunchableApp>>(emptyList())
    val apps: StateFlow<List<LaunchableApp>> = _apps.asStateFlow()

    private val _toast = MutableStateFlow<ToastKind?>(null)
    val toast: StateFlow<ToastKind?> = _toast.asStateFlow()

    enum class ToastKind { STARTED, ADDED }

    init {
        store.addListener(listener)
        refreshAccess()
    }

    override fun onCleared() {
        store.removeListener(listener)
        super.onCleared()
    }

    fun consumeToast() { _toast.value = null }

    fun routineById(id: String): Routine? = _routines.value.firstOrNull { it.id == id }

    fun refreshAccess() {
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val alarms = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        _access.value = RoutineAccess(
            writeSettings = Settings.System.canWrite(app),
            doNotDisturb = nm.isNotificationPolicyAccessGranted,
            overlay = Settings.canDrawOverlays(app),
            exactAlarm = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms(),
            notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true,
            location = app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED,
            bluetooth = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        )
    }

    fun writeSettingsFix() = FixAction.OpenScreen(Settings.ACTION_MANAGE_WRITE_SETTINGS, app.packageName)
    fun dndFix() = FixAction.OpenScreen(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
    fun overlayFix() = FixAction.OpenScreen(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app.packageName)
    fun exactAlarmFix(): FixAction =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            FixAction.OpenScreen(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app.packageName)
        } else FixAction.None
    fun permissionsFix() = FixAction.OpenScreen(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app.packageName)
    fun notificationsFix() = FixAction.OpenScreen(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app.packageName)

    fun loadApps() {
        if (_apps.value.isNotEmpty()) return
        viewModelScope.launch {
            _apps.value = withContext(Dispatchers.Default) {
                val pm = app.packageManager
                val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcher, 0)
                    .mapNotNull { it.activityInfo?.applicationInfo }
                    .distinctBy { it.packageName }
                    .map { LaunchableApp(pm.getApplicationLabel(it).toString(), it.packageName) }
                    .sortedBy { it.label.lowercase() }
            }
        }
    }

    fun setEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            store.update(id) { it.copy(enabled = enabled) }
            if (enabled) ensureEventServiceIfNeeded()
        }
    }

    fun delete(id: String) {
        viewModelScope.launch(Dispatchers.IO) { store.delete(id) }
    }

    fun save(routine: Routine) {
        viewModelScope.launch(Dispatchers.IO) {
            store.upsert(routine)
            ensureEventServiceIfNeeded()
        }
    }

    fun addTemplate(template: RoutineTemplate, arabic: Boolean) {
        save(template.instantiate(arabic))
        _toast.value = ToastKind.ADDED
    }

    fun run(id: String) {
        RoutineEngine.runNow(app, id)
        _toast.value = ToastKind.STARTED
    }

    /**
     * Event triggers (charger, Wi-Fi, shake...) are only heard while the monitoring service runs,
     * so it is started when such a routine is saved, but never while the engine is paused.
     */
    private suspend fun ensureEventServiceIfNeeded() {
        if (!engineEnabled.value) return
        val needs = store.all().any { r ->
            r.enabled && r.triggers.any { it !is RoutineTrigger.TimeOfDay && it != RoutineTrigger.Manual }
        }
        if (needs) {
            withContext(Dispatchers.Main) {
                runCatching { VpnMonitorForegroundService.start(app) }
            }
        }
    }
}
