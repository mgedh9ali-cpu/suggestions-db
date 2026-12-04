package com.example.automation

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.example.data.local.AutomationRule
import com.example.data.local.ExecutionStatus
import com.example.data.local.FailedReasonCode
import com.example.data.repository.ExecutionLogRepository
import kotlin.math.roundToInt

data class SystemStateSnapshot(
    val ruleId: Long,
    val ruleName: String,
    val previousBrightness: Int?,
    val previousBrightnessMode: Int?,
    val previousInterruptionFilter: Int?,
    val previousMediaVolume: Int?
)

class StateSnapshotManager(
    private val context: Context,
    private val logRepository: ExecutionLogRepository? = null
) {
    companion object {
        private const val TAG = "StateSnapshotManager"
    }

    private var activeSnapshot: SystemStateSnapshot? = null

    suspend fun applyAndSnapshotForRule(rule: AutomationRule): Boolean {
        val wantsBrightness = rule.targetBrightnessPercent != null
        val wantsDnd = rule.enableDndOnOpen
        val wantsVolume = rule.targetMediaVolumePercent != null
        if (!wantsBrightness && !wantsDnd && !wantsVolume) return true
        var succeeded = true

        var prevBrightness: Int? = null
        var prevBrightnessMode: Int? = null
        var prevFilter: Int? = null
        var prevVolume: Int? = null

        // 1. Brightness (requires Settings.System.canWrite)
        if (wantsBrightness) {
            if (Settings.System.canWrite(context)) {
                runCatching {
                    prevBrightnessMode = Settings.System.getInt(
                        context.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS_MODE
                    )
                    prevBrightness = Settings.System.getInt(
                        context.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS
                    )
                    check(Settings.System.putInt(
                        context.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                    ))
                    val target255 = ((rule.targetBrightnessPercent!!.coerceIn(5, 100) / 100f) * 255f)
                        .roundToInt().coerceIn(10, 255)
                    check(Settings.System.putInt(
                        context.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS,
                        target255
                    ))
                    logRepository?.log(
                        workflowName = rule.ruleName,
                        actionType = "Brightness -> ${rule.targetBrightnessPercent}%",
                        status = ExecutionStatus.SUCCESS,
                        detailMessage = "Saved previous brightness ($prevBrightness) and applied ${rule.targetBrightnessPercent}%"
                    )
                }.onFailure {
                    succeeded = false
                    Log.e(TAG, "Failed to apply brightness", it)
                }
            } else {
                succeeded = false
                logRepository?.log(
                    workflowName = rule.ruleName,
                    actionType = "Brightness -> ${rule.targetBrightnessPercent}%",
                    status = ExecutionStatus.FAILED,
                    detailMessage = "Modify System Settings permission is not granted.",
                    failedReasonCode = FailedReasonCode.WRITE_SETTINGS_OFF
                )
            }
        }

        // 2. Do Not Disturb (requires isNotificationPolicyAccessGranted)
        if (wantsDnd) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (nm != null && nm.isNotificationPolicyAccessGranted) {
                runCatching {
                    prevFilter = if (Build.VERSION.SDK_INT >= 35) {
                        // Android 15+ toggles an app-owned DND rule.
                        NotificationManager.INTERRUPTION_FILTER_ALL
                    } else {
                        nm.currentInterruptionFilter
                    }
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                    logRepository?.log(
                        workflowName = rule.ruleName,
                        actionType = "DND Enabled",
                        status = ExecutionStatus.SUCCESS,
                        detailMessage = "Saved previous DND mode ($prevFilter) and enabled Priority DND"
                    )
                }.onFailure {
                    succeeded = false
                    Log.e(TAG, "Failed to apply DND", it)
                }
            } else {
                succeeded = false
                logRepository?.log(
                    workflowName = rule.ruleName,
                    actionType = "Enable DND",
                    status = ExecutionStatus.FAILED,
                    detailMessage = "Do Not Disturb access permission is required.",
                    failedReasonCode = FailedReasonCode.DND_POLICY_OFF
                )
            }
        }

        // 3. Media Volume
        if (wantsVolume) {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audio == null || audio.isVolumeFixed) {
                succeeded = false
            } else {
                runCatching {
                    prevVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                    val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    val targetVol = ((rule.targetMediaVolumePercent!!.coerceIn(0, 100) / 100f) * maxVol)
                        .roundToInt().coerceIn(0, maxVol)
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                    logRepository?.log(
                        workflowName = rule.ruleName,
                        actionType = "Volume -> ${rule.targetMediaVolumePercent}%",
                        status = ExecutionStatus.SUCCESS,
                        detailMessage = "Saved previous media volume ($prevVolume) and adjusted volume"
                    )
                }.onFailure {
                    succeeded = false
                    Log.e(TAG, "Failed to apply volume", it)
                }
            }
        }

        if (rule.autoRestoreState && activeSnapshot?.ruleId != rule.id && (prevBrightness != null || prevFilter != null || prevVolume != null)) {
            activeSnapshot = SystemStateSnapshot(
                ruleId = rule.id,
                ruleName = rule.ruleName,
                previousBrightness = prevBrightness,
                previousBrightnessMode = prevBrightnessMode,
                previousInterruptionFilter = prevFilter,
                previousMediaVolume = prevVolume
            )
        }
        return succeeded
    }

    suspend fun restoreSnapshotIfPresent(ruleId: Long) {
        val snap = activeSnapshot ?: return
        if (snap.ruleId != ruleId) return
        activeSnapshot = null

        // Restore brightness
        if (snap.previousBrightness != null && Settings.System.canWrite(context)) {
            runCatching {
                snap.previousBrightnessMode?.let { mode ->
                    Settings.System.putInt(
                        context.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        mode
                    )
                }
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    snap.previousBrightness
                )
            }
        }

        // Restore DND
        if (snap.previousInterruptionFilter != null) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (nm != null && nm.isNotificationPolicyAccessGranted) {
                runCatching {
                    nm.setInterruptionFilter(snap.previousInterruptionFilter)
                }
            }
        }

        // Restore media volume
        if (snap.previousMediaVolume != null) {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            runCatching {
                audio?.setStreamVolume(AudioManager.STREAM_MUSIC, snap.previousMediaVolume, 0)
            }
        }

        logRepository?.log(
            workflowName = snap.ruleName,
            actionType = "Auto-Restore State",
            status = ExecutionStatus.RESTORED,
            detailMessage = "Automatically reverted brightness/DND/volume back to previous state."
        )
    }
}
