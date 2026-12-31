<div align="center" dir="rtl">

<img src="docs/icon.png" alt="المصحف الحي — Mushaf Live" width="128" />

# المصحف الحي — Mushaf Live (v2.0.0)

**الجيل الثاني المطوّر من المصحف الصوتي الذكي: مكتبة أوفلاين + مكتبة أونلاين مجانية بتزامن كلمة بكلمة، تشغيل مستمر في الخلفية، تمرير آلي للآيات، وحفظ تلقائي لموضع القراءة.**

[![Version](https://img.shields.io/badge/Version-v2.0.0-0D6E52?style=for-the-badge)](https://github.com/Mok3com/mushaf-live)
[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Windows-C89B3C?style=for-the-badge)](#البناء-والتشغيل)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=for-the-badge)](LICENSE)

</div>

---

## الجديد في الإصدار الثاني (v2.0.0)

1. **تشغيل مستمر في الخلفية (`MediaSessionService` + `MediaController`)**:
   - يظل الصوت شغالاً بسلاسة حتى عند قفل الشاشة أو الانتقال لتطبيق آخر، مع أزرار التحكم الكاملة على شاشة القفل وشريط الإشعارات.
2. **تحسين دقة المتشابهات (`RecitationPositionSmoother`)**:
   - يمنع القفز العشوائي لسور أخرى عند تشابه الآيات (المتشابهات)، مع الحفاظ على العودة الفورية داخل نفس السورة إذا أعاد الشيخ آية أو صفحة سابقة.
3. **إبقاء الشاشة مضاءة أثناء التلاوة (`keepScreenOn`)**:
   - تبقى الشاشة مضاءة تلقائياً طالما القراءة شغالة (مع خيار تحكم من الإعدادات).
4. **التحرك والتمرير الآلي للصفحة والأسطر (`LazyColumn` Auto-Scroll)**:
   - يمرر المصحف تلقائياً ليبقي الآية المقروءة داخل الشاشة، ويقلب الصفحات للأمام وللخلف عند تكرار القارئ.
5. **المكتبة الصوتية الأونلاين المجانية**:
   - أشهر القراء عبر **Quran.com v4** بتوقيتات دقيقة جاهزة لكل كلمة (تشغيل فوري بدون انتظار تحليل) + مئات القراء عبر **MP3Quran.net v3** مع بحث سريع — بجانب المكتبة الأوفلاين (ملفات جهازك + محرك `Tilawa v6` المدمج أوفلاين 100%).
6. **حفظ آخر موضع واستئناف التلاوة + شاشة الإعدادات + الوضع الليلي**:
   - يحفظ تلقائياً آخر ملف (أوفلاين أو أونلاين)، آخر صفحة وآية وثانية توقف، والوضع الليلي وسرعة التلاوة، مع زر **«متابعة من حيث توقفت»**.

---

## البناء والتشغيل

```bash
# تشغيل جميع اختبارات الوحدات
./gradlew :core:core-text:jvmTest :core:core-database:jvmTest :core:core-alignment:jvmTest :core:core-audio:jvmTest

# بناء نسخة أندرويد Release (حزمة مستقلة com.mushaflive.android)
./gradlew :androidApp:assembleRelease

# تشغيل نسخة سطح المكتب (ويندوز / لينكس)
./gradlew :desktopApp:run
```
