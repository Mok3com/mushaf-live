<div align="center" dir="rtl">

<img src="docs/icon.png" alt="المصحف الصوتي الذكي" width="128" />

# المصحف الصوتي الذكي — Quran Audio Mushaf (v1.0.0)

**مشغّل صوتي ذكي للقرآن الكريم يتعرّف على التلاوة أوفلاين 100%، ويفتح المصحف الملون على الصفحة والآية الصحيحة، ويلوّن الآيات والكلمات لحظياً مع صوت القارئ.**

[![Release v1.0.0](https://img.shields.io/badge/Release-v1.0.0-0D6E52?style=for-the-badge)](https://github.com/Mok3com/quran-audio-mushaf/releases/latest)
[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Windows-C89B3C?style=for-the-badge)](#التثبيت-والتشغيل)
[![Offline AI](https://img.shields.io/badge/AI-100%25%20Offline%20Tilawa%20v6-1F7A8C?style=for-the-badge)](#التقنيات-المستخدمة)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=for-the-badge)](LICENSE)

🌐 **[صفحة المشروع والتحميل المباشر (GitHub Pages)](https://mok3com.github.io/quran-audio-mushaf/)** • 📦 **[تحميل نسخة الأندرويد الجاهزة (APK)](https://github.com/Mok3com/quran-audio-mushaf/releases/latest)**

</div>

---

## المميزات الرئيسية (Features)

- **تعرّف صوتي فوري على التلاوة أوفلاين 100%**: يعمل بمحرك **[Tilawa v6](https://github.com/yazinsai/tilawa)** المخصص للقرآن الكريم (مدمج بالكامل داخل التطبيق بدون الحاجة للإنترنت أو أي خوادم سحابية).
- **فتح المصحف وتلوين الآيات والكلمات لحظياً**: بمجرد اختيار أي ملف صوتي للقرآن (MP3, M4A, WAV, OGG, OPUS)، يكتشف التطبيق السورة والآية والصفحة ويبدأ التشغيل والتظليل كلمةً بكلمة.
- **ملاحقة تكرار القارئ**: إذا أعاد الشيخ تلاوة آية سابقة، يرجع المصحف تلقائياً لتمييز الآية التي يقرؤها حالياً.
- **تلميح ذكي من اسم الملف وبيانات ID3**: يتعرّف على اسم أو رقم السورة من اسم الملف أو وسوم الصوت لتسريع القفل خلال ثانيتين، مع استمرار التتبع الحر لأي سورة أخرى.
- **مصحف ملون بالتجويد وخط عثماني أصيل**: فهرس القرآن الكامل (6,236 آية / 604 صفحة) وخط `AmiriQuran` مدمجان بالكامل داخل التطبيق، مع دعم تلوين أحكام التجويد.
- **واجهة أندرويد حديثة + معمارية جاهزة لويندوز**: مبني بـ **Kotlin Multiplatform + Compose Multiplatform + Material 3** مع دعم الشاشات المختلفة (الهواتف والأجهزة اللوحية) والوضع الليلي وتكرار الآية والتحكم في سرعة التلاوة.

---

## التثبيت والتشغيل (Download & Install)

### 1. أندرويد (Android 8.0+ / arm64-v8a)
1. افتح صفحة **[الإصدارات (Releases)](https://github.com/Mok3com/quran-audio-mushaf/releases/latest)**.
2. حمّل ملف **`QuranAudioMushaf-v1.0.0-arm64-release.apk`** وثبّته مباشرة على هاتفك.
3. افتح التطبيق، اضغط **«اختر ملف تلاوة»**، واستمتع بالمتابعة الفورية بدون إنترنت.

### 2. ويندوز / سطح المكتب (Windows / Desktop JVM)
- يمكنك تشغيل ملف **`QuranAudioMushaf-v1.0.0-desktop.jar`** مباشرة باستخدام Java 17+:
  ```bash
  java -jar QuranAudioMushaf-v1.0.0-desktop.jar
  ```
- أو بناء مثبّت ويندوز (`.exe` / `.msi`) من الكود المصدري:
  ```bash
  ./gradlew :desktopApp:packageExe
  ```

---

## المعمارية البرمجية (Project Architecture)

المشروع مقسّم إلى وحدات نظيفة قابلة لإعادة الاستخدام بين أندرويد وويندوز:

```text
quran-audio-mushaf/
├── core/
│   ├── core-model/       # النماذج الأساسية (SurahCatalog, AyahKey, AudioSyncModels)
│   ├── core-text/        # تطبيع النص العربي ومحلل ألوان التجويد (ArabicNormalizer, TajweedColorParser)
│   ├── core-database/    # فهرس 6,236 آية (604 صفحة) المدمج وتخزين الصفحات والتوقيتات
│   ├── core-alignment/   # محلل التلاوة، كاشف السورة من اسم الملف (SurahHintDetector)، محاذاة الكلمات
│   └── core-audio/       # واجهة المشغل الصوتي ومزامنة الوقت السريعة O(log N)
├── designsystem/         # ثيم المصحف، ألوان التجويد، وخط AmiriQuran العثماني
├── feature/
│   └── feature-mushaf/   # الشاشة المشتركة للمصحف، شريط المشغل، قفز السور، إدارة الحالة
├── androidApp/           # تطبيق أندرويد (Media3 ExoPlayer + Streaming Decoder + Tilawa v6 Offline)
├── desktopApp/           # تطبيق سطح المكتب لويندوز (Compose Desktop + MSIX manifest)
└── docs/                 # صفحة GitHub Pages
```

---

## البناء من المصدر (Build from Source)

المتطلبات: **JDK 17+** و **Android SDK 36**.

```bash
# تشغيل جميع اختبارات الوحدات
./gradlew :core:core-text:jvmTest :core:core-database:jvmTest :core:core-alignment:jvmTest :core:core-audio:jvmTest

# بناء نسخة أندرويد Release
./gradlew :androidApp:assembleRelease

# تشغيل نسخة سطح المكتب
./gradlew :desktopApp:run
```

---

## الترخيص والشكر (License & Credits)

- الكود المصدري مرخّص تحت رخصة **[MIT License](LICENSE)**.
- محرك التعرف الصوتي للقرآن: **[Tilawa v6](https://github.com/yazinsai/tilawa)** (MIT) عبر **ONNX Runtime**.
- النص القرآني العثماني وبيانات التجويد: **Tanzil / Quran.com**.
- الخط القرآني: **AmiriQuran** (SIL OFL).
