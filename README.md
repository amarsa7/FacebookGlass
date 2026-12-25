# Facebook Glass

**تطوير وتصميم: Ammar Sahloul**

إضافة **LSPosed** حقيقية تحوّل شريط التنقل السفلي في تطبيق **Facebook** الرسمي (`com.facebook.katana`) إلى كبسولة **Liquid Glass** عائمة بضبابية خلفية حقيقية (`RenderNode` + `RenderEffect.createBlurEffect`) وانكسار ضوئي عبر **AGSL `RuntimeShader`** على Android 13/14+، مع مؤشر متحرك بفيزياء **Spring** ولوحة إعدادات مستقلة بـ Jetpack Compose ومعاينة مباشرة.

---

## البيئة المستهدفة
- **Target Package:** `com.facebook.katana`
- **Target Version Hint:** `591.1.0.61.56`
- **OS:** Android 14 (مدعوم تقنياً من API 24 مع AGSL كامل على API 33+ وBlur عتادي على API 31+)
- **ROM:** Xiaomi HyperOS 2
- **Framework:** Root + Magisk / KernelSU + LSPosed (API 82 + New XSharedPreferences `minversion 93`)

---

## المعمارية الهندسية للمشروع

| الوحدة | الملف | الدور |
| --- | --- | --- |
| **نقطة دخول LSPosed** | `xposed/FacebookGlassEntry.kt` | مسجلة في `assets/xposed_init`. تفعل خطاف التحقق الذاتي، تسجل إصدار `com.facebook.katana` الفعلي، وتربط خطافات دورة حياة `Activity`. |
| **جسر التحقق الذاتي** | `xposed/ModuleStatusBridge.kt` | يكشف بدقة داخل التطبيق ما إذا كان LSPosed قد فعّل الإضافة فعلياً. |
| **الكشف الديناميكي** | `xposed/NavBarDetector.kt` | يكتشف شريط التنقل السفلي هندسياً ودلالياً دون أي Resource IDs ثابتة أو كلاسات `X.*` مشوشة. |
| **متحكم Facebook** | `xposed/FacebookGlassController.kt` | يختار تلقائياً `LiquidGlassCapsuleView` (داخل `FrameLayout`/`RelativeLayout`) أو `LiquidGlassDrawable` كـ `background` (داخل `LinearLayout`/`ConstraintLayout`/Litho)، ويستخدم `Window.Callback` شفاف لمراقبة اللمس دون الكتابة فوق `OnTouchListener` الخاص بـ Facebook. |
| **محرك Liquid Glass AGSL** | `glass/LiquidGlassShader.kt` | شيدر AGSL حقيقي بحساب SDF للحواف، انكسار ضوئي، تشتت لوني RGB، وإضاءة Fresnel specular. |
| **عارض الكبسولة والـ Drawable** | `glass/LiquidGlassCapsuleView.kt` | يشارك `LiquidGlassRenderer` واحد يلتقط الخلفية الحقيقية بـ `RenderNode` مع إخفاء أيقونات الشريط مؤقتاً أثناء الالتقاط لمنع تلطخ الأيقونات داخل الزجاج. |
| **محرك الفيزياء** | `glass/SpringSolver.kt` | معادلة نابض مخمد مع تمدد أفقي أثناء حركة المؤشر بين التبويبات. |
| **الإعدادات والمزامنة** | `config/GlassConfig.kt` | نماذج الإعدادات، الأنماط الجاهزة، ومزامنة `MODE_WORLD_READABLE` / `XSharedPreferences`. |
| **لوحة الإعدادات + المعاينة** | `ui/SettingsScreen.kt` و `LiveGlassPreviewCard.kt` | واجهة Material 3 RTL كاملة تعرض **معاينة حقيقية** تعمل بنفس `LiquidGlassCapsuleView` فوق منشورات قابلة للتمرير. |

---

## حالة التنفيذ والشفافية التقنية

### منفذ ومُتحقق منه محلياً (بناء + اختبارات JVM/Robolectric)
- إعدادات LSPosed الكاملة (`assets/xposed_init`, `res/values/arrays.xml`, `AndroidManifest.xml`, `xposedsharedprefs=true`, `xposedminversion=93`).
- محرك **AGSL `RuntimeShader`** حقيقي + **`RenderEffect.createBlurEffect`** + **`RenderNode`** backdrop capture على API 31–33+ (مع Fallback شفاف متدرج صادق على API 24–30 دون ادعاء Blur عتادي).
- محرك `SpringSolver` بفيزياء نابض وتمدد أفقي أثناء الانتقال.
- خوارزمية `NavBarDetector` الديناميكية الخالية من Resource IDs الثابتة ومختبرة عبر Robolectric.
- لوحة الإعدادات المستقلة بـ Jetpack Compose مع معاينة تفاعلية مباشرة، 4 أنماط جاهزة، 6 ألوان زجاجية، وتحكم كامل بكل القيم.
- ملفات CI عبر GitHub Actions (`.github/workflows/build.yml`).

### يحتاج اختباراً ميدانياً على Facebook الحقيقي (`591.1.0.61.56` / HyperOS 2)
- التحقق من بنية **Litho (`ComponentHost`)** الفعلية لشريط التنقل السفلي في إصدار `591.1.0.61.56`، لأن Facebook لا يثبت نفس الشجرة في كل التبويبات أو الحسابات.
- التحقق من أداء التمرير المستمر لالتقاط `RenderNode` فوق خلاصة Reels والفيديوهات (بعض مشغلات `SurfaceView` / `TextureView` قد لا تظهر داخل `RenderNode` العادي).
- التحقق من توافق `MODE_WORLD_READABLE` مع نسخة LSPosed المثبتة على HyperOS 2 وتوافق إيماءات الشاشة السفلية.
- اختبار إخفاء الكبسولة عند التمرير داخل جميع تبويبات Facebook (الرئيسية، الفيديو، المتجر، الإشعارات).

> ملاحظة: إذا لم يُكتشف شريط التنقل في شاشة معينة أو كان التطبيق يعرض واجهة كاملة (مثل القصص/Reels/الكاميرا/لوحة المفاتيح)، تخفي الإضافة الكبسولة تلقائياً ولا تتسبب في تعطل Facebook.

---

## طريقة التثبيت والتفعيل
1. ثبّت ملف **Debug APK** الناتج من البناء (`app/build/outputs/apk/debug/app-debug.apk`).
2. افتح تطبيق **LSPosed Manager** (يتطلب Root + Magisk/KernelSU + Zygisk).
3. انتقل إلى تبويب **Modules** وفعّل **Facebook Glass**.
4. داخل قائمة النطاق (Scope)، تأكد من تحديد **`Facebook (com.facebook.katana)` فقط**.
5. أوقف تطبيق Facebook إجبارياً (Force Stop) ثم أعد فتحه.
6. افتح تطبيق **Facebook Glass** واضبط Blur، الشفافية، الانكسار، اللون، حجم الكبسولة وسرعة الأنيميشن.

### ملاحظات Xiaomi HyperOS 2
- اسمح لتطبيق Facebook Glass بالعمل بدون قيود بطارية متشددة حتى لا يتأخر تحديث الإعدادات.
- إذا استخدمت **LSPosed** بنسخة Zygisk قديمة مع Android 14، يوصى بإصدار يدعم API 93+ (`JingMatrix LSPosed` أو `Vector`).

---

## البناء المحلي و GitHub Actions
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
يوجد Workflow جاهز في `.github/workflows/build.yml` يبني الـ APK ويرفعه تلقائياً كـ Artifact عند كل Push أو Pull Request.

---

## التراخيص وحقوق المطورين
هذا المشروع مرخّص تحت **MIT License**، مع المحافظة الكاملة على إشعارات الحقوق للمشاريع المفتوحة المصدر الملهمة (`maciasdav/InstaGlass` - MIT، `sandip_mods/whatsappglass` - MIT، و`Kyant0/backdrop` - Apache 2.0). التفاصيل الكاملة في [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
