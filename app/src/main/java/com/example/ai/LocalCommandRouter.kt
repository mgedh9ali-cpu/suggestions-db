package com.example.ai

import com.example.data.apps.InstalledAppInfo
import com.example.data.local.AutomationRule
import com.example.data.local.VpnExecutionStrategy

/** Local, deterministic and deliberately conservative; never guesses an installed package. */
object LocalCommandRouter {
    private fun norm(s: String) = s.lowercase()
        .replace(Regex("[\\u064B-\\u065F\\u0640]"), "")
        .replace(Regex("[أإآ]"), "ا").replace('ى', 'ي').replace('ة', 'ه')
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    private fun has(s: String, term: String) = " $s ".contains(" ${norm(term)} ")
    private fun blocked(s: String) = listOf("لا", "مو", "مش", "ما", "كيف", "ليش", "هل", "not", "don't", "how", "why").any { has(s,it) }
    private val aliases = mapOf("telegram" to listOf("تيليغرام","تلغرام","تليجرام","تلجرام"), "tiktok" to listOf("تيك توك","تيكتوك"), "whatsapp" to listOf("واتساب","واتس اب"), "instagram" to listOf("انستغرام","انستقرام"), "youtube" to listOf("يوتيوب"), "wireguard" to listOf("وايرغارد","واير غارد"), "proton vpn" to listOf("بروتون","بروتون في بي ان"))
    private fun mentioned(text: String, app: InstalledAppInfo): Boolean =
        has(text, app.label) || has(text, app.packageName) ||
            aliases[norm(app.label)]?.any { has(text,it) } == true

    fun draft(raw: String, apps: List<InstalledAppInfo>): GeneratedRuleDraft? {
        val s = norm(raw)
        if (blocked(s) || !listOf("لما", "عندما", "اذا", "when").any { has(s,it) }) return null
        if (!listOf("vpn", "في بي ان", "وايرغارد", "واير غارد", "بروتون", "wireguard").any { has(s,it) }) return null
        val targets = apps.filter { !it.isLikelyVpn && mentioned(s,it) }.distinctBy { it.packageName }
        val vpns = apps.filter { it.isLikelyVpn }
        val explicit = vpns.filter { mentioned(s,it) }
        val vpn = explicit.singleOrNull() ?: return null
        if (targets.size != 1) return null
        val target = targets.single()
        return GeneratedRuleDraft("${target.label} VPN", targets, emptyList(), vpn, true,
            listOf("اغلق", "سكر", "اطلع", "close", "exit").any { has(s,it) }, true, 1500,
            VpnExecutionStrategy.SMART_UI_CLICK, "مسودة: تشغيل ${vpn.label} عند فتح ${target.label}")
    }

    fun interpret(raw: String, rules: List<AutomationRule>, apps: List<InstalledAppInfo>): VoiceAutomationInterpretation? {
        val s = norm(raw)
        if (blocked(s)) return null
        draft(raw, apps)?.let {
            return VoiceAutomationInterpretation(VoiceCommandIntentType.CREATE_RULE, "", VoiceRuleAction.TOGGLE, it, true, false, null, "")
        }
        val actions = mapOf(
            VoiceRuleAction.ENABLE to listOf("فعل", "enable"),
            VoiceRuleAction.DISABLE to listOf("عطل", "disable"),
            VoiceRuleAction.CONNECT to listOf("شغل", "شغّل", "وصل", "connect", "start"),
            VoiceRuleAction.DISCONNECT to listOf("وقف", "اطفي", "افصل", "disconnect", "stop")
        ).filterValues { words -> words.any { has(s,it) } }.keys
        if (actions.size != 1 || !listOf("اختصار","روتين","rule","shortcut").any { has(s,it) }) return null
        val rule = rules.filter { it.ruleName.isNotBlank() && has(s,it.ruleName) }.singleOrNull() ?: return null
        return VoiceAutomationInterpretation(VoiceCommandIntentType.TRIGGER_RULE, rule.ruleName, actions.single(), null, true, false, null, "")
    }
}
