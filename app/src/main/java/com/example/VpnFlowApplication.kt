package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import kotlinx.coroutines.*
import com.example.automation.PinnedShortcutHelper
import com.example.routines.AppRoutineHost
import com.example.routines.RoutineEngine
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class VpnFlowApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            try {
                AppDatabase.getInstance(this@VpnFlowApplication).executionLogDao()
                    .deleteOlderThan(System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000)
            } catch (e: Exception) {
                android.util.Log.w("LogRetention", "Unable to prune execution history", e)
            }
        }
        PinnedShortcutHelper.refreshDynamicShortcuts(
            context = this,
            label = getString(R.string.shortcut_toggle_short),
            longLabel = getString(R.string.shortcut_toggle_long)
        )
        RoutineEngine.hostProvider = { AppRoutineHost(it) }
        // Re-arm the time-of-day alarm and restart event listening after the process was killed.
        RoutineEngine.onSystemRestart(this)
    }
}
