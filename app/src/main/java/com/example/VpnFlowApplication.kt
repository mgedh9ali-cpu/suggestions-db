package com.example

import android.app.Application
import com.example.ai.configureAppCheck
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class VpnFlowApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        configureAppCheck(this)
    }
}
