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
            data = Uri.parse("vpnflow://rule?rule_name=${Uri.encode(rule.ruleName)}&action=connect")
        }

        val shortcut = ShortcutInfoCompat.Builder(context, "vpnflow_rule_${rule.id}")
            .setShortLabel(rule.ruleName.take(20))
            .setLongLabel(rule.ruleName)
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()

        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }
}
