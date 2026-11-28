# تجهيز بناء Android: التعليمات والتحديات الحالية

هذه المذكرة توضح ما يلزم قبل تنفيذ شريط التنقل Android واختباره. هي وثيقة إرشادية فقط؛ لم تُعدّل شيفرة `app/src` ولم تُقبل أي رخص SDK.

## الحالة الحالية في المستودع

- يستخدم التطبيق Java 17 و`compileSdk` Android API 36 مع minor API level 1؛ أي API 36.1. راجع [إعداد التطبيق](../../app/build.gradle.kts).
- يحدد [ملف خصائص Gradle Wrapper](../../gradle/wrapper/gradle-wrapper.properties) Gradle 9.3.1، لكن ملفات تشغيل الـWrapper `gradlew` و`gradlew.bat` و`gradle-wrapper.jar` غير موجودة حاليًا. يعمل GitHub Actions الآن بأمر `gradle` مباشر، ويظهر في السجل أنه شغّل Gradle 9.9.2؛ لذلك لا يضمن التشغيل الحالي نسخة 9.3.1.
- يستخدم [مسار GitHub Actions الحالي](../../.github/workflows/android.yml) Java 17. يبدأ عند الدفع إلى `main` أو `master`، أو عند فتح PR يستهدف أحدهما. دفع فرع ميزة وحده لا يشغّل هذا المسار.
- خطوة الاختبار الحالية تشغّل `ExampleUnitTest` فقط بواسطة فلتر، ثم تحاول بناء Debug APK. لا تشغّل اختبارات Compose الموجودة في `src/androidTest`.
- يتطلب التطبيق API 36.1. اختبارات الواجهة تحتاج جهاز Android أو محاكيًا؛ بناء ملفاتها وحده لا يشغّلها. يشرح [توثيق Android الرسمي لاختبار Compose](https://developer.android.com/develop/ui/compose/testing) استخدام `createComposeRule()` واختبارات الواجهة ضمن `androidTest`.

## نتيجة آخر تشغيل CI

آخر تشغيل متاح على الالتزام `19fdca6` هو [Android CI run 46174633997](https://github.com/mgedh9ali-cpu/suggestions-db/actions/runs/46174633997)، بتاريخ 28 نوفمبر 2026. أكمل أمر الاختبارات بنجاح، لكنه كان مفلترًا على `com.example.ExampleUnitTest` وحده، فلا يثبت نجاح مجموعة الاختبارات كاملة.

فشل بناء Debug APK في المهمة `:app:validateSigningDebug` لأن الملف `debug.keystore` غير موجود في جذر المستودع. إعداد `debugConfig` في [ملف Gradle الخاص بالتطبيق](../../app/build.gradle.kts) يشير إليه، بينما [`.gitignore`](../../.gitignore) يستثنيه. هذه هي علة الفشل الظاهرة في السجل، وليست شريط التنقل.

ظهرت أيضًا رسالة بأن `google-services.json` مفقود، لكن سياسة Google Services مضبوطة على `WARN` لذلك لم تكن هي سبب توقف المهمة. لا ترفع ملفًا يحتوي بيانات أو أسرارًا للمستودع؛ تحقّق من إعداد Firebase منفصلًا فقط إذا احتاجت اختبارات التشغيل ذلك.

## خطوات تجهيز بيئة محلية

1. ثبّت JDK 17 وGradle 9.3.1. ثم أنشئ ملفات الـWrapper من جذر المشروع:

   ```bash
   gradle wrapper --gradle-version 9.3.1 --distribution-type bin
   ```

   تحقّق من النسخة باستخدام `./gradlew --version` على macOS/Linux أو `gradlew.bat --version` على Windows. أضف ملفات الـWrapper الناتجة إلى المستودع، واستخدمها بدل الاعتماد على نسخة Gradle موجودة مصادفةً على الجهاز أو CI.

2. من Android Studio افتح **Tools > SDK Manager** وثبّت Android SDK Platform API 36.1، وAndroid SDK Platform-Tools، ونسخة Build Tools المطلوبة للمشروع. حدّد مسار SDK في `ANDROID_HOME` أو Android Studio. إذا احتاج Gradle إلى `local.properties` محليًا، اتركه غير متعقّب؛ فهو مستثنى في `.gitignore`.

3. راجع [اتفاقية Android SDK الرسمية](https://developer.android.com/studio/terms)، واقبلها بنفسك في Android Studio/SDK Manager قبل استخدام الحزم. لا تُضمّن موافقة آلية أو قبولًا نيابةً عن مالك المستودع من دون تفويضه.

4. بعد تثبيت SDK وإنشاء ملفات الـWrapper، شغّل من جذر المشروع:

   ```bash
   ./gradlew :app:testDebugUnitTest
   ./gradlew :app:assembleDebug
   ./gradlew :app:assembleDebugAndroidTest
   ```

   لتشغيل اختبارات الواجهة فعليًا، ابدأ محاكيًا أو صِل جهازًا ثم نفّذ:

   ```bash
   ./gradlew :app:connectedDebugAndroidTest
   ```

   في Windows استخدم `gradlew.bat` بدل `./gradlew`.

## المطلوب تحسينه في CI

- استبدل فلتر `--tests "com.example.ExampleUnitTest"` بتشغيل `:app:testDebugUnitTest` كاملًا، واستخدم `./gradlew` بعد إضافة الـWrapper لضمان Gradle 9.3.1.
- قبل `:app:assembleDebug`، أنشئ مفتاح Debug مؤقتًا على الـrunner إذا لم يكن موجودًا. الإعداد الحالي يطلب ملفًا في جذر المستودع، ويمكن إنشاء مفتاح للاختبار بهذه القيم المتوافقة مع `debugConfig`:

  ```bash
  keytool -genkeypair -v \
    -keystore debug.keystore \
    -storepass android \
    -alias androiddebugkey \
    -keypass android \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US"
  ```

  اجعل الخطوة مشروطة بغياب الملف، ولا ترفع هذا المفتاح إلى Git ولا تستخدمه لتوقيع إصدار Release. لا تغيّر إعدادات توقيع التطبيق لمجرد تجاوز CI دون مراجعة قيود بيئة AI Studio الموجودة في الملف.
- أضف `:app:assembleDebugAndroidTest` للتأكد من ترجمة اختبارات Compose. هذا لا يشغّلها؛ أضف تشغيل محاكي/جهاز إلى CI فقط إذا كانت بيئة الـrunner تدعمه، وإلا شغّل `connectedDebugAndroidTest` محليًا على جهاز موثوق.
- اجعل مسار CI يعمل على PR إلى `main`، ثم راجع سجل الاختبارات والبناء قبل الدمج. التشغيل الحالي يفتقر إلى خطوة تشغيل instrumented tests، لذلك لا يثبت صحة TalkBack أو RTL/LTR أو الثيمين أو سلوك الحركة.

## تحديات يجب إبقاؤها ظاهرة

1. **مفتاح التوقيع:** `debug.keystore` مستثنى من Git لكنه مطلوب من إعداد Debug الحالي؛ يجب توليده محليًا أو مؤقتًا على CI، لا نسخ مفتاح Release إلى المستودع.
2. **انحراف نسخة Gradle:** خصائص Wrapper تشير إلى 9.3.1، بينما سجل CI استخدم 9.9.2. إضافة ملفات Wrapper وتشغيلها هي الطريقة الأوضح لتوحيد النسخة.
3. **تغطية الاختبارات:** نجاح المثال المفلتر لا يثبت نجاح كل اختبارات الوحدة، ونجاح `assembleDebugAndroidTest` لا يثبت أن اختبارات الواجهة تعمل على جهاز.
4. **تشغيل المحاكي:** بيئة الـSandbox التي جرى فحصها لا تعرض `/dev/kvm`، لذا لا ينبغي الاعتماد عليها لتشغيل محاكي سريع. استخدم جهازًا حقيقيًا أو محاكيًا/runner موثوقًا.
5. **حدود شريحة الواجهة:** حافظ على وجهات Home وAI Studio وDoctor، وعلى شرط `680dp` و`NavigationRail` للشاشات الواسعة. لا تغيّر Room أو بيانات المستخدم أو OTP ضمن تعديل الشريط.

## ترتيب مقترح للتنفيذ بعد رفع الملفات

أضف ملفات Gradle Wrapper وثبّت بيئة البناء أولًا، ثم أصلح توليد مفتاح Debug في CI، وشغّل جميع اختبارات JVM والبناء. بعدها أضف اختبارات Compose في `src/androidTest` ونفّذها على محاكي أو جهاز. عند نجاح هذه البوابة فقط ابدأ تغيير الشريط، مع الحفاظ على التنقل والبيانات الحالية.
