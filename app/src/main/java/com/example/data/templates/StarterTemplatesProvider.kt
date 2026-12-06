package com.example.data.templates

import com.example.data.apps.InstalledAppInfo
import com.example.data.local.AutomationRule
import com.example.data.local.NotificationRuleEntity
import com.example.data.local.TriggerType
import com.example.data.local.VpnExecutionStrategy

data class StarterTemplateItem(
    val id: String,
    val titleAr: String,
    val titleEn: String,
    val descriptionAr: String,
    val descriptionEn: String,
    val categoryAr: String,
    val categoryEn: String,
    val isNotificationTemplate: Boolean = false,
    val appHints: List<String> = emptyList(),
    val buildAutomationRule: (matchedTargets: List<String>, vpnApp: InstalledAppInfo?) -> AutomationRule? = { _, _ -> null },
    val buildNotificationRule: () -> NotificationRuleEntity? = { null }
)

object StarterTemplatesProvider {

    fun buildEditableDraft(
        template: StarterTemplateItem,
        apps: List<InstalledAppInfo>,
        isArabic: Boolean
    ): AutomationRule? {
        val targets = apps.filter { app ->
            !app.isLikelyVpn && template.appHints.any { hint ->
                app.label.contains(hint, ignoreCase = true) || app.packageName.contains(hint, ignoreCase = true)
            }
        }.map { it.packageName }
        val draft = template.buildAutomationRule(targets, null) ?: return null
        val vpn = if (draft.vpnAppPackage.isNotBlank()) apps.filter { it.isLikelyVpn }.singleOrNull() else null
        return draft.copy(
            ruleName = if (isArabic) template.titleAr else template.titleEn,
            targetAppPackages = targets,
            vpnAppPackage = vpn?.packageName.orEmpty(),
            vpnAppLabel = vpn?.label.orEmpty()
        )
    }

    fun getTemplates(): List<StarterTemplateItem> = listOf(
        StarterTemplateItem(
            id = "tpl_study_mode",
            titleAr = "وضع الدراسة",
            titleEn = "Study mode",
            descriptionAr = "اختصار يدوي يضبط السطوع على 35٪ وصوت الوسائط على 20٪ ويفعّل عدم الإزعاج.",
            descriptionEn = "Manual shortcut for 35% brightness, 20% media volume and Do Not Disturb.",
            categoryAr = "الأوضاع",
            categoryEn = "Modes",
            buildAutomationRule = { _, _ ->
                AutomationRule(
                    ruleName = "Study mode",
                    triggerType = TriggerType.MANUAL_SHORTCUT.key,
                    targetAppPackages = emptyList(),
                    vpnAppPackage = "",
                    vpnAppLabel = "",
                    targetBrightnessPercent = 35,
                    targetMediaVolumePercent = 20,
                    enableDndOnOpen = true
                )
            }
        ),
        StarterTemplateItem(
            id = "tpl_evening_mode",
            titleAr = "تهيئة المساء",
            titleEn = "Evening wind-down",
            descriptionAr = "كل يوم الساعة 10 مساءً، يخفض سطوع الشاشة وصوت الوسائط.",
            descriptionEn = "Lowers display brightness and media volume every day at 10 p.m.",
            categoryAr = "الأوضاع",
            categoryEn = "Modes",
            buildAutomationRule = { _, _ ->
                AutomationRule(
                    ruleName = "Evening wind-down",
                    triggerType = TriggerType.SCHEDULED_TIME.key,
                    scheduledHour = 22,
                    scheduledMinute = 0,
                    targetAppPackages = emptyList(),
                    vpnAppPackage = "",
                    vpnAppLabel = "",
                    autoRestoreState = false,
                    targetBrightnessPercent = 20,
                    targetMediaVolumePercent = 15
                )
            }
        ),
        StarterTemplateItem(
            id = "tpl_charging_mode",
            titleAr = "روتين الشحن",
            titleEn = "Charging routine",
            descriptionAr = "يخفّض السطوع وصوت الوسائط عند توصيل الشاحن.",
            descriptionEn = "Lowers brightness and media volume when power is connected.",
            categoryAr = "الأوضاع",
            categoryEn = "Modes",
            buildAutomationRule = { _, _ ->
                AutomationRule(
                    ruleName = "Charging routine",
                    triggerType = TriggerType.POWER_CONNECTED.key,
                    targetAppPackages = emptyList(),
                    vpnAppPackage = "",
                    vpnAppLabel = "",
                    autoRestoreState = false,
                    targetBrightnessPercent = 30,
                    targetMediaVolumePercent = 25
                )
            }
        ),
        StarterTemplateItem(
            id = "tpl_telegram_vpn",
            titleAr = "حماية تيليغرام وتيك توك بالـ VPN",
            titleEn = "Telegram & TikTok VPN Shield",
            descriptionAr = "يشغّل الـ VPN تلقائياً عند فتح تيليغرام أو تيك توك ويفصله بعد 1.5 ثانية من الخروج مع تفعيل الزر العائم.",
            descriptionEn = "Auto-connects VPN when opening Telegram or TikTok and disconnects 1.5s after closing, with floating quick menu.",
            categoryAr = "أتمتة VPN",
            categoryEn = "VPN Automation",
            appHints = listOf("telegram", "tiktok"),
            buildAutomationRule = { targets, vpn ->
                val targetList = targets.ifEmpty { listOf("org.telegram.messenger") }
                AutomationRule(
                    ruleName = "حماية تيليغرام بالـ VPN",
                    targetAppPackages = targetList,
                    vpnAppPackage = vpn?.packageName ?: "com.wireguard.android",
                    vpnAppLabel = vpn?.label ?: "VPN",
                    connectOnOpen = true,
                    disconnectOnClose = true,
                    autoReturnToTarget = true,
                    delayMs = 1500L,
                    strategy = VpnExecutionStrategy.SMART_UI_CLICK,
                    autoRestoreState = true,
                    showFloatingBubble = true,
                    floatingQuickReplyText = "أهلاً! سأرد عليك حالاً."
                )
            }
        ),
        StarterTemplateItem(
            id = "tpl_reading_autorestore",
            titleAr = "وضع القراءة والفيديو (الوضع العكسي)",
            titleEn = "Reading & Video Auto-Restore",
            descriptionAr = "يرفع السطوع إلى 90% ويشغّل عدم الإزعاج عند فتح يوتيوب، ثم يعيدهما لحالتهما السابقة تلقائياً عند الخروج.",
            descriptionEn = "Sets brightness to 90% & enables DND on YouTube, automatically restoring previous settings on exit.",
            categoryAr = "الوضع العكسي",
            categoryEn = "Auto-Restore",
            appHints = listOf("youtube", "netflix", "kindle"),
            buildAutomationRule = { targets, vpn ->
                val targetList = targets.ifEmpty { listOf("com.google.android.youtube") }
                AutomationRule(
                    ruleName = "وضع القراءة والفيديو",
                    targetAppPackages = targetList,
                    vpnAppPackage = vpn?.packageName ?: "",
                    vpnAppLabel = vpn?.label ?: "No VPN",
                    connectOnOpen = false,
                    disconnectOnClose = false,
                    autoReturnToTarget = false,
                    delayMs = 1200L,
                    strategy = VpnExecutionStrategy.SMART_UI_CLICK,
                    autoRestoreState = true,
                    targetBrightnessPercent = 90,
                    enableDndOnOpen = true,
                    showFloatingBubble = false
                )
            }
        ),
        StarterTemplateItem(
            id = "tpl_gaming_focus",
            titleAr = "وضع الألعاب والتركيز",
            titleEn = "Gaming focus",
            descriptionAr = "يفعّل عدم الإزعاج ويرفع صوت الوسائط إلى 80% مع إظهار القائمة العائمة، ويستعيد كل الإعدادات بعد الإغلاق.",
            descriptionEn = "Enables DND, sets media volume to 80%, shows quick floating bubble, and restores state on exit.",
            categoryAr = "الألعاب",
            categoryEn = "Gaming",
            appHints = listOf("pubg", "cod", "roblox", "minecraft", "freefire"),
            buildAutomationRule = { targets, vpn ->
                val targetList = targets.ifEmpty { listOf("com.tencent.ig") }
                AutomationRule(
                    ruleName = "وضع الألعاب الذكي",
                    targetAppPackages = targetList,
                    vpnAppPackage = vpn?.packageName ?: "",
                    vpnAppLabel = vpn?.label ?: "No VPN",
                    connectOnOpen = vpn != null,
                    disconnectOnClose = vpn != null,
                    autoReturnToTarget = true,
                    delayMs = 2000L,
                    strategy = VpnExecutionStrategy.SMART_UI_CLICK,
                    autoRestoreState = true,
                    enableDndOnOpen = true,
                    targetMediaVolumePercent = 80,
                    showFloatingBubble = true
                )
            }
        ),
        StarterTemplateItem(
            id = "tpl_otp_extractor",
            titleAr = "مستخرج أكواد التحقق التلقائي (OTP)",
            titleEn = "Auto OTP Code Extractor",
            descriptionAr = "يلتقط رموز التحقق (4-6 أرقام) من الرسائل أو واتساب أو تيليغرام وينسخها للحافظة تلقائياً.",
            descriptionEn = "Intercepts 4-6 digit verification codes from SMS, WhatsApp, or Telegram and copies them to clipboard.",
            categoryAr = "الإشعارات",
            categoryEn = "Notifications",
            isNotificationTemplate = true,
            buildNotificationRule = {
                NotificationRuleEntity(
                    ruleName = "نسخ أكواد OTP تلقائياً",
                    sourceAppPackage = "*",
                    isEnabled = false,
                    keywordOrRegex = "\\b\\d{4,6}\\b",
                    extractOtpToClipboard = true,
                    autoReplyEnabled = false,
                    useGeminiSmartReply = false,
                    staticReplyTemplate = ""
                )
            }
        ),
        StarterTemplateItem(
            id = "tpl_smart_autoreply",
            titleAr = "الرد التلقائي أثناء القيادة أو الدراسة",
            titleEn = "Driving / study auto-reply",
            descriptionAr = "يرسل ردًا ثابتًا على إشعارات الرسائل التي تدعم الرد المباشر.",
            descriptionEn = "Sends a fixed reply to message notifications that support direct replies.",
            categoryAr = "رد تلقائي",
            categoryEn = "Auto-Reply",
            isNotificationTemplate = true,
            buildNotificationRule = {
                NotificationRuleEntity(
                    ruleName = "الرد التلقائي أثناء الانشغال",
                    sourceAppPackage = "*",
                    isEnabled = false,
                    keywordOrRegex = "",
                    extractOtpToClipboard = false,
                    autoReplyEnabled = true,
                    useGeminiSmartReply = false,
                    staticReplyTemplate = "أنا مشغول حالياً بالقيادة أو الدراسة، سأتواصل معك قريباً."
                )
            }
        )
    )
}
