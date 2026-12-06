package com.example

import com.example.data.apps.InstalledAppInfo
import com.example.data.local.TriggerType
import com.example.data.templates.StarterTemplatesProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StarterTemplateDraftTest {
    private val vpn = InstalledAppInfo("com.wireguard.android", "WireGuard", true, null)

    @Test
    fun preparesVpnTemplateWithOnlyInstalledApps() {
        val template = StarterTemplatesProvider.getTemplates().first { it.id == "tpl_telegram_vpn" }
        val emptyDraft = checkNotNull(StarterTemplatesProvider.buildEditableDraft(template, emptyList(), true))
        assertTrue(emptyDraft.targetAppPackages.isEmpty())
        assertTrue(emptyDraft.vpnAppPackage.isEmpty())

        val telegram = InstalledAppInfo("org.telegram.messenger", "Telegram", false, null)
        val draft = checkNotNull(StarterTemplatesProvider.buildEditableDraft(template, listOf(telegram, vpn), true))
        assertEquals(0L, draft.id)
        assertEquals(template.titleAr, draft.ruleName)
        assertEquals(listOf(telegram.packageName), draft.targetAppPackages)
        assertEquals(vpn.packageName, draft.vpnAppPackage)
    }

    @Test
    fun aLocalModeDoesNotAcquireVpnAsASideEffect() {
        val template = StarterTemplatesProvider.getTemplates().first { it.id == "tpl_evening_mode" }
        val draft = checkNotNull(StarterTemplatesProvider.buildEditableDraft(template, listOf(vpn), false))
        assertEquals(TriggerType.SCHEDULED_TIME.key, draft.triggerType)
        assertEquals(22, draft.scheduledHour)
        assertEquals(20, draft.targetBrightnessPercent)
        assertTrue(draft.vpnAppPackage.isEmpty())
    }
}
