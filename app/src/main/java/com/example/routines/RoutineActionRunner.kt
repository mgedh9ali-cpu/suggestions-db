package com.example.routines

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.care.MemoryBooster
import com.example.care.SecurityScanner
import com.example.care.StorageCleaner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class ActionResult(val ok: Boolean, val message: String)

/**
 * Performs one routine step. Android blocks some things for normal apps (turning Wi-Fi or
 * Bluetooth on or off, for example), so those steps open the right system panel instead of
 * pretending to work. Every failure is reported with a reason and never stops the other steps.
 */
class RoutineActionRunner(
    private val context: Context,
    private val host: RoutineHost
) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val mainHandler = Handler(Looper.getMainLooper())

    suspend fun run(action: RoutineAction): ActionResult = try {
        perform(action)
    } catch (e: CancellationException) {
        throw e
    } catch (e: SecurityException) {
        ActionResult(false, "permission_denied")
    } catch (e: Exception) {
        ActionResult(false, e.javaClass.simpleName)
    }

    private suspend fun perform(action: RoutineAction): ActionResult = when (action) {
        is RoutineAction.SetBrightness -> setBrightness(action.percent)
        is RoutineAction.SetMediaVolume -> setVolume(AudioManager.STREAM_MUSIC, action.percent)
        is RoutineAction.SetRingVolume -> setVolume(AudioManager.STREAM_RING, action.percent)
        is RoutineAction.SetRingerMode -> {
            audio.ringerMode = action.mode
            ActionResult(true, "ok")
        }
        is RoutineAction.SetDnd -> setDnd(action.on)
        is RoutineAction.Flashlight ->
            if (host.setFlashlight(action.mode)) ActionResult(true, "ok") else ActionResult(false, "torch_unavailable")
        is RoutineAction.OpenApp -> openApp(action.packageName)
        is RoutineAction.OpenUrl -> openUrl(action.url)
        is RoutineAction.ShowNotification -> notify(action.title, action.text, null)
        is RoutineAction.Speak -> speak(action.text)
        is RoutineAction.Vibrate -> vibrate(action.millis)
        is RoutineAction.Wait -> {
            delay(action.seconds.coerceIn(1, RoutineAction.MAX_WAIT_SECONDS) * 1000L)
            ActionResult(true, "ok")
        }
        is RoutineAction.SetScreenTimeout -> setScreenTimeout(action.seconds)
        is RoutineAction.BatterySaver -> setBatterySaver(action.on)
        is RoutineAction.OpenSystemPanel -> openPanel(action.panel)
        is RoutineAction.RunVpnRule -> ActionResult(true, host.runVpnRule(action.ruleName, action.connect))
        RoutineAction.FreeMemory -> freeMemory()
        RoutineAction.ClearOwnCache -> withContext(Dispatchers.IO) {
            val freed = StorageCleaner(context).clearOwnCache()
            ActionResult(true, "freed_bytes:$freed")
        }
        RoutineAction.SecurityScan -> securityScan()
        // Handled by the engine, which knows how deep the chain already is.
        is RoutineAction.RunRoutine -> ActionResult(false, "handled_by_engine")
    }

    // ---------------------------------------------------------------------------- settings

    private fun setBrightness(percent: Int): ActionResult {
        if (!Settings.System.canWrite(context)) return ActionResult(false, "needs_write_settings")
        val resolver = context.contentResolver
        if (percent <= 0) {
            Settings.System.putInt(
                resolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
            )
        } else {
            Settings.System.putInt(
                resolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(
                resolver, Settings.System.SCREEN_BRIGHTNESS,
                (percent * 255 / 100).coerceIn(1, 255)
            )
        }
        return ActionResult(true, "ok")
    }

    private fun setVolume(stream: Int, percent: Int): ActionResult {
        val max = audio.getStreamMaxVolume(stream)
        audio.setStreamVolume(stream, (percent.coerceIn(0, 100) * max + 50) / 100, 0)
        return ActionResult(true, "ok")
    }

    private fun setDnd(on: Boolean): ActionResult {
        if (!notifications.isNotificationPolicyAccessGranted) return ActionResult(false, "needs_dnd_access")
        // "Priority only" keeps alarms and the exceptions the user chose in system settings.
        notifications.setInterruptionFilter(
            if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        return ActionResult(true, "ok")
    }

    private fun setScreenTimeout(seconds: Int): ActionResult {
        if (!Settings.System.canWrite(context)) return ActionResult(false, "needs_write_settings")
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, seconds * 1000)
        return ActionResult(true, "ok")
    }

    private fun setBatterySaver(on: Boolean): ActionResult {
        val granted = context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            Settings.Global.putInt(context.contentResolver, "low_power", if (on) 1 else 0)
            return ActionResult(true, "ok")
        }
        // Without the one-time ADB grant, the best a normal app can do is open the screen.
        return launchOrNotify(
            Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS), "battery_saver", "opened_settings"
        )
    }

    // ---------------------------------------------------------------------------- launching

    private fun openApp(packageName: String): ActionResult {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return ActionResult(false, "app_not_found")
        return launchOrNotify(intent, packageName, "opened")
    }

    private fun openUrl(url: String): ActionResult {
        val uri = Uri.parse(url)
        // Only web links: a routine must not be able to start arbitrary intents.
        if (uri.scheme != "https" && uri.scheme != "http") return ActionResult(false, "unsupported_link")
        return launchOrNotify(Intent(Intent.ACTION_VIEW, uri), url, "opened")
    }

    private fun openPanel(panel: String): ActionResult {
        val intent = when (panel) {
            RoutineAction.PANEL_WIFI ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                else Intent(Settings.ACTION_WIFI_SETTINGS)
            RoutineAction.PANEL_BLUETOOTH -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            RoutineAction.PANEL_NFC -> Intent(Settings.ACTION_NFC_SETTINGS)
            RoutineAction.PANEL_AIRPLANE -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            RoutineAction.PANEL_LOCATION -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            else -> return ActionResult(false, "unsupported_panel")
        }
        return launchOrNotify(intent, panel, "opened_settings")
    }

    /**
     * Android 10+ stops apps from opening screens while in the background, unless the app may draw
     * over other apps. When that permission is missing, a notification is shown and the screen
     * opens when the user taps it.
     */
    private fun launchOrNotify(intent: Intent, label: String, okMessage: String): ActionResult {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Settings.canDrawOverlays(context)) {
            context.startActivity(intent)
            return ActionResult(true, okMessage)
        }
        val tap = PendingIntent.getActivity(
            context, label.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val result = notify("VpnFlow", label, tap)
        return if (result.ok) ActionResult(true, "tap_notification") else result
    }

    // ---------------------------------------------------------------------------- feedback

    private fun notify(title: String, text: String, tap: PendingIntent?): ActionResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return ActionResult(false, "needs_notification_permission")
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ensureChannel()
            android.app.Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(context)
        }
        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(android.app.Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
        if (tap != null) builder.setContentIntent(tap)
        notifications.notify((title + text).hashCode(), builder.build())
        return ActionResult(true, "ok")
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            notifications.getNotificationChannel(CHANNEL_ID) == null
        ) {
            notifications.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Routines", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    private fun speak(text: String): ActionResult {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            val tts = engine ?: return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) {
                tts.shutdown()
                return@TextToSpeech
            }
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) = tts.shutdown()
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = tts.shutdown()
            })
            tts.speak(text.take(MAX_SPOKEN_CHARS), TextToSpeech.QUEUE_FLUSH, null, "routine")
            // Safety net so the engine is always released.
            mainHandler.postDelayed({ tts.shutdown() }, SPEAK_TIMEOUT_MS)
        }
        return ActionResult(true, "ok")
    }

    @Suppress("DEPRECATION")
    private fun vibrate(millis: Int): ActionResult {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) return ActionResult(false, "no_vibrator")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(millis.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            vibrator.vibrate(millis.toLong())
        }
        return ActionResult(true, "ok")
    }

    // ---------------------------------------------------------------------------- device care

    private suspend fun freeMemory(): ActionResult {
        val protectedApps = host.protectedPackages()
        return withContext(Dispatchers.Default) {
            val booster = MemoryBooster(context) { protectedApps }
            val result = booster.boost(booster.candidates().map { it.packageName })
            ActionResult(true, "freed_bytes:${result.freedBytes}")
        }
    }

    private suspend fun securityScan(): ActionResult {
        val report = withContext(Dispatchers.Default) { SecurityScanner(context).scan() }
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(
                context, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val summary = "${report.score}/100 - ${report.findings.size}"
        notify("VpnFlow Security", summary, open)
        return ActionResult(true, "score:${report.score}")
    }

    // ---------------------------------------------------------------------------- revert

    /** Saves only the settings that [actions] are going to change. */
    fun captureSnapshot(actions: List<RoutineAction>): RoutineSnapshot {
        val resolver = context.contentResolver
        fun system(name: String): Int? = try {
            Settings.System.getInt(resolver, name)
        } catch (e: Settings.SettingNotFoundException) {
            null
        }
        val changesBrightness = actions.any { it is RoutineAction.SetBrightness }
        return RoutineSnapshot(
            brightnessMode = if (changesBrightness) system(Settings.System.SCREEN_BRIGHTNESS_MODE) else null,
            brightness = if (changesBrightness) system(Settings.System.SCREEN_BRIGHTNESS) else null,
            mediaVolume = if (actions.any { it is RoutineAction.SetMediaVolume })
                audio.getStreamVolume(AudioManager.STREAM_MUSIC) else null,
            ringVolume = if (actions.any { it is RoutineAction.SetRingVolume })
                audio.getStreamVolume(AudioManager.STREAM_RING) else null,
            ringerMode = if (actions.any { it is RoutineAction.SetRingerMode }) audio.ringerMode else null,
            dndFilter = if (actions.any { it is RoutineAction.SetDnd }) notifications.currentInterruptionFilter else null,
            screenTimeoutMs = if (actions.any { it is RoutineAction.SetScreenTimeout })
                system(Settings.System.SCREEN_OFF_TIMEOUT) else null
        )
    }

    /** Puts back what [captureSnapshot] saved. Steps the phone refuses (permissions) are skipped. */
    fun restore(snapshot: RoutineSnapshot) {
        val resolver = context.contentResolver
        val canWrite = Settings.System.canWrite(context)
        runCatching {
            if (canWrite) {
                snapshot.brightnessMode?.let { Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, it) }
                snapshot.brightness?.let { Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, it) }
                snapshot.screenTimeoutMs?.let { Settings.System.putInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT, it) }
            }
        }
        // Restore the ringer mode before the ring volume: silent mode ignores volume changes.
        runCatching { snapshot.ringerMode?.let { audio.ringerMode = it } }
        runCatching { snapshot.mediaVolume?.let { audio.setStreamVolume(AudioManager.STREAM_MUSIC, it, 0) } }
        runCatching { snapshot.ringVolume?.let { audio.setStreamVolume(AudioManager.STREAM_RING, it, 0) } }
        runCatching {
            if (notifications.isNotificationPolicyAccessGranted) {
                snapshot.dndFilter?.let { notifications.setInterruptionFilter(it) }
            }
        }
    }

    private companion object {
        const val CHANNEL_ID = "vpnflow_routines"
        const val MAX_SPOKEN_CHARS = 400
        const val SPEAK_TIMEOUT_MS = 60_000L
    }
}
