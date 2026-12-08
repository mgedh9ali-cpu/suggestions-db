package com.example.ui.i18n

import com.example.care.JunkCategory
import com.example.care.SecurityGrade
import com.example.routines.RoutineAction
import com.example.routines.RoutineCondition
import com.example.routines.RoutineTrigger
import java.util.Calendar
import java.util.Locale

/** Text for the Device Care and Routines screens, in Arabic or English. */
class CareText(val ar: Boolean) {
    private fun t(a: String, e: String) = if (ar) a else e

    // ------------------------------------------------------------------ navigation
    val navCare get() = t("العناية", "Care")
    val navRoutines get() = t("الروتينات", "Routines")
    val careTitle get() = t("عناية الجهاز", "Device Care")
    val routinesTitle get() = t("الروتينات والاختصارات", "Routines & Shortcuts")
    val back get() = t("رجوع", "Back")

    val tabSecurity get() = t("الأمان", "Security")
    val tabClean get() = t("التنظيف", "Clean")
    val tabMemory get() = t("الرام", "Memory")
    val tabBattery get() = t("البطارية", "Battery")

    val grant get() = t("منح الصلاحية", "Grant access")
    val cancel get() = t("إلغاء", "Cancel")
    val ok get() = t("حسناً", "OK")
    val refresh get() = t("تحديث", "Refresh")
    val copy get() = t("نسخ", "Copy")
    val copied get() = t("تم النسخ", "Copied")
    val openSettings get() = t("فتح الإعدادات", "Open settings")

    // ------------------------------------------------------------------ security
    val scanFull get() = t("ابدأ الفحص الشامل", "Run full scan")
    val scanning get() = t("جارٍ الفحص…", "Scanning…")
    val scanAgain get() = t("فحص من جديد", "Scan again")
    val scoreLabel get() = t("درجة الأمان", "Security score")
    fun scoreDescription(score: Int) = t("درجة الأمان $score من 100", "Security score $score out of 100")
    fun grade(g: SecurityGrade) = when (g) {
        SecurityGrade.EXCELLENT -> t("ممتاز", "Excellent")
        SecurityGrade.GOOD -> t("جيد", "Good")
        SecurityGrade.FAIR -> t("مقبول", "Fair")
        SecurityGrade.POOR -> t("ضعيف", "Poor")
    }
    fun issuesSummary(n: Int) = if (n == 0) t("لم تُكتشف مشاكل", "No issues found")
    else t("$n أمر يحتاج انتباهك", "$n items need your attention")
    fun appsScanned(n: Int) = t("تم فحص $n تطبيق", "$n apps checked")
    val scanNeverRun get() = t("لم يُجرَ أي فحص بعد", "No scan has been run yet")
    val scanLimits get() = t(
        "هذا فحص للإعدادات والصلاحيات والتطبيقات المثبّتة، وليس مضاد فيروسات: لا يملك قاعدة بيانات برمجيات خبيثة ولا يقرأ شيفرة التطبيقات.",
        "This checks settings, permissions and installed apps. It is not an antivirus: it has no malware database and cannot read app code."
    )
    val fix get() = t("إصلاح", "Fix")
    fun showList(n: Int) = t("عرض القائمة ($n)", "Show list ($n)")
    val hideList get() = t("إخفاء القائمة", "Hide list")
    val uninstall get() = t("إزالة", "Remove")
    val severityCritical get() = t("حرج", "Critical")
    val severityHigh get() = t("مرتفع", "High")
    val severityMedium get() = t("متوسط", "Medium")
    val severityLow get() = t("منخفض", "Low")
    val severityInfo get() = t("معلومة", "Info")

    val tokenTitle get() = t("رمز الأوامر الخارجية", "External command token")
    val tokenBody get() = t(
        "الروابط والاختصارات التي تحمل هذا الرمز تعمل بدون سؤال. أي رابط بدونه يطلب موافقتك أولاً. لا تنشر الرمز علناً.",
        "Links and shortcuts that carry this token run without asking. Any link without it asks you first. Do not post it publicly."
    )
    val tokenRotate get() = t("تجديد الرمز", "Rotate token")
    val tokenRotated get() = t("تم تجديد الرمز وإبطال الروابط القديمة", "Token rotated; old links no longer work")

    private fun reason(code: String) = when (code) {
        "sms" -> t("الرسائل", "SMS")
        "calls" -> t("سجل المكالمات", "call log")
        "microphone" -> t("الميكروفون", "microphone")
        "camera" -> t("الكاميرا", "camera")
        "background_location" -> t("الموقع في الخلفية", "background location")
        "location" -> t("الموقع", "location")
        "contacts" -> t("جهات الاتصال", "contacts")
        "privileged_access" -> t("وصول خاص", "special access")
        "overlay" -> t("الرسم فوق التطبيقات", "draw over apps")
        "install_apps" -> t("تثبيت تطبيقات", "install apps")
        "no_launcher_icon" -> t("بلا أيقونة", "no launcher icon")
        "not_from_store" -> t("من خارج متجر", "not from a store")
        "old_target_sdk" -> t("تطبيق قديم جداً", "very old app")
        "read_screen" -> t("قراءة الشاشة", "read the screen")
        "perform_gestures" -> t("تنفيذ لمسات", "perform taps")
        else -> code
    }

    /** Title and advice for a finding id; [label] is the app name when the finding is about an app. */
    fun finding(id: String, label: String?, evidence: List<String>): Pair<String, String> {
        val name = label ?: ""
        return when (id) {
            "device.no_screen_lock" -> t("لا يوجد قفل للشاشة", "No screen lock") to
                t("أي شخص يمسك هاتفك يفتح كل بياناتك. فعّل رقماً سرياً أو بصمة.", "Anyone holding your phone can open everything. Set a PIN or fingerprint.")
            "device.patch_old" -> t(
                "تحديث الأمان قديم (${evidence.getOrNull(0)}، منذ ${evidence.getOrNull(1)} يوماً)",
                "Security update is old (${evidence.getOrNull(0)}, ${evidence.getOrNull(1)} days ago)"
            ) to t(
                "ثغرات معروفة تبقى مفتوحة. ابحث عن تحديث، وإن توقف التحديث فتجنّب العمليات الحساسة على هذا الجهاز.",
                "Known vulnerabilities stay open. Check for an update; if updates stopped, avoid sensitive logins on this phone."
            )
            "device.usb_debugging" -> t("تصحيح USB مفعّل", "USB debugging is on") to
                t("يسمح لحاسوب موصول بالتحكم بالهاتف. عطّله إن لم تكن بحاجته.", "Lets a connected computer control the phone. Turn it off if you do not need it.")
            "device.wireless_debugging" -> t("التصحيح اللاسلكي مفعّل", "Wireless debugging is on") to
                t("أجهزة على نفس الشبكة قد تحاول الاتصال. عطّله عند الانتهاء.", "Devices on your network may try to connect. Turn it off when finished.")
            "device.developer_options" -> t("خيارات المطوّر مفعّلة", "Developer options are on") to
                t("ليست مشكلة بحد ذاتها، لكن راجع الإعدادات الحساسة داخلها.", "Not a problem by itself, but review the sensitive switches inside.")
            "device.not_encrypted" -> t("التخزين غير مشفّر", "Storage is not encrypted") to
                t("إن فُقد الهاتف يمكن قراءة بياناتك. فعّل التشفير.", "If the phone is lost, your data can be read. Turn encryption on.")
            "device.root_signs" -> t("علامات على صلاحيات الروت", "Signs of root access") to
                t("إن لم تفعّل الروت بنفسك فهذا خطير. وإن فعلت فاحرص ألا يحصل تطبيق على صلاحياته دون علمك: ${evidence.joinToString()}",
                    "If you did not root the phone yourself this is serious. If you did, make sure no app gets root without you knowing: ${evidence.joinToString()}")
            "device.bootloader_unlocked" -> t("محمّل الإقلاع مفتوح", "Bootloader is unlocked") to
                t("شائع على أجهزة شاومي المعدّلة، لكنه يُضعف حماية النظام عند الفقدان.", "Common on modified Xiaomi phones, but it weakens system protection if the phone is lost.")
            "device.test_keys_build" -> t("نظام غير رسمي", "Unofficial system build") to
                t("النظام موقّع بمفاتيح اختبار (روم مخصص). تأكد من مصدره.", "The system is signed with test keys (a custom ROM). Make sure you trust its source.")
            "access.accessibility" -> t("خدمة إمكانية الوصول: $name", "Accessibility service: $name") to
                t("تستطيع قراءة الشاشة والضغط نيابةً عنك (${evidence.joinToString { reason(it) }}). أبقِها فقط إن عرفت سبب حاجتها.",
                    "Can read the screen and tap for you (${evidence.joinToString { reason(it) }}). Keep it only if you know why it needs this.")
            "access.notification_listener" -> t("تقرأ الإشعارات: $name", "Reads notifications: $name") to
                t("ترى كل إشعاراتك بما فيها رموز التحقق.", "Sees all your notifications, including one-time codes.")
            "access.device_admin" -> t("مشرف جهاز: $name", "Device admin: $name") to
                t("تستطيع قفل الهاتف أو مسحه ومنع إزالتها. ألغِ الصلاحية إن لم تعرفها.", "Can lock or wipe the phone and block its own removal. Revoke it if you do not know it.")
            "app.risky_combination" -> t("صلاحيات حساسة: $name", "Sensitive permissions: $name") to
                t("يجمع: ${evidence.joinToString { reason(it) }}", "Combines: ${evidence.joinToString { reason(it) }}")
            "app.debuggable" -> t("نسخة تطوير: $name", "Debug build: $name") to
                t("نسخ التطوير أضعف أمنياً. احذفها إن لم تكن أنت من يطوّرها.", "Debug builds are weaker. Remove it unless you develop it yourself.")
            "app.sideloaded_summary" -> t("${evidence.size} تطبيقاً من خارج المتاجر", "${evidence.size} apps installed outside a store") to
                t("ليست مشكلة بحد ذاتها، لكن راجع القائمة وأزل ما لا تعرفه.", "Not a problem by itself, but review the list and remove what you do not recognize.")
            else -> id to ""
        }
    }

    // ------------------------------------------------------------------ cleaning
    fun storageLine(used: String, total: String, percent: Int) =
        t("المساحة: $used من $total ($percent%)", "Storage: $used of $total ($percent%)")
    val scanFiles get() = t("افحص الملفات غير الضرورية", "Scan for junk files")
    val needFilesAccess get() = t(
        "الفحص يحتاج صلاحية «الوصول إلى كل الملفات». لا يُحذف أي شيء قبل موافقتك على كل فئة.",
        "Scanning needs \"All files access\". Nothing is deleted until you approve each category."
    )
    fun category(c: JunkCategory) = when (c) {
        JunkCategory.TEMP_FILES -> t("ملفات مؤقتة (أقدم من 3 أيام)", "Temporary files (older than 3 days)")
        JunkCategory.THUMBNAILS -> t("ذاكرة الصور المصغّرة", "Thumbnail caches")
        JunkCategory.APK_FILES -> t("ملفات APK المحمّلة", "Downloaded APK files")
        JunkCategory.EMPTY_FOLDERS -> t("مجلدات فارغة", "Empty folders")
        JunkCategory.DUPLICATES -> t("ملفات مكررة (يبقى الأقدم)", "Duplicate files (oldest kept)")
    }
    fun categoryHint(c: JunkCategory) = when (c) {
        JunkCategory.TEMP_FILES -> t("امتدادات tmp وlog وbak وتحميلات غير مكتملة", "tmp, log, bak and unfinished downloads")
        JunkCategory.THUMBNAILS -> t("تُعاد المعاينات تلقائياً عند الحاجة", "Previews are rebuilt when needed")
        JunkCategory.APK_FILES -> t("ملفات التثبيت بعد انتهاء استخدامها", "Install files you no longer need")
        JunkCategory.EMPTY_FOLDERS -> t("لا تحتوي أي ملف", "Contain no files")
        JunkCategory.DUPLICATES -> t("نسخ مطابقة تماماً بالمحتوى", "Byte-for-byte identical copies")
    }
    fun filesCount(n: Int) = t("$n عنصر", "$n items")
    val nothingFound get() = t("لا شيء لتنظيفه هنا", "Nothing to clean here")
    fun deleteSelected(size: String) = t("حذف المحدد ($size)", "Delete selected ($size)")
    val confirmDeleteTitle get() = t("حذف نهائي؟", "Delete permanently?")
    fun confirmDeleteBody(count: Int, size: String) = t(
        "سيُحذف $count عنصراً ($size) نهائياً ولا يمكن التراجع. لن يُحذف شيء خارج التخزين المشترك.",
        "$count items ($size) will be deleted permanently and cannot be recovered. Nothing outside shared storage is touched."
    )
    val confirmDelete get() = t("حذف نهائياً", "Delete permanently")
    val keep get() = t("إبقاء", "Keep")
    fun freed(size: String) = t("تم تحرير $size", "Freed $size")
    fun deleteIssues(n: Int) = t("تعذّر حذف $n عنصر", "$n items could not be deleted")
    fun ownCache(size: String) = t("كاش هذا التطبيق: $size", "This app's cache: $size")
    val clear get() = t("مسح", "Clear")
    val appCachesTitle get() = t("أكبر كاش في التطبيقات", "Biggest app caches")
    val appCachesNote get() = t(
        "أندرويد لا يسمح لتطبيق بمسح كاش تطبيق آخر. اضغط على التطبيق لفتح صفحته وامسح الكاش من هناك.",
        "Android does not let one app clear another app's cache. Tap an app to open its page and clear it there."
    )
    val needUsageAccess get() = t("فعّل «الوصول إلى الاستخدام» لعرض هذه القائمة.", "Turn on \"Usage access\" to see this list.")
    val largeFilesTitle get() = t("أكبر الملفات (للاطلاع فقط)", "Largest files (view only)")
    val installedTag get() = t("مثبّت بالفعل", "already installed")
    fun partialScan() = t("توقف الفحص مبكراً لكثرة الملفات؛ النتائج جزئية.", "The scan stopped early because of the number of files; results are partial.")
    fun scannedFiles(n: Int) = t("تم فحص $n ملف", "$n files scanned")

    // ------------------------------------------------------------------ memory
    fun memoryLine(used: String, total: String, percent: Int) =
        t("الذاكرة: $used من $total ($percent%)", "Memory: $used of $total ($percent%)")
    val memoryHonest get() = t(
        "أندرويد يدير الرام تلقائياً. هذه الأداة تطلب من النظام إيقاف عمليات الخلفية للتطبيقات التي تختارها فقط. الأثر مؤقت، وقد يعيد النظام تشغيلها.",
        "Android manages memory by itself. This tool asks the system to stop background processes of the apps you choose. The effect is temporary and the system may restart them."
    )
    val protectedNote get() = t(
        "لا يُوقف أبداً: الشاشة الرئيسية، لوحة المفاتيح، تطبيقات VPN في قواعدك، تطبيقات الهاتف والرسائل، وما تحميه بنفسك.",
        "Never stopped: the launcher, keyboard, VPN apps used by your rules, phone and SMS apps, and anything you protect."
    )
    fun boostButton(n: Int) = t("أوقف عمليات الخلفية ($n)", "Stop background processes ($n)")
    val boosting get() = t("جارٍ التنفيذ…", "Working…")
    fun boostResult(before: String, after: String, delta: String) =
        t("المتاح قبل: $before، بعد: $after (التغيّر: $delta)", "Available before: $before, after: $after (change: $delta)")
    val candidatesTitle get() = t("تطبيقات يمكن إيقافها", "Apps that can be stopped")
    val noCandidates get() = t("لا توجد تطبيقات مناسبة الآن", "No suitable apps right now")
    val usageUnknown get() = t("فعّل «الوصول إلى الاستخدام» لعرض التطبيقات المستخدمة مؤخراً فقط.", "Turn on \"Usage access\" to list only recently used apps.")
    val protectApp get() = t("حماية من الإيقاف", "Protect from stopping")
    val protectedApp get() = t("محمي", "Protected")
    val selectAll get() = t("تحديد الكل", "Select all")

    // ------------------------------------------------------------------ battery
    fun batteryLine(level: Int, charging: Boolean, temp: String) = t(
        "الشحن $level%${if (charging) " (قيد الشحن)" else ""} · الحرارة $temp°م",
        "Level $level%${if (charging) " (charging)" else ""} · $temp°C"
    )
    val batteryHonest get() = t(
        "لا توجد أداة تُضيف بطارية. هذه توصيات حقيقية مبنية على إعدادات هاتفك واستخدامك اليوم.",
        "No tool can add battery. These are real recommendations based on your settings and today's usage."
    )
    val topAppsTitle get() = t("أكثر التطبيقات استخداماً اليوم", "Most used apps today")
    val xiaomiDoctor get() = t("طبيب بطارية شاومي (التشغيل التلقائي)", "Xiaomi battery doctor (autostart)")
    fun duration(ms: Long): String {
        val minutes = ms / 60_000
        val h = minutes / 60
        val m = minutes % 60
        return if (h > 0) t("$h س $m د", "${h}h ${m}m") else t("$m د", "${m}m")
    }
    fun tip(id: String, evidence: List<String>): Pair<String, String> = when (id) {
        "battery.need_usage_access" -> t("فعّل «الوصول إلى الاستخدام»", "Turn on Usage access") to
            t("بدونه لا يمكن عرض التطبيقات الأكثر استهلاكاً.", "Without it the most used apps cannot be shown.")
        "battery.saver_off_low" -> t("البطارية ${evidence.firstOrNull()}% وتوفير الطاقة مغلق", "Battery ${evidence.firstOrNull()}% and battery saver is off") to
            t("فعّل توفير الطاقة لإطالة الوقت المتبقي.", "Turn battery saver on to stretch the time left.")
        "battery.hot" -> t("الحرارة مرتفعة (${evidence.firstOrNull()}°م)", "Battery is hot (${evidence.firstOrNull()}°C)") to
            t("أوقف الشحن السريع أو الألعاب وانزع الغطاء حتى تبرد.", "Pause fast charging or games and remove the case until it cools.")
        "battery.screen_timeout_long" -> t("مهلة الشاشة ${evidence.firstOrNull()} ثانية", "Screen timeout is ${evidence.firstOrNull()} s") to
            t("الشاشة أكبر مستهلك. 30 ثانية تكفي لمعظم الناس.", "The screen is the biggest drain. 30 seconds is enough for most people.")
        "battery.brightness_high" -> t("السطوع اليدوي مرتفع", "Manual brightness is high") to
            t("جرّب السطوع التلقائي أو خفضه.", "Try adaptive brightness or lower it.")
        "battery.optimization_exempt" -> t("تطبيقات مستثناة من توفير البطارية (${evidence.size})", "Apps exempt from battery optimization (${evidence.size})") to
            t(evidence.joinToString("، "), evidence.joinToString(", "))
        "battery.foreground_service_heavy" -> t("خدمات أمامية تعمل ساعات", "Foreground services running for hours") to
            t(evidence.joinToString("، "), evidence.joinToString(", "))
        else -> id to ""
    }

    // ------------------------------------------------------------------ routines list
    val myRoutines get() = t("روتيناتي", "My routines")
    val noRoutines get() = t("لا توجد روتينات بعد. ابدأ من المعرض أدناه أو أنشئ واحداً.", "No routines yet. Start from the gallery below or create one.")
    val newRoutine get() = t("روتين جديد", "New routine")
    val gallery get() = t("المعرض", "Gallery")
    val add get() = t("إضافة", "Add")
    val run get() = t("تشغيل", "Run")
    val edit get() = t("تعديل", "Edit")
    val delete get() = t("حذف", "Delete")
    val pinShortcut get() = t("تثبيت على الشاشة الرئيسية", "Pin to home screen")
    fun lastRun(whenText: String) = t("آخر تشغيل: $whenText", "Last run: $whenText")
    val neverRun get() = t("لم يُشغَّل بعد", "Never run")
    fun runCount(n: Int) = t("شُغّل $n مرة", "Ran $n times")
    val routineStarted get() = t("بدأ الروتين", "Routine started")
    val routineAdded get() = t("تمت إضافة الروتين", "Routine added")
    val deleteRoutineTitle get() = t("حذف الروتين؟", "Delete routine?")
    fun deleteRoutineBody(name: String) = t("سيُحذف «$name» نهائياً.", "\"$name\" will be deleted permanently.")
    val enginePaused get() = t("محرك الأتمتة متوقف: الروتينات التلقائية لن تعمل حتى تشغّله من الشاشة الرئيسية. التشغيل اليدوي يعمل.",
        "The automation engine is paused: automatic routines will not run until you turn it on from the home screen. Manual runs still work.")
    val accessTitle get() = t("صلاحيات تحتاجها الروتينات", "Access routines need")
    val accessWriteSettings get() = t("تعديل إعدادات النظام (السطوع، مهلة الشاشة)", "Modify system settings (brightness, screen timeout)")
    val accessDnd get() = t("الوصول إلى عدم الإزعاج", "Do Not Disturb access")
    val accessOverlay get() = t("الرسم فوق التطبيقات (لفتح الشاشات من الخلفية)", "Draw over apps (to open screens from the background)")
    val accessExactAlarm get() = t("المنبهات الدقيقة (لتشغيل الوقت بالدقيقة)", "Exact alarms (to run on time to the minute)")
    val accessNotifications get() = t("الإشعارات", "Notifications")
    val accessLocation get() = t("الموقع (لقراءة اسم شبكة الواي فاي)", "Location (to read the Wi-Fi network name)")
    val accessBluetooth get() = t("أجهزة بلوتوث القريبة (لقراءة اسم الجهاز)", "Nearby devices (to read the Bluetooth device name)")
    val accessGranted get() = t("ممنوحة", "Granted")
    val safetyNote get() = t(
        "أندرويد يمنع التطبيقات العادية من تشغيل الواي فاي والبلوتوث والبيانات وحالة الطيران مباشرة؛ لذلك تفتح هذه الخطوات لوحة النظام لتضغط عليها.",
        "Android stops normal apps from switching Wi-Fi, Bluetooth, mobile data or airplane mode directly, so those steps open the system panel for you to tap."
    )

    // ------------------------------------------------------------------ editor
    val editorNew get() = t("روتين جديد", "New routine")
    val editorEdit get() = t("تعديل الروتين", "Edit routine")
    val nameLabel get() = t("اسم الروتين", "Routine name")
    val save get() = t("حفظ", "Save")
    val nameRequired get() = t("اكتب اسماً للروتين", "Enter a routine name")
    val actionsRequired get() = t("أضف خطوة واحدة على الأقل", "Add at least one step")
    val triggersTitle get() = t("متى يبدأ؟ (أي واحد منها)", "When does it start? (any of these)")
    val conditionsTitle get() = t("بشرط (كلها يجب أن تتحقق)", "Only if (all must be true)")
    val actionsTitle get() = t("الخطوات (بالترتيب)", "Steps (in order)")
    val addTrigger get() = t("إضافة محفّز", "Add trigger")
    val addCondition get() = t("إضافة شرط", "Add condition")
    val addAction get() = t("إضافة خطوة", "Add step")
    val remove get() = t("إزالة", "Remove")
    val moveUp get() = t("تحريك لأعلى", "Move up")
    val moveDown get() = t("تحريك لأسفل", "Move down")
    val revertTitle get() = t("استعادة الإعدادات عند انتهاء الحالة", "Restore settings when the situation ends")
    val revertBody get() = t(
        "مثل أوضاع سامسونج: يعيد السطوع والصوت وعدم الإزعاج لما كانت عليه عند فصل الشاحن أو السماعات أو الواي فاي أو البلوتوث أو إغلاق التطبيق.",
        "Like Samsung modes: puts brightness, volume and Do Not Disturb back when the charger, headphones, Wi-Fi, Bluetooth or app ends."
    )
    val revertUnavailable get() = t("يعمل مع محفّزات لها نهاية فقط (الشاحن، السماعات، واي فاي، بلوتوث، فتح تطبيق، وضع الطيران).",
        "Only works with triggers that have an end (charger, headphones, Wi-Fi, Bluetooth, app open, airplane mode).")
    val discardTitle get() = t("تجاهل التغييرات؟", "Discard changes?")
    val discard get() = t("تجاهل", "Discard")
    val keepEditing get() = t("متابعة التعديل", "Keep editing")
    val chooseType get() = t("اختر النوع", "Choose a type")
    val anyNetwork get() = t("أي شبكة", "any network")
    val anyDevice get() = t("أي جهاز", "any device")
    val packageLabel get() = t("اسم الحزمة (مثل org.telegram.messenger)", "Package name (e.g. org.telegram.messenger)")
    val ssidLabel get() = t("اسم الواي فاي (اتركه فارغاً لأي شبكة)", "Wi-Fi name (blank for any)")
    val deviceLabel get() = t("اسم جهاز البلوتوث (فارغ لأي جهاز)", "Bluetooth device name (blank for any)")
    val percentLabel get() = t("النسبة %", "Percent %")
    val secondsLabel get() = t("بالثواني", "Seconds")
    val millisLabel get() = t("بالمللي ثانية", "Milliseconds")
    val textLabel get() = t("النص", "Text")
    val titleLabel get() = t("العنوان", "Title")
    val urlLabel get() = t("الرابط (http أو https)", "Link (http or https)")
    val ruleLabel get() = t("اسم قاعدة VPN", "VPN rule name")
    val hourLabel get() = t("الساعة", "Hour")
    val minuteLabel get() = t("الدقيقة", "Minute")
    val everyDay get() = t("كل يوم", "Every day")
    val daysHint get() = t("اتركها فارغة ليعمل كل يوم", "Leave empty to run every day")
    val chooseApp get() = t("اختر تطبيقاً", "Choose an app")
    val searchApps get() = t("ابحث بالاسم", "Search by name")
    val startLabel get() = t("من", "From")
    val endLabel get() = t("إلى", "To")
    val on get() = t("تشغيل", "On")
    val off get() = t("إيقاف", "Off")
    val toggle get() = t("تبديل", "Toggle")
    val connect get() = t("اتصال", "Connect")
    val disconnect get() = t("قطع الاتصال", "Disconnect")
    val invalidValue get() = t("قيمة غير صحيحة", "Invalid value")

    fun dayName(day: Int): String {
        val map = mapOf(
            Calendar.SUNDAY to t("أحد", "Sun"), Calendar.MONDAY to t("إثنين", "Mon"),
            Calendar.TUESDAY to t("ثلاثاء", "Tue"), Calendar.WEDNESDAY to t("أربعاء", "Wed"),
            Calendar.THURSDAY to t("خميس", "Thu"), Calendar.FRIDAY to t("جمعة", "Fri"),
            Calendar.SATURDAY to t("سبت", "Sat")
        )
        return map[day] ?: "$day"
    }
    private fun days(days: Set<Int>) =
        if (days.isEmpty() || days.size == 7) everyDay else days.sorted().joinToString("، ") { dayName(it) }
    private fun clock(h: Int, m: Int) = String.format(Locale.US, "%02d:%02d", h, m)
    fun minutesToClock(total: Int) = clock(total / 60, total % 60)

    // ---- trigger / condition / action labels
    val triggerTypes: List<Pair<String, String>>
        get() = listOf(
            "time" to t("وقت محدد", "Time of day"),
            "manual" to t("يدوياً (زر أو اختصار)", "Manually (button or shortcut)"),
            "charger_connected" to t("توصيل الشاحن", "Charger connected"),
            "charger_disconnected" to t("فصل الشاحن", "Charger disconnected"),
            "battery_below" to t("البطارية تنزل عن نسبة", "Battery drops below"),
            "wifi_connected" to t("الاتصال بواي فاي", "Connect to Wi-Fi"),
            "wifi_disconnected" to t("قطع الواي فاي", "Disconnect from Wi-Fi"),
            "bt_connected" to t("اتصال بلوتوث", "Bluetooth connected"),
            "bt_disconnected" to t("قطع بلوتوث", "Bluetooth disconnected"),
            "headphones_connected" to t("توصيل سماعات", "Headphones connected"),
            "headphones_disconnected" to t("فصل سماعات", "Headphones disconnected"),
            "app_opened" to t("فتح تطبيق", "App opened"),
            "app_closed" to t("إغلاق تطبيق", "App closed"),
            "screen_unlocked" to t("فتح قفل الشاشة", "Screen unlocked"),
            "airplane_on" to t("تشغيل وضع الطيران", "Airplane mode on"),
            "airplane_off" to t("إيقاف وضع الطيران", "Airplane mode off"),
            "shake" to t("هزّ الهاتف", "Shake the phone")
        )

    fun trigger(tr: RoutineTrigger): String = when (tr) {
        is RoutineTrigger.TimeOfDay -> t("عند ${clock(tr.hour, tr.minute)} (${days(tr.days)})", "At ${clock(tr.hour, tr.minute)} (${days(tr.days)})")
        is RoutineTrigger.AppOpened -> t("عند فتح ${tr.packageName}", "When ${tr.packageName} opens")
        is RoutineTrigger.AppClosed -> t("عند إغلاق ${tr.packageName}", "When ${tr.packageName} closes")
        is RoutineTrigger.WifiConnected -> t("عند الاتصال بواي فاي: ${tr.ssid ?: anyNetwork}", "When Wi-Fi connects: ${tr.ssid ?: anyNetwork}")
        is RoutineTrigger.WifiDisconnected -> t("عند قطع واي فاي: ${tr.ssid ?: anyNetwork}", "When Wi-Fi disconnects: ${tr.ssid ?: anyNetwork}")
        RoutineTrigger.ChargerConnected -> t("عند توصيل الشاحن", "When the charger connects")
        RoutineTrigger.ChargerDisconnected -> t("عند فصل الشاحن", "When the charger disconnects")
        is RoutineTrigger.BatteryBelow -> t("عندما تنزل البطارية عن ${tr.percent}%", "When battery drops below ${tr.percent}%")
        is RoutineTrigger.BluetoothConnected -> t("عند اتصال بلوتوث: ${tr.deviceName ?: anyDevice}", "When Bluetooth connects: ${tr.deviceName ?: anyDevice}")
        is RoutineTrigger.BluetoothDisconnected -> t("عند قطع بلوتوث: ${tr.deviceName ?: anyDevice}", "When Bluetooth disconnects: ${tr.deviceName ?: anyDevice}")
        RoutineTrigger.HeadphonesConnected -> t("عند توصيل السماعات", "When headphones connect")
        RoutineTrigger.HeadphonesDisconnected -> t("عند فصل السماعات", "When headphones disconnect")
        RoutineTrigger.ScreenUnlocked -> t("عند فتح قفل الشاشة", "When the screen is unlocked")
        RoutineTrigger.AirplaneOn -> t("عند تشغيل وضع الطيران", "When airplane mode turns on")
        RoutineTrigger.AirplaneOff -> t("عند إيقاف وضع الطيران", "When airplane mode turns off")
        RoutineTrigger.Shake -> t("عند هزّ الهاتف", "When you shake the phone")
        RoutineTrigger.Manual -> t("يدوياً", "Manually")
    }

    val conditionTypes: List<Pair<String, String>>
        get() = listOf(
            "time_between" to t("ضمن فترة زمنية", "Within a time range"),
            "days" to t("في أيام محددة", "On certain days"),
            "battery_above" to t("البطارية فوق نسبة", "Battery above"),
            "battery_below" to t("البطارية تحت نسبة", "Battery below"),
            "charging" to t("قيد الشحن", "Charging"),
            "not_charging" to t("غير موصول بالشاحن", "Not charging"),
            "on_wifi" to t("متصل بواي فاي معيّن", "Connected to a Wi-Fi network")
        )

    fun condition(c: RoutineCondition): String = when (c) {
        is RoutineCondition.TimeBetween -> t("بين ${minutesToClock(c.startMinutes)} و${minutesToClock(c.endMinutes)}", "Between ${minutesToClock(c.startMinutes)} and ${minutesToClock(c.endMinutes)}")
        is RoutineCondition.DaysOfWeek -> t("في: ${days(c.days)}", "On: ${days(c.days)}")
        is RoutineCondition.BatteryAbove -> t("البطارية فوق ${c.percent}%", "Battery above ${c.percent}%")
        is RoutineCondition.BatteryBelow -> t("البطارية تحت ${c.percent}%", "Battery below ${c.percent}%")
        RoutineCondition.Charging -> t("قيد الشحن", "Charging")
        RoutineCondition.NotCharging -> t("غير موصول بالشاحن", "Not charging")
        is RoutineCondition.OnWifi -> t("متصل بواي فاي ${c.ssid}", "On Wi-Fi ${c.ssid}")
    }

    val actionTypes: List<Pair<String, String>>
        get() = listOf(
            "brightness" to t("ضبط السطوع", "Set brightness"),
            "media_volume" to t("ضبط صوت الوسائط", "Set media volume"),
            "ring_volume" to t("ضبط صوت الرنين", "Set ring volume"),
            "ringer_mode" to t("وضع الرنين", "Ringer mode"),
            "dnd" to t("عدم الإزعاج", "Do Not Disturb"),
            "flashlight" to t("الكشاف", "Flashlight"),
            "open_app" to t("فتح تطبيق", "Open an app"),
            "open_url" to t("فتح رابط", "Open a link"),
            "notify" to t("إظهار إشعار", "Show a notification"),
            "speak" to t("نطق نص", "Speak text"),
            "vibrate" to t("اهتزاز", "Vibrate"),
            "wait" to t("انتظار", "Wait"),
            "screen_timeout" to t("مهلة الشاشة", "Screen timeout"),
            "battery_saver" to t("توفير الطاقة", "Battery saver"),
            "panel" to t("فتح لوحة النظام (واي فاي، بلوتوث…)", "Open a system panel (Wi-Fi, Bluetooth…)"),
            "vpn_rule" to t("تشغيل قاعدة VPN", "Run a VPN rule"),
            "free_memory" to t("تحرير الرام", "Free memory"),
            "clear_cache" to t("مسح كاش التطبيق", "Clear app cache"),
            "security_scan" to t("فحص الأمان", "Security scan")
        )

    fun panel(panel: String) = when (panel) {
        RoutineAction.PANEL_WIFI -> t("الواي فاي", "Wi-Fi")
        RoutineAction.PANEL_BLUETOOTH -> t("البلوتوث", "Bluetooth")
        RoutineAction.PANEL_NFC -> "NFC"
        RoutineAction.PANEL_AIRPLANE -> t("وضع الطيران", "Airplane mode")
        RoutineAction.PANEL_LOCATION -> t("الموقع", "Location")
        else -> panel
    }

    fun ringer(mode: Int) = when (mode) {
        0 -> t("صامت", "Silent"); 1 -> t("اهتزاز", "Vibrate"); else -> t("عادي", "Normal")
    }

    fun action(a: RoutineAction, routineName: (String) -> String? = { null }): String = when (a) {
        is RoutineAction.SetBrightness -> if (a.percent == 0) t("السطوع تلقائي", "Adaptive brightness") else t("السطوع ${a.percent}%", "Brightness ${a.percent}%")
        is RoutineAction.SetMediaVolume -> t("صوت الوسائط ${a.percent}%", "Media volume ${a.percent}%")
        is RoutineAction.SetRingVolume -> t("صوت الرنين ${a.percent}%", "Ring volume ${a.percent}%")
        is RoutineAction.SetRingerMode -> t("وضع الرنين: ${ringer(a.mode)}", "Ringer: ${ringer(a.mode)}")
        is RoutineAction.SetDnd -> if (a.on) t("تشغيل عدم الإزعاج", "Turn Do Not Disturb on") else t("إيقاف عدم الإزعاج", "Turn Do Not Disturb off")
        is RoutineAction.Flashlight -> when (a.mode) {
            0 -> t("إطفاء الكشاف", "Flashlight off"); 1 -> t("تشغيل الكشاف", "Flashlight on"); else -> t("تبديل الكشاف", "Toggle flashlight")
        }
        is RoutineAction.OpenApp -> t("فتح ${a.packageName}", "Open ${a.packageName}")
        is RoutineAction.OpenUrl -> t("فتح ${a.url}", "Open ${a.url}")
        is RoutineAction.ShowNotification -> t("إشعار: ${a.title} - ${a.text}", "Notify: ${a.title} - ${a.text}")
        is RoutineAction.Speak -> t("نطق: ${a.text}", "Say: ${a.text}")
        is RoutineAction.Vibrate -> t("اهتزاز ${a.millis} مللي ثانية", "Vibrate ${a.millis} ms")
        is RoutineAction.Wait -> t("انتظر ${a.seconds} ثانية", "Wait ${a.seconds} s")
        is RoutineAction.SetScreenTimeout -> t("مهلة الشاشة ${a.seconds} ثانية", "Screen timeout ${a.seconds} s")
        is RoutineAction.BatterySaver -> if (a.on) t("تشغيل توفير الطاقة", "Battery saver on") else t("إيقاف توفير الطاقة", "Battery saver off")
        is RoutineAction.OpenSystemPanel -> t("فتح لوحة ${panel(a.panel)}", "Open ${panel(a.panel)} panel")
        is RoutineAction.RunVpnRule -> if (a.connect) t("VPN: اتصال ${a.ruleName}", "VPN: connect ${a.ruleName}") else t("VPN: قطع ${a.ruleName}", "VPN: disconnect ${a.ruleName}")
        RoutineAction.FreeMemory -> t("تحرير الرام", "Free memory")
        RoutineAction.ClearOwnCache -> t("مسح كاش التطبيق", "Clear app cache")
        RoutineAction.SecurityScan -> t("فحص الأمان", "Security scan")
        is RoutineAction.RunRoutine -> t("تشغيل روتين: ${routineName(a.routineId) ?: "?"}", "Run routine: ${routineName(a.routineId) ?: "?"}")
    }
}

fun formatBytes(bytes: Long): String {
    val abs = bytes.coerceAtLeast(0)
    return when {
        abs >= 1L shl 30 -> String.format(Locale.US, "%.1f GB", abs / (1024.0 * 1024 * 1024))
        abs >= 1L shl 20 -> String.format(Locale.US, "%.1f MB", abs / (1024.0 * 1024))
        abs >= 1L shl 10 -> String.format(Locale.US, "%.0f KB", abs / 1024.0)
        else -> "$abs B"
    }
}

fun formatSignedBytes(bytes: Long): String = (if (bytes >= 0) "+" else "-") + formatBytes(kotlin.math.abs(bytes))
