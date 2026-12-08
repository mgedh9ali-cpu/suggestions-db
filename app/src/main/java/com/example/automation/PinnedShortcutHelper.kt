package com.example.automation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.R
import com.example.data.local.AutomationRule

object PinnedShortcutHelper {
    fun pinRuleToHomeScreen(context: Context, rule: AutomationRule, isArabic: Boolean): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            Toast.makeText(
                context,
                if (isArabic) "اللانشر لا يدعم تثبيت الاختصارات" else "Launcher does not support pinned shortcuts",
                Toast.LENGTH_SHORT
            ).show()
            return false
        }

        val intent = Intent(context, CommandReceiverActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(
                "vpnflow://rule?rule_name=${Uri.encode(rule.ruleName)}&action=connect" +
                    "&token=${ExternalCommandGuard.getOrCreateToken(context)}"
            )
        }

        val shortcut = ShortcutInfoCompat.Builder(context, "vpnflow_rule_${rule.id}")
            .setShortLabel(rule.ruleName.take(20))
            .setLongLabel(rule.ruleName)
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()

        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }

    /**
     * Registers the "toggle automation" launcher shortcut with the secret token. It replaces the
     * old static shortcut, which could not carry a token and would have asked for confirmation
     * every time.
     */
    fun refreshDynamicShortcuts(context: Context, label: String, longLabel: String) {
        val intent = Intent(context, CommandReceiverActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(
                "vpnflow://rule?rule_name=all&action=toggle" +
                    "&token=${ExternalCommandGuard.getOrCreateToken(context)}"
            )
        }
        val shortcut = ShortcutInfoCompat.Builder(context, "toggle_vpn_automation")
            .setShortLabel(label)
            .setLongLabel(longLabel)
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()
        try {
            ShortcutManagerCompat.setDynamicShortcuts(context, listOf(shortcut))
        } catch (e: Exception) {
            // Launchers can reject shortcuts at rate limits; the next app start retries.
        }
    }

    fun pinRoutineToHomeScreen(
        context: Context,
        routine: com.example.routines.Routine,
        isArabic: Boolean
    ): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            Toast.makeText(
                context,
                if (isArabic) "اللانشر لا يدعم تثبيت الاختصارات" else "Launcher does not support pinned shortcuts",
                Toast.LENGTH_SHORT
            ).show()
            return false
        }
        val intent = Intent(context, com.example.routines.RoutineRunActivity::class.java).apply {
            action = com.example.routines.RoutineRunActivity.ACTION_RUN
            putExtra(com.example.routines.RoutineRunActivity.EXTRA_ROUTINE_ID, routine.id)
        }
        val shortcut = ShortcutInfoCompat.Builder(context, "routine_${routine.id}")
            .setShortLabel(routine.name.take(20).ifBlank { "Routine" })
            .setLongLabel(routine.name.ifBlank { "Routine" })
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }
}
