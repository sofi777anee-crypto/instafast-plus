# InstaFast Plus Android (development)

هذه نواة Android مستقلة عن واجهة سطح المكتب. تستخدم Android WebView مع جلسة Instagram محلية، والتنقل، وحفظ حالة الجلسة، والتنزيلات الأساسية، واختيار الملفات من الجهاز لرفع الوسائط.

تتضمن النسخة الحالية أيضًا قفلًا اختياريًا من 4 إلى 8 أرقام. يُخزّن رمز التحقق مشفرًا عبر Android Keystore ولا يُحفظ الرمز نفسه. يمكن تفعيل القفل أو تعطيله من زر القفل في الشريط العلوي.

## البناء

يتطلب البناء المحلي Android Studio أو Android SDK مع API 35 وJDK 17. من مجلد `android/`:

```bash
./gradlew assembleDebug
```

يوجد سير عمل جاهز في `.github/workflows/android-debug.yml`. عند تشغيله يدويًا من تبويب **Actions** أو عند دفع تعديل داخل `android/`، يبني GitHub Runner بنظام Ubuntu x64 ملف `app-debug.apk` ويرفعه كـ artifact مع ملف SHA-256. هذا المسار هو الأنسب لأن بعض بيئات ARM64 لا تستطيع تشغيل أداة AAPT2 التي ينشرها Android.

## ما لم يُنفذ بعد

- ربط `src/core` و`src/vault` فعليًا عبر JNI/UniFFI بدل إبقائهما ضمن تطبيق سطح المكتب.
- استبدال تنزيلات `DownloadManager` بــ MediaStore للتعامل الموحد مع Android 10 وما بعده.
- اختبار ميزات الخصوصية فقط بعد التحقق من توافقها مع سياسات Instagram وGoogle Play.

هذه النسخة لا تدّعي تنفيذ ميزات Ghost Mode أو اعتراض رسائل Instagram؛ ما زالت تلك الميزات مرتبطة بواجهة سطح المكتب وIPC الخاص بها.
