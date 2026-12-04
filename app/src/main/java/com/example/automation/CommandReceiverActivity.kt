package com.example.automation

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AutomationRuleRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class CommandReceiverActivity : ComponentActivity() {
    @Inject lateinit var rules: AutomationRuleRepository
    @Inject lateinit var preferences: UserPreferencesRepository
    @Inject lateinit var runner: RoutineRunner

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val data = intent.data
        if (intent.action != Intent.ACTION_VIEW || data == null ||
            data.toString().length > 2048 ||
            !((data.scheme == "vpnflow" && data.authority == "rule" && data.path.isNullOrEmpty()) ||
                (data.scheme == "https" && data.authority == "vpnflow.app" && data.path == "/rule"))
        ) {
            finish()
            return
        }

        val id = data.getQueryParameter("rule_id")
        val name = data.getQueryParameter("rule_name")?.trim().orEmpty()
        val action = data.getQueryParameter("action")?.lowercase(Locale.ROOT) ?: "toggle"
        val all = id == null && name.equals("all", ignoreCase = true)
        if (action !in setOf("enable", "disable", "toggle", "connect", "run", "disconnect") ||
            (id == null && name.isBlank()) || (all && action in setOf("connect", "run", "disconnect"))
        ) {
            finish()
            return
        }

        lifecycleScope.launch {
            val arabic = preferences.preferencesFlow.first().isArabic
            val rule = if (all) null else if (id != null) {
                id.toLongOrNull()?.takeIf { it > 0 }?.let { rules.getRuleById(it) }
            } else {
                rules.getAllRulesSync().singleOrNull { it.ruleName.equals(name, ignoreCase = true) }
            }
            if (!all && rule == null) {
                Toast.makeText(
                    this@CommandReceiverActivity,
                    if (arabic) "الاختصار غير موجود أو الاسم مكرر" else "Shortcut missing or name is duplicated",
                    Toast.LENGTH_SHORT
                ).show()
                finish()
                return@launch
            }

            val label = rule?.ruleName ?: if (arabic) "كل الروتينات" else "All routines"
            val verb = when (action) {
                "enable" -> if (arabic) "تفعيل" else "Enable"
                "disable" -> if (arabic) "تعطيل" else "Disable"
                "toggle" -> if (arabic) "تبديل حالة" else "Toggle"
                "disconnect" -> if (arabic) "إيقاف" else "Stop"
                else -> if (arabic) "تشغيل" else "Run"
            }
            AlertDialog.Builder(this@CommandReceiverActivity)
                .setTitle(if (arabic) "تأكيد الاختصار" else "Confirm shortcut")
                .setMessage("$verb · $label")
                .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    lifecycleScope.launch execute@{
                        val completed = when {
                            all -> {
                                if (action == "toggle") {
                                    val enabled = !preferences.isMasterEnabledSync()
                                    preferences.setMasterEnabled(enabled)
                                    if (enabled) VpnMonitorForegroundService.startIfNeeded(applicationContext)
                                    else VpnMonitorForegroundService.stop(applicationContext)
                                } else {
                                    rules.setAllRulesEnabled(action == "enable")
                                    if (action == "enable") VpnMonitorForegroundService.startIfNeeded(applicationContext)
                                }
                                true
                            }
                            else -> {
                                val selected = rule ?: return@execute
                                when (action) {
                                    "enable", "disable", "toggle" -> {
                                        val enabled = action == "enable" || (action == "toggle" && !selected.isEnabled)
                                        rules.setRuleEnabled(selected.id, enabled)
                                        if (enabled) VpnMonitorForegroundService.startIfNeeded(applicationContext)
                                        true
                                    }
                                    else -> runner.run(
                                        selected,
                                        if (action == "disconnect") VpnDesiredState.DISCONNECT else VpnDesiredState.CONNECT,
                                        "Confirmed Shortcut"
                                    )
                                }
                            }
                        }
                        val message = if (completed) {
                            if (arabic) "تم التنفيذ · $label" else "Completed · $label"
                        } else {
                            if (arabic) "تعذّر إكمال الاختصار. راجع سجل التنفيذ." else "Shortcut could not complete. Check the execution log."
                        }
                        Toast.makeText(this@CommandReceiverActivity, message, Toast.LENGTH_SHORT).show()
                        finish()
                    }
                }
                .setOnCancelListener { finish() }
                .create()
                .apply {
                    show()
                    getButton(AlertDialog.BUTTON_POSITIVE).filterTouchesWhenObscured = true
                }
        }
    }
}
