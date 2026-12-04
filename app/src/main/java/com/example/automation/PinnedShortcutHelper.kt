package com.example.automation

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.R
import com.example.data.local.AutomationRule

object PinnedShortcutHelper {
    fun pinRuleToHomeScreen(context: Context, rule: AutomationRule): Boolean = runCatching {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val intent = Intent(context, CommandReceiverActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = android.net.Uri.parse("vpnflow://rule?rule_id=${rule.id}&action=run")
        }

        val shortcut = ShortcutInfoCompat.Builder(context, "vpnflow_rule_${rule.id}")
            .setShortLabel(rule.ruleName.take(20))
            .setLongLabel(rule.ruleName)
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()

        ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }.getOrDefault(false)
}
