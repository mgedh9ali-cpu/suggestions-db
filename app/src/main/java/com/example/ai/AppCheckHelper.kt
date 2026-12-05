package com.example.ai

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

fun configureAppCheck(context: Context) {
    try {
        if (FirebaseApp.getApps(context).none { it.name == FirebaseApp.DEFAULT_APP_NAME } &&
            FirebaseApp.initializeApp(context) == null
        ) return

        val provider = when {
            BuildConfig.DEBUG -> DebugAppCheckProviderFactory.getInstance()
            BuildConfig.FIREBASE_RECAPTCHA_SITE_KEY.isNotEmpty() ->
                RecaptchaAppCheckProviderFactory.getInstance(BuildConfig.FIREBASE_RECAPTCHA_SITE_KEY)
            else -> PlayIntegrityAppCheckProviderFactory.getInstance()
        }
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(provider)
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
