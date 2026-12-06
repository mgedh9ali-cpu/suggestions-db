package com.example.ai

import com.example.data.apps.InstalledAppInfo
import com.example.data.local.VpnExecutionStrategy
import java.util.Locale

/** Builds app-open routine drafts for a limited set of explicit actions. */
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
        "لا تشغل", "ما تشغل", "ما بدي يشغل", "do not connect", "don't connect", "disable vpn",
        "لا تفعل", "ما تفعل", "اطفي عدم الازعاج", "الغاء عدم الازعاج", "turn off do not disturb",
        "لا ترفع", "لا تخفض", "فلاش", "flashlight"
    )
    private val brightnessTerms = listOf("سطوع", "السطوع", "والسطوع", "brightness")
    private val volumeTerms = listOf("صوت", "الصوت", "والصوت", "صوت الوسائط", "وصوت الوسائط", "media volume", "volume")
    private val dndTerms = listOf(
        "فعل عدم الازعاج", "شغل عدم الازعاج", "وفعل عدم الازعاج", "وشغل عدم الازعاج",
        "enable do not disturb", "turn on do not disturb"
    )

    private fun percent(text: String, terms: List<String>): Int? {
        val values = terms.flatMap { term ->
            Regex(" ${Regex.escape(term)} (?:الى |ل |على |to |at |ل)?([0-9]{1,3})(?= )")
                .findAll(text).mapNotNull { it.groupValues[1].toIntOrNull() }.toList()
        }.distinct()
        return values.singleOrNull()?.takeIf { it in 0..100 }
    }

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
        val requiresVpn = !mentions(text, "بدون vpn") && !mentions(text, "without vpn") &&
            (vpnNames.any { mentions(text, it) } || namedVpns.isNotEmpty())
        val brightness = percent(text, brightnessTerms)
        val volume = percent(text, volumeTerms)
        val dnd = dndTerms.any { mentions(text, it) }
        if (brightnessTerms.any { mentions(text, it) } && brightness == null) return null
        if (volumeTerms.any { mentions(text, it) } && volume == null) return null
        if ((mentions(text, "عدم الازعاج") || mentions(text, "do not disturb")) && !dnd) return null
        if (!requiresVpn && brightness == null && volume == null && !dnd) return null
        if (opening.none { mentions(text, it) }) return null

        val knownMatches = knownApps.filter { app -> app.aliases.any { mentions(text, it) } || mentions(text, app.packageName) }
        val requestedPackages = knownMatches.map { it.packageName }.toSet()
        val targets = installedApps.filter { app ->
            !app.isLikelyVpn && (app.packageName in requestedPackages || mentions(text, app.label) || mentions(text, app.packageName))
        }.distinctBy { it.packageName }
        val installedPackages = targets.map { it.packageName }.toSet()
        val missing = knownMatches.filter { it.packageName !in installedPackages }.map { it.label }
        if (targets.isEmpty() && missing.isEmpty()) return null

        val selected = if (!requiresVpn) null else if (namedVpns.isNotEmpty()) namedVpns.singleOrNull() else vpns.singleOrNull()
        val disconnect = requiresVpn && exiting.any { mentions(text, it) } && keepConnected.none { mentions(text, it) }
        val preview = when {
            !requiresVpn && arabic -> "يطبّق الإجراءات المذكورة عند فتح التطبيق ويعيد الإعدادات عند الخروج."
            !requiresVpn -> "Applies the displayed settings on app open and restores them on exit."
            disconnect && arabic -> "يشغّل VPN عند فتح أحد التطبيقات المحددة ويفصله عند الخروج منها."
            disconnect -> "Connects the VPN when a selected app opens and disconnects when you leave the selected apps."
            arabic -> "يشغّل VPN عند فتح أحد التطبيقات المحددة."
            else -> "Connects the VPN when a selected app opens."
        }

        return GeneratedRuleDraft(
            ruleName = if (requiresVpn) {
                if (arabic) "VPN عند فتح التطبيقات" else "VPN on app open"
            } else {
                if (arabic) "إعدادات عند فتح التطبيقات" else "Settings on app open"
            },
            matchedTargetApps = targets,
            unmatchedTargetHints = missing,
            selectedVpnApp = selected,
            connectOnOpen = requiresVpn,
            disconnectOnClose = disconnect,
            autoReturnToTarget = requiresVpn,
            delayMs = 500,
            strategy = VpnExecutionStrategy.SMART_UI_CLICK,
            explanation = preview,
            brightnessPercent = brightness,
            mediaVolumePercent = volume,
            enableDnd = dnd,
            requiresVpn = requiresVpn
        )
    }

    private fun mentions(text: String, name: String): Boolean {
        val term = normalize(name)
        return term.length >= 3 && text.contains(" $term ")
    }

    private fun normalize(text: String): String = text.lowercase(Locale.ROOT)
        .map { ch -> Character.digit(ch, 10).takeIf { it >= 0 }?.digitToChar() ?: ch }.joinToString("")
        .replace(diacritics, "")
        .replace(Regex("[أإآٱ]"), "ا")
        .replace('ة', 'ه')
        .replace('ى', 'ي')
        .replace(punctuationDots, " ")
        .replace(separators, " ")
        .trim(' ', '.')
}
