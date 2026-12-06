package com.example

import com.example.ai.LocalVpnRuleParser
import com.example.data.apps.InstalledAppInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalVpnRuleParserTest {
    private val chatGpt = InstalledAppInfo("com.openai.chatgpt", "ChatGPT", false, null)
    private val claude = InstalledAppInfo("com.anthropic.claude", "Claude", false, null)
    private val playStore = InstalledAppInfo("com.android.vending", "Google Play Store", false, null)
    private val proton = InstalledAppInfo("ch.protonvpn.android", "Proton VPN", true, null)
    private val wireGuard = InstalledAppInfo("com.wireguard.android", "WireGuard", true, null)

    @Test
    fun screenshotDialectSelectsAllThreeAppsAndDisconnectsOnExit() {
        val prompt = "بدي اول ما افتح حكايه جي بي تي او كلود نشغل vpn فورا ولما اطلع كمان يطلع وكمان بدي كمان يشتغل على اول ما افتح تطبيق جوجل بلاي متجر جوجل بلاي"
        val draft = checkNotNull(LocalVpnRuleParser.parse(prompt, listOf(chatGpt, claude, playStore, proton), arabic = true))
        assertEquals(listOf(chatGpt, claude, playStore), draft.matchedTargetApps)
        assertTrue(draft.unmatchedTargetHints.isEmpty())
        assertEquals(proton, draft.selectedVpnApp)
        assertTrue(draft.connectOnOpen)
        assertTrue(draft.disconnectOnClose)
    }

    @Test
    fun multipleVpnAppsRequireChoiceAndMissingAppAppearsInPreview() {
        val draft = checkNotNull(LocalVpnRuleParser.parse(
            "شغّل VPN لما أفتح ChatGPT أو كلود",
            listOf(chatGpt, proton, wireGuard),
            arabic = true
        ))
        assertEquals(listOf(chatGpt), draft.matchedTargetApps)
        assertEquals(listOf("Claude"), draft.unmatchedTargetHints)
        assertNull(draft.selectedVpnApp)
        assertFalse(draft.disconnectOnClose)
    }

    @Test
    fun punctuationWorksWithoutBreakingPackageNames() {
        val draft = checkNotNull(LocalVpnRuleParser.parse(
            "Connect VPN when I open com.openai.chatgpt. Disconnect when I leave.",
            listOf(chatGpt, proton),
            arabic = false
        ))
        assertEquals(listOf(chatGpt), draft.matchedTargetApps)
        assertTrue(draft.disconnectOnClose)
    }

    @Test
    fun localParserDeclinesNegatedOrMixedRequests() {
        val apps = listOf(chatGpt, proton)
        assertNull(LocalVpnRuleParser.parse("لا تشغل VPN لما أفتح ChatGPT", apps, arabic = true))
        assertNull(LocalVpnRuleParser.parse("شغل VPN وارفع السطوع لما أفتح ChatGPT", apps, arabic = true))
    }

    @Test
    fun explicitArabicSettingsCanBeSavedWithoutVpn() {
        val draft = checkNotNull(LocalVpnRuleParser.parse(
            "لما افتح ChatGPT خلي السطوع ٤٠٪ والصوت ٢٥٪ وفعل عدم الازعاج",
            listOf(chatGpt, proton), arabic = true
        ))
        assertEquals(40, draft.brightnessPercent)
        assertEquals(25, draft.mediaVolumePercent)
        assertTrue(draft.enableDnd)
        assertFalse(draft.requiresVpn)
        assertNull(draft.selectedVpnApp)
        assertTrue(draft.canSave)
    }

    @Test
    fun explicitVpnAndKeepConnectedAreRespected() {
        val draft = checkNotNull(LocalVpnRuleParser.parse(
            "Connect WireGuard when I open Google Play and do not disconnect when I leave",
            listOf(playStore, proton, wireGuard),
            arabic = false
        ))
        assertEquals(wireGuard, draft.selectedVpnApp)
        assertFalse(draft.disconnectOnClose)
    }
}
