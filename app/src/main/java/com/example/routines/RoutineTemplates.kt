package com.example.routines

import java.util.Calendar

/** A ready-made routine the user can add with one tap and then edit, like Apple's Gallery. */
data class RoutineTemplate(
    val id: String,
    val iconKey: String,
    val nameAr: String,
    val nameEn: String,
    val descAr: String,
    val descEn: String,
    private val routine: Routine
) {
    fun name(arabic: Boolean) = if (arabic) nameAr else nameEn
    fun description(arabic: Boolean) = if (arabic) descAr else descEn

    /** A fresh copy with its own id, named in the chosen language. */
    fun instantiate(arabic: Boolean): Routine =
        routine.copy(id = java.util.UUID.randomUUID().toString(), name = name(arabic))
}

object RoutineTemplates {
    private val weekdays = setOf(
        Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY
    )

    val all: List<RoutineTemplate> = listOf(
        RoutineTemplate(
            id = "bedtime", iconKey = "moon",
            nameAr = "وضع النوم", nameEn = "Bedtime",
            descAr = "عند 11 مساءً: عدم الإزعاج، سطوع منخفض، صوت هادئ",
            descEn = "At 11 PM: Do Not Disturb, dim screen, quiet volume",
            routine = Routine(
                name = "", iconKey = "moon",
                triggers = listOf(RoutineTrigger.TimeOfDay(23, 0)),
                actions = listOf(
                    RoutineAction.SetDnd(true),
                    RoutineAction.SetBrightness(10),
                    RoutineAction.SetMediaVolume(20)
                )
            )
        ),
        RoutineTemplate(
            id = "morning", iconKey = "sun",
            nameAr = "صباح الخير", nameEn = "Good morning",
            descAr = "عند 7 صباحاً: إلغاء عدم الإزعاج وسطوع تلقائي",
            descEn = "At 7 AM: turn off Do Not Disturb, automatic brightness",
            routine = Routine(
                name = "", iconKey = "sun",
                triggers = listOf(RoutineTrigger.TimeOfDay(7, 0)),
                actions = listOf(
                    RoutineAction.SetDnd(false),
                    RoutineAction.SetBrightness(0),
                    RoutineAction.SetMediaVolume(50)
                )
            )
        ),
        RoutineTemplate(
            id = "low_battery", iconKey = "battery",
            nameAr = "بطارية منخفضة", nameEn = "Low battery",
            descAr = "عند 20%: توفير الطاقة، سطوع منخفض، مهلة شاشة قصيرة",
            descEn = "At 20%: battery saver, dim screen, short screen timeout",
            routine = Routine(
                name = "", iconKey = "battery",
                triggers = listOf(RoutineTrigger.BatteryBelow(20)),
                conditions = listOf(RoutineCondition.NotCharging),
                actions = listOf(
                    RoutineAction.BatterySaver(true),
                    RoutineAction.SetBrightness(25),
                    RoutineAction.SetScreenTimeout(15),
                    RoutineAction.ShowNotification("VpnFlow", "Battery saver on")
                )
            )
        ),
        RoutineTemplate(
            id = "charging_desk", iconKey = "plug",
            nameAr = "أثناء الشحن", nameEn = "While charging",
            descAr = "عند توصيل الشاحن: مهلة شاشة أطول، وتعود الإعدادات عند الفصل",
            descEn = "On charger: longer screen timeout, restored when unplugged",
            routine = Routine(
                name = "", iconKey = "plug", revertWhenEnds = true,
                triggers = listOf(RoutineTrigger.ChargerConnected),
                actions = listOf(RoutineAction.SetScreenTimeout(120), RoutineAction.SetBrightness(40))
            )
        ),
        RoutineTemplate(
            id = "headphones", iconKey = "headphones",
            nameAr = "سماعات", nameEn = "Headphones",
            descAr = "عند توصيل السماعات: صوت وسط، ويعود الصوت عند الفصل",
            descEn = "When plugged in: medium volume, restored when removed",
            routine = Routine(
                name = "", iconKey = "headphones", revertWhenEnds = true,
                triggers = listOf(RoutineTrigger.HeadphonesConnected),
                actions = listOf(RoutineAction.SetMediaVolume(40))
            )
        ),
        RoutineTemplate(
            id = "car", iconKey = "car",
            nameAr = "في السيارة", nameEn = "In the car",
            descAr = "عند اتصال بلوتوث: صوت عالٍ وسطوع تلقائي، ويعود كل شيء عند الفصل",
            descEn = "On Bluetooth connect: loud volume, auto brightness, restored on disconnect",
            routine = Routine(
                name = "", iconKey = "car", revertWhenEnds = true,
                triggers = listOf(RoutineTrigger.BluetoothConnected(null)),
                actions = listOf(RoutineAction.SetMediaVolume(80), RoutineAction.SetBrightness(0))
            )
        ),
        RoutineTemplate(
            id = "focus", iconKey = "focus",
            nameAr = "تركيز 10 دقائق", nameEn = "Focus 10 min",
            descAr = "عدم الإزعاج لعشر دقائق ثم اهتزاز وتنبيه",
            descEn = "Do Not Disturb for ten minutes, then a buzz and a notice",
            routine = Routine(
                name = "", iconKey = "focus",
                triggers = listOf(RoutineTrigger.Manual),
                actions = listOf(
                    RoutineAction.SetDnd(true),
                    RoutineAction.Wait(600),
                    RoutineAction.SetDnd(false),
                    RoutineAction.Vibrate(400),
                    RoutineAction.ShowNotification("VpnFlow", "Focus session finished")
                )
            )
        ),
        RoutineTemplate(
            id = "quick_clean", iconKey = "broom",
            nameAr = "تنظيف سريع", nameEn = "Quick clean",
            descAr = "يوقف تطبيقات الخلفية ويمسح كاش التطبيق، بضغطة واحدة",
            descEn = "Stops background apps and clears this app's cache in one tap",
            routine = Routine(
                name = "", iconKey = "broom",
                triggers = listOf(RoutineTrigger.Manual),
                actions = listOf(
                    RoutineAction.FreeMemory,
                    RoutineAction.ClearOwnCache,
                    RoutineAction.ShowNotification("VpnFlow", "Quick clean finished")
                )
            )
        ),
        RoutineTemplate(
            id = "weekly_security", iconKey = "shield",
            nameAr = "فحص أمان أسبوعي", nameEn = "Weekly security check",
            descAr = "كل جمعة 10 صباحاً: فحص أمان للجهاز مع إشعار بالنتيجة",
            descEn = "Every Friday 10 AM: device security check with a result notice",
            routine = Routine(
                name = "", iconKey = "shield",
                triggers = listOf(RoutineTrigger.TimeOfDay(10, 0, setOf(Calendar.FRIDAY))),
                actions = listOf(RoutineAction.SecurityScan)
            )
        ),
        RoutineTemplate(
            id = "shake_torch", iconKey = "flashlight",
            nameAr = "هزّ للكشاف", nameEn = "Shake for flashlight",
            descAr = "هزّ الهاتف لتشغيل أو إطفاء الكشاف",
            descEn = "Shake the phone to toggle the flashlight",
            routine = Routine(
                name = "", iconKey = "flashlight",
                triggers = listOf(RoutineTrigger.Shake),
                actions = listOf(RoutineAction.Flashlight(2))
            )
        ),
        RoutineTemplate(
            id = "work_days", iconKey = "work",
            nameAr = "أيام العمل", nameEn = "Work days",
            descAr = "أحد إلى خميس 8 صباحاً: صوت الرنين هادئ ومهلة شاشة قصيرة",
            descEn = "Sun-Thu 8 AM: calm ringer and short screen timeout",
            routine = Routine(
                name = "", iconKey = "work",
                triggers = listOf(RoutineTrigger.TimeOfDay(8, 0, weekdays)),
                actions = listOf(RoutineAction.SetRingVolume(30), RoutineAction.SetScreenTimeout(30))
            )
        )
    )
}
