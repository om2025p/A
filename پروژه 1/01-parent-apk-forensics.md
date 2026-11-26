# گزارش فنی ۰۱ — بررسی اولیه APK

تاریخ: 2026-11-26 · وضعیت: ناقص (بلوکر: split گم‌شده)

---

## ۱. شناسنامه فایل ورودی

| مورد | مقدار |
|---|---|
| منبع | Telegram, channel `-1002617482597` («دنیا های قشنگ»), message `861115` |
| فایل ارسالی | `فایل نصبی.zip` — 6,084,489 بایت |
| SHA-256 (zip) | `24538dd19809af95a1137c2c832e7e62a40ba8cceb4ff5dbffbf4f0a0ac3a6f1` |
| محتوای zip | تنها یک فایل: `base.apk` (10,724,316 بایت) |
| SHA-256 (apk) | `4901140ab890d48d325d367c32f1b273b1832519bb631638eab0b86e04716154` |
| نسخه پشتیبان | `00-original/base.apk` (read-only, chmod 444) — دست‌نخورده |

## ۲. هویت برنامه (Recovered)

| مورد | مقدار |
|---|---|
| Package | `com.pinaidea.pinaguardian.parent` |
| نام نمایشی | **Pinardin** (`res/values/strings.xml: app_name`) |
| versionName / versionCode | `2.7.6` / `276` |
| minSdk / targetSdk / compileSdk | `32` / `36` / `36` (Android 12L → 16) |
| نوع بسته | **Split APK از App Bundle** — `requiredSplitTypes="base__abi,base__density"` |
| امضا | `stamp-cert-sha256` موجود؛ کلید امضا در APK نیست (Unrecoverable) |

## ۳. اثر انگشت Build (Recovered)

از `unknown/kotlin-tooling-metadata.json` و `apktool.yml`:

- Build system: **Gradle 9.1.0**
- Kotlin: **2.3.20** (KotlinAndroidPluginWrapper)
- Java source/target compatibility: **21**
- R8 فعال (`r8-map-id-…` روی کلاس‌ها) → نام کلاس‌های Kotlin/Java حذف شده
- Sentry Android Gradle Plugin فعال (`assets/sentry-debug-meta.properties`, ProguardUuid=`d9bf3a33-9e41-3151-8a3c-a3e78231e8c1`)

## ۴. معماری برنامه (Recovered)

**Flutter (Dart AOT)** — تأییدهای قطعی:

- `MainActivity extends Lgc/l` → `io.flutter.embedding.android.FlutterActivity` (R8-renamed)
- `assets/flutter_assets/` شامل `AssetManifest.bin`, `FontManifest.json`, `NOTICES.Z` (1.6MB), `shaders/ink_sparkle.frag`, `NativeAssetsManifest.json`
- ۷٬۸۵۶ فایل smali، اما تنها **۱ کلاس متعلق به خود پروژه** (`com/pinaidea/pinaguardian/parent/MainActivity`) — بقیه کد کتابخانه‌های پلاگین + Flutter embedding هستند.

## ۵. بلوکر اصلی: کد Dart در این فایل نیست

```
unzip -l base.apk | grep -c '\.so$'   →  0
```

هیچ فایل native در APK وجود ندارد؛ نه `libflutter.so` و نه `libapp.so`.

دلیل: این فایل **فقط split «base»** از یک App Bundle است. Flutter engine و کد Dart (AOT snapshot) در split مربوط به ABI قرار می‌گیرند:

```
base.apk                              ← همین فایل (manifest + dex + res + assets)
split_config.arm64_v8a.apk            ← lib/arm64-v8a/libflutter.so + libapp.so  ← کد Dart
split_config.xxhdpi.apk               ← منابع چگالی
```

**نتیجه:** کل منطق برنامه، ساختار صفحات، ویجت‌ها، مدل داده، فراخوانی‌های API و نام‌گذاری Dart در فایل دریافتی موجود نیست. بدون `libapp.so` بازیابی سورس Dart از نظر فنی ممکن نیست (نه با jadx، نه با apktool، نه با هر ابزار دیگری).

## ۶. اجزای Android (Recovered)

| نوع | تعداد |
|---|---|
| Activity | 13 |
| Service | 11 |
| BroadcastReceiver | 10 |
| ContentProvider | 8 |

اجزای شاخص:

- `com.pinaidea.pinaguardian.parent.MainActivity` (Flutter host)
- `io.flutter.plugins.firebase.messaging.FlutterFirebaseMessagingService` + `FlutterFirebaseMessagingReceiver`
- `com.dexterous.flutterlocalnotifications.ScheduledNotificationReceiver` / `ScheduledNotificationBootReceiver`
- `io.livekit.plugin.*` (LiveKit — تماس صوتی/تصویری)
- `com.cloudwebrtc.webrtc.*` (flutter_webrtc)
- `com.aboutyou.dart_packages.sign_in_with_apple.SignInWithAppleCallback` (deep link `signinwithapple://`)
- `MainActivity`: `exported=true`, `launchMode=singleTop`, `theme=@style/LaunchTheme`, `windowSoftInputMode=adjustResize` — پیکربندی استاندارد Flutter launcher
- `dev.fluttercommunity.plus.share.ShareFileProvider`, `io.flutter.plugins.imagepicker.ImagePickerFileProvider`

### Deep links (Recovered)
```
scheme: pinardinparent
scheme: signinwithapple
scheme: fbconnect
```

### مجوزها (Recovered)
```
INTERNET, ACCESS_NETWORK_STATE, WAKE_LOCK, VIBRATE, POST_NOTIFICATIONS,
RECEIVE_BOOT_COMPLETED, USE_BIOMETRIC, USE_FINGERPRINT, BLUETOOTH (maxSdk 30),
WRITE_EXTERNAL_STORAGE (maxSdk 28), MODIFY_AUDIO_SETTINGS,
com.android.vending.BILLING, AD_ID, ACCESS_ADSERVICES_*,
com.google.android.c2dm.permission.RECEIVE,
"Manifest.permission.CAPTURE_AUDIO_OUTPUT"   ← رشته‌ی معیوب در سورس اصلی (باگ اصلی، نه خطای استخراج)
```
توجه: هیچ‌کدام از مجوزهای `CAMERA`, `RECORD_AUDIO`, `ACCESS_FINE_LOCATION`, `READ_SMS`, `QUERY_ALL_PACKAGES` در این APK نیست → این نسخه **اپ والد (Parent)** است و پایش دستگاه فرزند را سمت دیگری انجام می‌دهد.

## ۷. پلاگین‌های Flutter (Recovered — از `GeneratedPluginRegistrant`)

۳۴ پلاگین، دقیقاً:

```
android_intent_plus, app_links, connectivity_plus, cryptography_flutter_plus,
device_info_plus, facebook_app_events, firebase_analytics, firebase_core,
firebase_messaging, flutter_local_notifications, flutter_plugin_android_lifecycle,
flutter_secure_storage, flutter_sound, flutter_timezone, flutter_webrtc,
google_maps_flutter_android, google_sign_in_android, image_picker_android,
in_app_purchase_android, in_app_review, jni, livekit_client, package_info_plus,
path_provider_android, posthog_flutter, sentry_flutter, share_plus,
sign_in_with_apple, sms_autofill, sqflite_android, url_launcher_android,
video_player_android, wakelock_plus, webview_flutter_android
```

نکته: `livekit_client` + `flutter_webrtc` + `flutter_sound` → قابلیت تماس/پایش صوتی زنده.
`sqflite_android` → دیتابیس محلی SQLite (اسکیما در زمان اجرا ساخته می‌شود → Unrecoverable).
`flutter_secure_storage` + `cryptography_flutter_plus` → ذخیره‌سازی رمزنگاری‌شده توکن‌ها.

## ۸. منابع گرافیکی و داده (Recovered)

- ۸۸ فایل در `assets/flutter_assets/assets/` (۳.۱ مگابایت) — تصاویر UI، آیکون‌ها، فونت `sans.ttf`، `splash.png`
- داده‌های JSON: `countries.json` (65KB)، `countryLocations.json` (34KB)، `dirty_words.json` (142KB)، `startup_strings.json` (24KB، **۳۸ زبان**)
- صدا: `sos_sound.mp3`؛ صفحات وب کمکی: `hls.html`
- پکیج‌های asset: `flutter_map`, `google_maps_flutter_web`, `flutter_sound_web`, `flutter_local_notifications_web`, `material_ui`, `cupertino_icons`
- ۱۳۳ فایل XML در `res/`، ۷۷ PNG + ۱۷ WebP، آیکون‌های adaptive، splash، تم‌های watch

### نقشه‌ی قابلیت‌ها از روی نام assetها (Reconstructed)
`children`, `add_child`, `add_friend`, `parents`, `child_logo` → مدیریت اعضای خانواده
`battery0…battery100`, `sleeping`, `human_sleeping` → وضعیت باتری/خواب
`livelocation`, `loc_history`, `geofence`, `location_pin` → موقعیت مکانی و محدوده‌ی جغرافیایی
`instagram`, `instagram_screenshot`, `tiktok_screen`, `whatsapp`, `telegram`, `eitaa`, `youtube`, `dm`, `chat`, `chat_bk`, `msg_check`, `msg_halfcheck` → پایش شبکه‌های اجتماعی و پیام‌رسان‌ها
`phone_call`, `camera`, `camera_snapshot`, `photography`, `video_record`, `sound_record`, `mirror`, `live_screen`, `realtime_preview`, `shutter` → پایش تماس/دوربین/صدا/صفحه‌ی زنده
`lockdevice`, `padlock`, `device_lock_intro`, `pincode`, `stopwatch`, `hours_24` → قفل دستگاه و زمان‌بندی
`report`, `pie_chart`, `history`, `menu_recent`, `daily_guide`, `care`, `insurance`, `customer_service` → گزارش‌ها و پشتیبانی
`sos_sound` → دکمه‌ی SOS
`app_store`, `play`, `blocked`, `browser` → کنترل نصب/اجرای برنامه‌ها

## ۹. پیکربندی Firebase/سرویس‌ها (Recovered از `res/values/strings.xml`)

| کلید | مقدار |
|---|---|
| project_id | `pinaguardianparent` |
| google_app_id | `1:978464408910:android:f17e7323a60b0165c3ca1f` |
| gcm_defaultSenderId | `978464408910` |
| google_storage_bucket | `pinaguardianparent.firebasestorage.app` |
| google_api_key | `AIzaSyBzt6k-dWSZVIkIiwHNpHmrRoJqpvzwGLk` |
| facebook_app_id | `1291917832861660` |
| facebook_client_token | `f00fc31db2dedd81506df41db1d62170` |

> این مقادیر بخشی از باینری منتشرشده‌اند و برای بازسازی `google-services.json` / `AndroidManifest` لازم‌اند. انتشار بیرونی این فایل ممنوع است (ماده ۱۰).

## ۱۰. جدول بازیابی

| بخش | وضعیت | توضیح |
|---|---|---|
| AndroidManifest.xml | **Recovered** | کامل، دیکامپایل‌شده |
| منابع `res/` | **Recovered** | ۱۳۳ XML + تصاویر |
| `assets/flutter_assets/*` | **Recovered** | ۸۸ فایل + shaders + fonts |
| فهرست پلاگین‌ها | **Recovered** | ۳۴ پلاگین با نام دقیق |
| پیکربندی Firebase/FB | **Recovered** | از strings.xml |
| تنظیمات Build (Kotlin/Gradle/Java) | **Recovered** | از kotlin-tooling-metadata |
| کد Kotlin/Java پروژه | **Recovered (ناچیز)** | فقط MainActivity (R8-minified) |
| **کد Dart (کل اپ)** | **Unrecoverable** | `libapp.so` در فایل نیست |
| ساختار صفحات/ویجت‌ها | **Unrecoverable** | وابسته به Dart |
| مدل داده و اسکیمای SQLite | **Unrecoverable** | در زمان اجرا ساخته می‌شود |
| Endpointهای API و منطق شبکه | **Unrecoverable** | وابسته به Dart |
| کلید امضا / keystore | **Unrecoverable** | در APK نیست |
| نام‌های اصلی متغیرها/کلاس‌های Dart | **Unrecoverable** | AOT + بدون symbol |

**درصد بازیابی فعلی: منابع و پوسته ≈ ۱۰۰٪ · منطق برنامه ≈ ۰٪**

## ۱۱. آنچه برای ادامه لازم است

سه فایل (یا یک `.apks`/`.xapk` کامل) از همان نسخه ۲.۷.۶:

1. `split_config.arm64_v8a.apk` — **حیاتی**: `libapp.so` (کد Dart) + `libflutter.so`
2. `split_config.xxhdpi.apk` (و در صورت وجود `config.fa.apk` برای منابع فارسی)
3. در صورت وجود: `split_config.armeabi_v7a.apk`

با `libapp.so` مسیر بازیابی واقعی باز می‌شود:

- **Blutter** → بازسازی snapshot Dart: نام کلاس‌ها، متدها، فیلدها، ساختار آبجکت‌ها و تا حد زیادی بدنه‌ی توابع
- **reFlutter** → وصله‌ی snapshot برای استخراج رشته‌ها و نام‌ها در زمان اجرا
- استخراج کامل رشته‌های UI، نام Endpointها، کلیدهای DB و کلیدهای API از `libapp.so`
