# گزارش فنی ۰۲ — تحلیل libapp.so (کد Dart)

تاریخ: 2026-11-26

## ۱. فایل‌های دریافتی (Telegram message 861169)

`com.pinaidea.pinaguardian.parent-2.7.6.zip` — 20,860,050 بایت
SHA-256: `ba1d92de3e1127f3e69ffbd98d5c7c777223a9b460e88481b6656de12e7a1ec9`

| فایل | حجم | نقش |
|---|---|---|
| `base.apk` | 10,724,316 | همان فایل قبلی (پوسته) |
| `split_config.armeabi_v7a.apk` | 14,762,768 | **کد native** |
| `split_config.xxhdpi.apk` | 69,707 | منابع چگالی |
| `split_config.fa.apk` | 24,786 | رشته‌های فارسی اندروید |
| `split_config.en.apk` / `.ar` / `.tr` | 28,882 / 24,786 / 24,786 | رشته‌های سایر زبان‌ها |

### محتوای split_config.armeabi_v7a.apk
```
lib/armeabi-v7a/libapp.so                      14,484,040   ← کد Dart (AOT)
lib/armeabi-v7a/libflutter.so                   8,615,468   ← Flutter engine
lib/armeabi-v7a/libjingle_peerconnection_so.so  6,791,820   ← WebRTC
lib/armeabi-v7a/libsentry.so                      523,780
lib/armeabi-v7a/libdartjni.so                      75,984
lib/armeabi-v7a/libsentry-android.so               14,152
lib/armeabi-v7a/libnoise.so                        10,432
lib/armeabi-v7a/libdatastore_shared_counter.so      4,416
```

**معماری: ELF32 / ARM (armeabi-v7a)** — نسخه‌ی ۶۴ بیتی در بسته نیست.
دستگاه استخراج‌کننده ۳۲ بیتی بوده و Play فقط split منطبق را تحویل داده است.

## ۲. بازیابی‌های کلیدی از کد Dart (Recovered)

### زیرساخت شبکه
```
API base     : https://api.pinardin.com/parent/
Media        : https://media.pinardin.com/avatar/
Website      : https://pinardin.com/  (+ /fa/ , /ar/ )
Support      : https://t.me/pinardin , https://t.me/pinardinfa
Social       : instagram.com/pinardincom , youtube.com/watch?v=
Maps         : maps.google.com/maps?q=loc:  ,  www.google.com/maps/search/?api=1&query=
Map tiles    : https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png
```

### تلمتری
```
Sentry  #1 : https://c37202e4c657465a97861d9c66541d71@o4507930586775552.ingest.us.sentry.io/4510489235619840
Sentry  #2 : https://de3dc193532ac7dc2464d09543e73dd3@sentry572.pinardin.com/4
PostHog     : https://ph571.pinardin.com  (و us.i.posthog.com)
```

### مسیرهای API (Recovered)
```
/parent/                     ریشه‌ی API والد
/avatar/                     آواتار فرزند
/refreshToken/               تمدید توکن
/token/                      توکن
/tickets                     تیکت پشتیبانی
/store/account/subscriptions خرید اشتراک
/store/paymentmethods        روش‌های پرداخت
/regions                     مناطق
/settings                    تنظیمات
/strings_                    رشته‌های ترجمه (زبان‌آگاه)
/paywall_reviews_            نظرات پی‌وال
/cache                       کش
/local_recordings            ضبط‌های محلی
```

### دیتابیس محلی
```
sqflite → CREATE TABLE cacheObject ( ... )
```
یک کش عمومی کلید/مقدار برای پاسخ‌های شبکه.

### بین‌المللی‌سازی — نکته‌ی مهم
هیچ رشته‌ی فارسی/عربی داخل `libapp.so` نیست. رابط کاربری **ترجمه‌اش را در زمان اجرا از سرور** می‌گیرد (`/strings_`). فقط رشته‌های صفحه‌ی startup در `assets/startup_strings.json` (۳۸ زبان) داخل APK است.

با این حال **کلیدهای ترجمه** داخل باینری هستند: **۱٬۴۳۸ کلید** استخراج شد
(`30-analysis/strings/translation_keys.txt`) که دقیقاً ساختار UI را نشان می‌دهند:

| پیشوند | تعداد | قابلیت |
|---|---|---|
| `ticket_*` | 101 | سیستم تیکت پشتیبانی + چت با اپراتور و ربات |
| `pairing_*` | 78 | اتصال دستگاه فرزند با کد/QR |
| `paywall_*` | 44 | اشتراک و مزایا (تماس، دوربین، محتوا، تاریخچه، موقعیت، پیام‌ها، مکان‌ها) |
| `child_*` | 36 | پروفایل فرزند، آواتار، تاریخچه مرورگر، تماس‌ها |
| `agent_*` | 27 | چت با پشتیبان |
| `app_*` | 25 | کنترل برنامه‌ها |
| `feedback_*` | 18 | بازخورد |
| `local_*` | 18 | داده‌های محلی |
| `device_*` | 14 | Device Admin، مدل، آنلاین، خاموشی |
| `live_*` | 13 | موقعیت زنده (پیاده/سواره)، آینه‌ی صفحه |
| `call_*` | 12 | Call Blocker، ضبط تماس، Call Screening |
| `lock_*` | 12 | قفل دستگاه، قفل برنامه‌ها، قفل زمان‌دار |

نمونه‌ها:
```
pairing_code_shown, pairing_exit_child_refuses, pairing_failed
paywall_benefit_location_title, paywall_benefit_camera_desc
live_notice_mirror_title, live_in_vehicle, live_on_foot
call_screening_permission, call_recorder_disabled
lock_by_setting_period, lock_apps_p_desc, device_admin_revoked
child_browser_history_p_desc, child_device_answered
```

### شناسه‌های کد (Recovered)
- ۲٬۱۱۶ شناسه‌ی camelCase (`strings/identifiers_camel.txt`) — نمونه: `addChildBlockReason`, `aboutChild`, `activeRecording`, `accessToken`, `actionLabel`
- ۲٬۵۱۶ نام PascalCase (`strings/identifiers_pascal.txt`) — نمونه: `PrintScreen`, `PurchaseScreen`, `TVDataService`, `TVRadioService`
- مسیرهای فایل Dart (از assert/stack strings):
  ```
  package:pinardin/main.dart
  package:pinardin/features/notification/bloc/fcm_service.dart
  ```
  → نام پکیج Dart: **pinardin** · معماری: **feature-first** با `features/<feature>/bloc/<file>.dart`

## ۳. محدودیت ابزار

| ابزار | وضعیت |
|---|---|
| **Blutter** | فقط `arm64` را پشتیبانی می‌کند → روی این فایل کار نمی‌کند |
| reFlutter | فقط `arm64` |
| DartParser (klightspeed) | C#، ناقص، نیازمند دیباگر |
| شبیه‌ساز اندروید | `/dev/kvm` وجود ندارد → غیرممکن |

بدون نسخه‌ی arm64، بازسازی سطح-اسمبلی Dart (گراف فراخوانی، بدنه‌ی متدها) ممکن نیست.

## ۴. جمع‌بندی بازیابی

| بخش | وضعیت |
|---|---|
| زیرساخت شبکه، endpointها، DSNها | **Recovered** |
| کلیدهای ترجمه و نقشه‌ی قابلیت‌ها | **Recovered** |
| اسکیمای DB محلی (cacheObject) | **Recovered** |
| نام پکیج و ساختار پوشه‌ی Dart | **Recovered (جزئی)** |
| منابع، assetها، Manifest، پلاگین‌ها | **Recovered** |
| متن فارسی UI | **Unrecoverable** (از سرور می‌آید) |
| بدنه‌ی توابع Dart | **Unrecoverable** (arm32 + نبود ابزار) |
| مدل داده‌ی دقیق هر endpoint | **Reconstructed** (از کلیدها و شناسه‌ها) |
| ساختار صفحات و ناوبری | **Reconstructed** |
