package com.example.ai

import com.example.data.apps.InstalledAppInfo
import com.example.data.local.VpnExecutionStrategy
import java.util.Locale

/** Builds only app-open VPN drafts. The user reviews the apps and chooses the VPN before saving. */
internal object LocalVpnRuleParser {
    private data class AppNames(val packageName: String, val label: String, val aliases: List<String>)

    private val knownApps = listOf(
        AppNames("com.openai.chatgpt", "ChatGPT", listOf("chatgpt", "chat gpt", "شات جي بي تي", "تشات جي بي تي", "جي بي تي", "شات جي بيتي", "شات جبت", "شات جيبيتي")),
        AppNames("com.anthropic.claude", "Claude", listOf("claude", "كلود", "كلاود")),
        AppNames("com.android.vending", "Google Play", listOf("play store", "google play", "جوجل بلاي", "غوغل بلاي", "غوغل بلي", "جوجل بلي", "متجر بلاي", "قوقل بلاي"))
    )
    private val vpnNames = listOf("vpn", "في بي ان", "في بي إن", "شبكه افتراضيه")
    private val opening = listOf("افتح", "فتح", "يفتح", "بفتح", "open", "opens", "opening", "launch", "launches")
    private val exiting = listOf("اطلع", "بطلع", "اخرج", "بخرج", "خروج", "اغلق", "اسكر", "سكر", "اطفي", "اغلاق", "close", "closes", "closing", "exit", "leave")
    private val keepConnected = listOf("لا يفصل", "ما يفصل", "لا يطلع", "ما يطلع", "خليه شغال", "يبقى شغال", "keep connected", "do not disconnect", "don't disconnect")
    private val incompatibleRequests = listOf(
        "لا تشغل", "ما تشغل", "ما بدي يشغل", "بدون vpn", "do not connect", "don't connect", "disable vpn",
        "السطوع", "عدم الازعاج", "صامت", "الصوت", "brightness", "volume", "do not disturb", "flashlight"
    )
    private val punctuationDots = Regex("(?<![a-z0-9])\\.|\\.(?![a-z0-9])")
    private val diacritics = Regex("[\\p{M}ـ]")
    private val separators = Regex("[^\\p{L}\\p{N}.']+")

    fun parse(description: String, installedApps: List<InstalledAppInfo>, arabic: Boolean): GeneratedRuleDraft? {
        val text = " ${normalize(description)} "
        if (incompatibleRequests.any { mentions(text, it) }) return null
        val vpns = installedApps.filter { it.isLikelyVpn }
        val namedVpns = vpns.filter { app ->
            mentions(text, app.packageName) ||
                (normalize(app.label) !in vpnNames.map(::normalize) && mentions(text, app.label))
        }
        if (vpnNames.none { mentions(text, it) } && namedVpns.isEmpty()) return null
        if (opening.none { mentions(text, it) }) return null

        val knownMatches = knownApps.filter { app -> app.aliases.any { mentions(text, it) } || mentions(text, app.packageName) }
        val requestedPackages = knownMatches.map { it.packageName }.toSet()
        val targets = installedApps.filter { app ->
            !app.isLikelyVpn && (app.packageName in requestedPackages || mentions(text, app.label) || mentions(text, app.packageName))
        }.distinctBy { it.packageName }
        val installedPackages = targets.map { it.packageName }.toSet()
        val missing = knownMatches.filter { it.packageName !in installedPackages }.map { it.label }
        if (targets.isEmpty() && missing.isEmpty()) return null

        val selected = if (namedVpns.isNotEmpty()) namedVpns.singleOrNull() else vpns.singleOrNull()
        val disconnect = exiting.any { mentions(text, it) } && keepConnected.none { mentions(text, it) }
        val preview = when {
            disconnect && arabic -> "يشغّل VPN عند فتح أحد التطبيقات المحددة ويفصله عند الخروج منها."
            disconnect -> "Connects the VPN when a selected app opens and disconnects when you leave the selected apps."
            arabic -> "يشغّل VPN عند فتح أحد التطبيقات المحددة."
            else -> "Connects the VPN when a selected app opens."
        }

        return GeneratedRuleDraft(
            ruleName = if (arabic) "VPN عند فتح التطبيقات" else "VPN on app open",
            matchedTargetApps = targets,
            unmatchedTargetHints = missing,
            selectedVpnApp = selected,
            connectOnOpen = true,
            disconnectOnClose = disconnect,
            autoReturnToTarget = true,
            delayMs = 500,
            strategy = VpnExecutionStrategy.SMART_UI_CLICK,
            explanation = preview
        )
    }

    private fun mentions(text: String, name: String): Boolean {
        val term = normalize(name)
        return term.length >= 3 && text.contains(" $term ")
    }

    private fun normalize(text: String): String = text.lowercase(Locale.ROOT)
        .replace(diacritics, "")
        .replace(Regex("[أإآٱ]"), "ا")
        .replace('ة', 'ه')
        .replace('ى', 'ي')
        .replace(punctuationDots, " ")
        .replace(separators, " ")
        .trim(' ', '.')
}
