package com.example.routines

import android.app.Activity
import android.os.Bundle

/**
 * Invisible entry point for pinned routine shortcuts. It is not exported, so only this app's own
 * launcher shortcuts can reach it; no other app or web page can start a routine through it.
 */
class RoutineRunActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.getStringExtra(EXTRA_ROUTINE_ID)
        if (id != null) RoutineEngine.runNow(applicationContext, id)
        finish()
    }

    companion object {
        const val EXTRA_ROUTINE_ID = "routine_id"
        const val ACTION_RUN = "com.example.routines.RUN"
    }
}
