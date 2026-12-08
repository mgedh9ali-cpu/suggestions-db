package com.example

import android.app.Application
import com.example.automation.PinnedShortcutHelper
import com.example.routines.AppRoutineHost
import com.example.routines.RoutineEngine
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class VpnFlowApplication : Application() {

    override fun onCreate() {
        super.onCreate()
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
