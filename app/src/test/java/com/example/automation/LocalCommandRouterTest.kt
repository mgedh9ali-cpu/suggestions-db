package com.example.automation

import com.example.ai.LocalCommandRouter
import com.example.ai.VoiceRuleAction
import com.example.data.apps.InstalledAppInfo
import com.example.data.local.AutomationRule
import org.junit.Assert.*
import org.junit.Test

class LocalCommandRouterTest {
    private val apps = listOf(
        InstalledAppInfo("org.telegram", "Telegram", false, null),
        InstalledAppInfo("com.wireguard", "WireGuard", true, null)
    )
    private val rule = AutomationRule(ruleName = "تيليغرام", targetAppPackages = listOf("org.telegram"), vpnAppPackage = "com.wireguard", vpnAppLabel = "WireGuard")

    @Test fun dialectDraft() {
        assertEquals("com.wireguard", LocalCommandRouter.draft("لما افتح تيليغرام شغل وايرغارد", apps)?.selectedVpnApp?.packageName)
    }
    @Test fun unknownVpnNotSubstituted() {
        assertNull(LocalCommandRouter.draft("لما افتح تيليغرام شغل بروتون", apps))
    }
    @Test fun exactRuleAndAction() {
        assertEquals(VoiceRuleAction.CONNECT, LocalCommandRouter.interpret("شغّل اختصار تيليغرام", listOf(rule), apps)?.ruleAction)
        assertNull(LocalCommandRouter.interpret("لا تشغل اختصار تيليغرام", listOf(rule), apps))
        assertNull(LocalCommandRouter.interpret("شغل اختصار مجهول", listOf(rule), apps))
    }
}
