# OpenHands Cloud Dedicated

اپلیکیشن اندروید اختصاصی برای استفادهٔ طولانی‌مدت از `https://app.all-hands.dev` با رابط فارسی، تم تاریک، و نگهداری حداکثری وضعیت WebView.

این پروژه یک «WebView ساده» نیست؛ یک لایهٔ مدیریت نشست، سرویس Foreground، ذخیره‌سازی رمزنگاری‌شده، تشخیص خطای Sandbox و بازیابی وضعیت است. با این حال، محدودیت‌های واقعی اندروید و سرور OpenHands در انتهای همین سند صادقانه توضیح داده شده‌اند.

---

## تحویل

| مورد | مسیر |
|---|---|
| APK قابل نصب (Release، امضاشده) | `dist/OpenHands-Cloud-Dedicated-1.4.0-release.apk` |
| SHA-256 همین APK | `dist/OpenHands-Cloud-Dedicated-1.4.0-release.apk.sha256` |
| سورس کامل (ZIP، بدون keystore) | `dist/OpenHands-Cloud-Dedicated-1.4.0-source.zip` |
| خروجی مستقیم Gradle | `app/build/outputs/apk/release/app-release.apk` |
| APK دیباگ | `app/build/outputs/apk/debug/app-debug.apk` |
| سورس کامل در workspace | همین مخزن (`/workspace/project`) |
| تست‌های واحد | `app/src/test/java/...` |
| گزارش Lint | `app/build/reports/lint-results-release.html` |

مشخصات build:

- `applicationId`: `dev.openhands.cloud`
- `minSdk`: 26 (Android 8.0)
- `targetSdk` / `compileSdk`: 35
- `versionName`: `1.4.0`
- `versionCode`: `5`
- امضا: keystore محلی `release.keystore` (4096-bit RSA) + `keystore.properties` (هر دو gitignored)

> APK موجود با keystore محلی همین محیط امضا شده است. برای انتشار در Google Play، keystore و رمزهای خودتان را جایگزین کنید و اطلاعات امضا را در جای امن نگه دارید. بدون همان keystore، به‌روزرسانی APK نصب‌شده ممکن نیست.

---

## قابلیت‌ها

### ۱) نگهداری نشست و جلوگیری از Reload

- تنها یک `WebView` در یک `MainActivity` با `launchMode="singleTask"` ساخته می‌شود.
- `onPause`/`onStop` باعث `destroy()` یا `loadUrl()` نمی‌شوند. بازگشت از برنامهٔ دیگر فقط `onResume()` است و هیچ درخواست HTTP تازه‌ای ایجاد نمی‌کند.
- چرخش صفحه و تغییر اندازه/تم با `android:configChanges` مدیریت می‌شود؛ Activity و WebView دوباره ساخته نمی‌شوند.
- کوکی‌ها، DOM Storage، IndexedDB و کش HTTP فعال هستند. `CookieManager.flush()` در `onPause`، پایان صفحه، و خروج فراخوانی می‌شود.
- `WebView.saveState()` در `onSaveInstanceState` و `restoreState()` هنگام بازسازی Activity/پس از process death.
- اسکرول، URL، عنوان و «آخرین وضعیت Sandbox» در یک snapshot رمزنگاری‌شده ذخیره می‌شوند.
- `WebView.setRendererPriorityPolicy(IMPORTANT, false)` برای اینکه Renderer تا حد امکان در پس‌زمینه زنده بماند.
- `onTrimMemory` فقط snapshot را ذخیره می‌کند؛ cache را پاک نمی‌کند و WebView را destroy نمی‌کند.
- `onTaskRemoved` سرویس را (در صورت تنظیم) نگه می‌دارد، اما ادعا نمی‌کند WebView بعد از حذف Task زنده است.

### ۲) سرویس Foreground

- `SessionService` از نوع `specialUse` با اعلان دائمی و قابل مدیریت.
- اعلان، وضعیت اتصال/صفحه/Sandbox را نشان می‌دهد و دکمه‌های «باز کردن»، «بازیابی نشست» و «توقف» دارد.
- گزینه‌های کاربر:
  - اعلان دائمی روشن/خاموش
  - ادامهٔ سرویس بعد از حذف Task
  - بیدار نگه‌داشتن CPU با صفحهٔ خاموش (`PARTIAL_WAKE_LOCK`، فقط وقتی کاربر فعال کند)
  - راهنمای معافیت Battery Optimization
- سرویس صادقانه فقط اولویت پردازش/اعلان/پایش شبکه را فراهم می‌کند؛ WebView را زنده نگه نمی‌دارد و Sandbox سمت سرور را تمدید نمی‌کند.

### ۳) تشخیص `Sandbox no longer available`

- `SandboxDetector` با سه لایه:
  1. متن کوتاه در `role=alert/dialog/status`، `data-testid`های error/toast، یا کلاس‌های error/alert/toast
  2. عنوان صفحه یا کل صفحهٔ خطای کوتاه
  3. خروجی console (فقط برای پیام‌های صریح)
- متن چت طولانی، یا صفحهٔ عادی، به‌تنهایی باعث تشخیص نمی‌شود.
- تشخیص **هیچ تغییری در صفحه ایجاد نمی‌کند**، هیچ Reload یا درخواست مصنوعی/Heartbeat ارسال نمی‌کند، و هیچ درخواستی برای «بازگرداندن» Sandbox نمی‌فرستد.
- بنر واضح فارسی نمایش داده می‌شود: «Sandbox از دست رفته و قابل بازیابی نیست».
- دکمه‌ها: «فهرست گفتگوها» (و از آنجا شروع گفتگوی جدید)، «بررسی مجدد»، «بستن».
- تا زمانی که کاربر خودش تصمیم نگیرد، صفحه و محتوای قابل‌دسترس حفظ می‌شوند.
- Reload دستی در این حالت هشدار دارد و هرگز پیام موفقیت جعلی نمایش داده نمی‌شود.

### ۴) طبقه‌بندی خطا و محافظ Reload

- خطاهای شبکه، DNS، Timeout، SSL، HTTP، Renderer و Safe Browsing جدا هستند.
- SSL هرگز bypass نمی‌شود (`handler.cancel()`).
- خطاهای HTTP 401/403 به خود SPA سپرده می‌شوند تا صفحهٔ ورود کار کند.
- حداکثر ۳ تلاش خودکار در ۱۰ دقیقه، با فاصلهٔ حداقل ۴ ثانیه و backoff تا ۶۰ ثانیه.
- بعد از ۵ Reload دستی در یک دقیقه، تأیید اضافی گرفته می‌شود.
- خطای Sandbox هرگز از مسیر auto-retry عبور نمی‌کند.
- خطای شبکه پس از بازگشت اینترنت حداکثر یک تلاش خودکار می‌گیرد؛ حلقهٔ بی‌نهایت وجود ندارد.

### ۵) بازیابی هوشمند

- پس از process death یا Restart گوشی: آخرین URL گفتگو، عنوان، اسکرول و وضعیت ورود (کوکی/Storage) بازیابی می‌شوند.
- قبل از Reload، وجود WebView سالم بررسی می‌شود.
- در صورت از بین رفتن Renderer، WebView جدید ساخته می‌شود و همان URL/اسکرول بازیابی می‌شود. حداکثر ۳ بازیابی Renderer در ۲ دقیقه به‌صورت خودکار؛ بعد از آن، بازیابی دستی.
- اگر Activity به‌طور ناخواسته بسته شود، `savedInstanceState` و snapshot رمزنگاری‌شده دو لایهٔ بازیابی هستند.

### ۶) رابط کاربری

- تمام UI اختصاصی برنامه فارسی و RTL است.
- ابزار بالا: عنوان OpenHands، وضعیت اتصال/صفحه/Sandbox، دکمه‌های Reload، بازیابی، فهرست گفتگوها و منوی تنظیمات.
- بنرهای جداگانه برای آفلاین، شبکهٔ محدود، Sandbox از دست رفته، Renderer، بازیابی خودکار و مجوز اعلان.
- صفحهٔ خطای بومی با دکمه‌های «تلاش مجدد»، «فهرست گفتگوها» و «تنظیمات شبکه».
- صفحهٔ تنظیمات فارسی:
  - وضعیت شبکه/صفحه/سرویس/Sandbox/آخرین ذخیره/URL
  - ذخیرهٔ دستی وضعیت و بازیابی نشست
  - اعلان دائمی، ادامه بعد از حذف Task، Wake Lock، Battery Optimization
  - بازیابی خودکار، تشخیص Sandbox، فاصلهٔ بررسی، Pause Timers، Auto Retry
  - لینک‌های خارجی، Chrome Custom Tabs، جلوگیری از اسکرین‌شات، پاک‌سازی کامل نشست
  - نسخه و توضیح محدودیت سرور
- منوی «تمام‌صفحه» برای پنهان‌کردن نوار ابزار اصلی و نوارهای سیستم. هیچ دکمهٔ شناوری روی محتوا نیست؛ خروج با یک بار زدن دکمهٔ بازگشت گوشی انجام می‌شود.
- انتخاب و کپی متن: با لمس طولانی متن، انتخاب و Copy بومی اندروید فعال است. گزینهٔ «انتخاب و کپی متن» در منو هم CSS/JS لازم را دوباره اعمال می‌کند.
- خود OpenHands دستکاری نمی‌شود؛ هیچ CSS/JS تزریقی برای تغییر رابط سایت وجود ندارد. تنها اسکریپت‌ها read-only برای تشخیص و اسکرول هستند.

### ۷) امنیت

- فقط HTTPS؛ `usesCleartextTraffic=false` و `network-security-config` با trust anchor سیستم (بدون user CA).
- هیچ JavaScript Bridge ثبت نمی‌شود (`addJavascriptInterface` صفر).
- `allowFileAccess=false`، `allowContentAccess=false`، `allowFileAccessFromFileURLs=false`، `allowUniversalAccessFromFileURLs=false`.
- `mixedContentMode=NEVER_ALLOW`، Safe Browsing روشن، SSL error رد می‌شود.
- snapshot با AES-256-GCM و کلید Android Keystore رمزنگاری می‌شود؛ رمز عبور به‌صورت plain ذخیره نمی‌شود.
- کوکی‌ها فقط در پروفایل خصوصی WebView می‌مانند و به هیچ سرور ثالثی ارسال نمی‌شوند.
- `FLAG_SECURE` اختیاری برای جلوگیری از اسکرین‌شات/ضبط.
- Backup و Device Transfer برای داده‌های نشست غیرفعال است.
- دامنه‌های مجاز: `all-hands.dev` و زیردامنه‌های آن. Deep link فقط `https://app.all-hands.dev` و `openhandscloud://open?url=...` را می‌پذیرد.
- WebView Debugging فقط در build دیباگ فعال است.

### ۸) دانلود و لینک خارجی

- دانلود فقط HTTPS و از طریق `DownloadManager`، با كوكی و Referer در صورت OpenHands بودن دامنه.
- نام فایل پاک‌سازی می‌شود (path traversal و کاراکترهای خطرناک).
- مجوز `WRITE_EXTERNAL_STORAGE` فقط برای API ≤ 28.
- لینک‌های خارجیِ کاربر (کلیک واقعی) به‌صورت پیش‌فرض در **Chrome Custom Tabs** باز می‌شوند؛ بنابراین WebView گفتگو و نشست آن دست‌نخورده می‌ماند.
- لینک‌های عمومی صفحهٔ اصلی مانند `docs.all-hands.dev`، `www.all-hands.dev` و `all-hands.dev` هم در تب موقت باز می‌شوند؛ فقط میزبان اصلی `app.all-hands.dev` و مسیرهای احراز هویت داخل WebView می‌مانند.
- لینک‌های پیش‌نمایش Sandbox مانند `work-1-....prod-runtime.all-hands.dev/view/...` به‌صورت اجباری در Chrome Custom Tabs باز می‌شوند؛ حتی اگر گزینهٔ لینک خارجی خاموش باشد.
- لینک‌هایی که با `target=_blank` یا `window.open` باز می‌شوند هم گرفته می‌شوند و به Custom Tabs یا تب WebView داخلی هدایت می‌شوند.
- اگر Chrome Custom Tabs در دسترس نباشد یا باز نشود، لینک HTTPS در یک **تب WebView داخلی** با همان کوکی‌ها و نشست باز می‌شود؛ بنابراین لینک بی‌پاسخ نمی‌ماند.
- اگر Chrome نصب نباشد، لینک HTTPS ابتدا در تب WebView داخلی باز می‌شود و در صورت ناموفق بودن، مرورگر پیش‌فرض جایگزین می‌شود. این رفتار در تنظیمات با کلید «استفاده از Chrome Custom Tabs برای صفحات موقت» قابل خاموش‌کردن است.
- صفحات احراز هویت (GitHub، Google، GitLab، Bitbucket، Microsoft، Apple، Keycloak) و مسیرهای login/OAuth همچنان داخل WebView می‌مانند تا نشست ورود حفظ شود. ریدایرکت‌های بدون کلیک کاربر هم داخل WebView اجرا می‌شوند.
- `intent://` فقط به http/https خارجی و بدون Component دلخواه تبدیل می‌شود.

### ۹) Chrome Custom Tabs و حالت تمام‌صفحه

- `androidx.browser` فقط برای لینک‌های خارجیِ http/https که کاربر روی آن‌ها کلیک می‌کند استفاده می‌شود؛ صفحات اصلی `app.all-hands.dev`، لینک‌های احراز هویت و ریدایرکت‌های OAuth در WebView می‌مانند.
- Chrome با `CustomTabsClient.getPackageName(..., listOf("com.android.chrome"), true)` انتخاب می‌شود؛ اگر در دسترس نباشد یا باز نشود، تب WebView داخلی و سپس مرورگر پیش‌فرض جایگزین می‌شوند.
- Custom Tabs کوکی‌های WebView را به اشتراک نمی‌گذارد. این عمداً برای «صفحات موقت» است؛ برای ورود به حساب، صفحهٔ احراز هویت در WebView باز می‌شود.
- حالت تمام‌صفحه از منوی اصلی فعال می‌شود: نوار ابزار اصلی و نوارهای وضعیت/ناوبری پنهان می‌شوند و WebView فضای بیشتری می‌گیرد.
- خروج با یک بار زدن دکمهٔ بازگشت گوشی انجام می‌شود؛ هیچ دکمهٔ شناور یا نواری روی محتوا همپوشانی ندارد.
- وضعیت تمام‌صفحه در `savedInstanceState` ذخیره می‌شود و چرخش صفحه یا بازگشت از Custom Tabs باعث Reload نمی‌شود.

---

### ۱۰) WebView قدرتمند برای کتابخانه‌های سنگین و بازی‌های سه‌بعدی

- `android:hardwareAccelerated="true"` و `android:largeHeap="true"` برای شتاب سخت‌افزاری و سقف حافظهٔ بیشتر.
- `setOffscreenPreRaster(true)` برای آماده‌سازی محتوای خارج از صفحه و روان‌تر شدن canvas/WebGL.
- `useWideViewPort` برای viewport واقعی دستگاه و کتابخانه‌های سنگین؛ حالت overview عمداً خاموش است تا رابط OpenHands کوچک/بازچینش نشود.
- پخش رسانه بدون نیاز به لمس اضافی (`mediaPlaybackRequiresUserGesture=false`) برای بازی‌ها و کتابخانه‌های تعاملی.
- پشتیبانی از pinch-zoom با کنترل‌های پنهان.
- WebGL/WebGL2 توسط WebView سیستمی و GPU تأمین می‌شود؛ برنامه آن را غیرفعال نمی‌کند.
- محدودیت صادقانه: قدرت واقعی WebGL به نسخهٔ WebView سیستمی، GPU، RAM و سیاست سازندهٔ گوشی وابسته است. `largeHeap` تضمین نامحدود حافظه نیست و بازی‌های بسیار سنگین ممکن است Renderer را از کار بیندازند؛ مسیر بازیابی Renderer همچنان فعال است.

### ۱۱) انتخاب و کپی متن

- پس از پایان هر صفحه، `TextSelectionSupport` با `evaluateJavascript` قواعد `user-select: text !important` را روی صفحه اعمال می‌کند.
- کلاس‌های `select-none` و هندلرهای `contextmenu`/`selectstart` صفحه تا حد امکان خنثی می‌شوند تا انتخاب بومی WebView کار کند.
- گزینهٔ «انتخاب و کپی متن» در منوی اصلی همان عملیات را دوباره اجرا می‌کند و راهنما نشان می‌دهد.
- هیچ JavaScript Bridge ثبت نمی‌شود؛ صفحه نمی‌تواند به کد بومی دسترسی بگیرد.
- محدودیت: متن داخل canvas، بازی سه‌بعدی، iframeهای cross-origin یا Shadow DOM ممکن است قابل انتخاب نباشد؛ این محدودیت WebView است.

### ۱۲) تب WebView داخلی برای لینک‌های بدون Custom Tabs

- اگر Custom Tabs باز نشود، `TemporaryWebActivity` یک WebView دوم با همان پروفایل کوکی و نشست باز می‌کند.
- این تب نوار ابزار، دکمهٔ بازگشت و نوار پیشرفت دارد و با بستن آن، WebView اصلی و گفتگو دست‌نخورده می‌ماند.
- این تب فقط برای HTTPS است و خطای SSL را bypass نمی‌کند.

## معماری

```
OpenHandsApp
 └─ AppGraph (settings + encrypted snapshot + session repo + network monitor + state bus)
     ├─ MainActivity (singleTask, configChanges)
     │   ├─ WebViewConfigurator (strict, no JS bridge, persistent storage)
     │   ├─ OpenHandsWebViewClient (SSL/HTTP/error classification)
     │   ├─ OpenHandsChromeClient (console, title, file chooser)
     │   ├─ WebSession (single WebView, save/restore, scroll, sandbox, reload guard)
     │   ├─ banners / native error overlay / toolbar / fullscreen mode
     │   └─ file chooser + DownloadManager + Chrome Custom Tabs
     ├─ SettingsActivity (Persian settings)
     ├─ TemporaryWebActivity (fallback in-app WebView tab)
     └─ SessionService (foreground specialUse, notification, network, wakelock)
```

فایل‌های کلیدی:

- `data/SessionSnapshot.kt` — اسکیمای JSON نسخه‌دار، اسکرول، `savedAt`، `sandboxLostAt`، `sandboxEvidence`
- `data/SecureSnapshotStore.kt` — AES-GCM + Android Keystore
- `data/SessionRepository.kt` — صف نوشتن Conflated و Mutex
- `data/SettingsRepository.kt` — DataStore
- `data/NetworkMonitor.kt` — `ConnectivityManager` + `NetworkStatus`
- `web/WebSession.kt` — قلب نگهداری/بازیابی نشست
- `web/SandboxDetector.kt` + `web/PageScripts.kt` — تشخیص read-only
- `web/ReloadGuard.kt` — محدودیت تلاش
- `web/ErrorClassifier.kt` — تفکیک خطا
- `service/SessionService.kt` — Foreground Service
- `MainActivity.kt` / `ui/SettingsActivity.kt` — UI فارسی

---

## ساخت

### پیش‌نیاز

- JDK 17 یا 21
- Android SDK Platform 35 + Build-Tools 35 (یا 34)
- Gradle 8.9 (wrapper موجود است)

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export ANDROID_HOME=/opt/android-sdk
export ANDROID_SDK_ROOT=/opt/android-sdk

./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintRelease
./gradlew :app:assembleRelease
```

### امضا

`keystore.properties` (gitignored) باید در ریشهٔ پروژه باشد:

```properties
storeFile=release.keystore
storePassword=...
keyAlias=openhands
keyPassword=...
```

ساخت keystore جدید:

```bash
keytool -genkeypair -v \
  -keystore release.keystore \
  -alias openhands \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=OpenHands Cloud Dedicated, OU=Mobile, O=Personal, L=Tehran, ST=Tehran, C=IR"
```

اگر `keystore.properties` وجود نداشته باشد، build release بدون امضا ساخته می‌شود. برای انتشار، همیشه keystore و رمزها را جدا و امن نگه دارید.

---

## تست‌ها

### تست‌های واحد اجراشده (موفق)

```bash
./gradlew :app:testDebugUnitTest
```

۲۸ تست در این حوزه‌ها:

- `SandboxDetectorTest` — تشخیص دقیق/کوتاه/console و رد متن‌های طولانی
- `OpenHandsUrlsTest` — HTTPS، دامنه، URL قابل بازیابی، لینک خارجی
- `ReloadGuardTest` — سقف تلاش، فاصله، backoff، حلقهٔ دستی
- `SessionSnapshotTest` — رفت‌وبرگشت JSON، اسکرول، schema، URL گذرا
- `ErrorClassifierTest` — Offline/DNS/Timeout/SSL/HTTP

### محدودیت تست Runtime در این محیط

این محیط `/dev/kvm` و دستگاه/Emulator ندارد؛ بنابراین تست تعاملی روی دستگاه انجام نشده است. Build دیباگ و Release، امضای APK، `apksigner verify`، `aapt dump badging`، تست‌های واحد و Lint اجرا شده‌اند. Lint: **0 error**.

### ماتریس تست دستی روی دستگاه

| سناریو | مراحل | معیار قبولی |
|---|---|---|
| خروج و بازگشت به گفتگو | ورود، باز کردن گفتگو، Home، بازگشت | صفحه Reload نشود؛ DOM/اسکرول/متن تایپ‌شده باقی بماند |
| صفحهٔ خاموش | گفتگو باز، دکمهٔ Power، روشن کردن بعد از ۵ دقیقه | همان WebView و صفحه؛ بدون Reload |
| برنامهٔ دیگر ۵/۱۵/۳۰ دقیقه | Home، اپ دیگر، بازگشت در ۵/۱۵/۳۰ دقیقه | بدون Reload غیرضروری؛ وضعیت گفتگو حفظ شود |
| چرخش صفحه | چرخش در گفتگو | Activity/WebView بازسازی نشود |
| قطع اینترنت | Airplane mode، سپس آنلاین | خطای شبکهٔ بومی؛ حداکثر یک retry خودکار؛ بدون حلقه |
| بسته شدن ناخواسته | Force stop / Kill process، باز کردن مجدد | snapshot و URL گفتگو بازیابی شود |
| Restart گوشی | Restart، باز کردن اپ | URL/وضعیت ورود/اسکرول تا حد امکان بازیابی شود |
| از بین رفتن Renderer | Kill WebView renderer (Developer options → WebView DevTools / `adb shell am kill`) | WebView جدید، همان URL/اسکرول، بدون حلقهٔ بی‌نهایت |
| Sandbox از دست رفته | گرفتن پیام `Sandbox no longer available` | بنر واضح، بدون Reload خودکار، دکمه‌های فهرست/گفتگوی جدید/بررسی مجدد |

نکته: برای تست Renderer در دستگاه واقعی می‌توانید از `adb shell am kill <package>` یا WebView DevTools استفاده کنید. برای تست Sandbox، باید سرور OpenHands واقعاً Sandbox را منقضی کند؛ برنامه هیچ درخواست مصنوعی برای ساخت این وضعیت نمی‌فرستد.

---

## مجوزها

| مجوز | دلیل |
|---|---|
| `INTERNET` | بارگذاری OpenHands |
| `ACCESS_NETWORK_STATE` | پایش اتصال |
| `POST_NOTIFICATIONS` | اعلان سرویس (Android 13+) |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` | سرویس foreground |
| `WAKE_LOCK` | گزینهٔ اختیاری بیدار ماندن CPU |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | راهنمای معافیت باتری |
| `WRITE_EXTERNAL_STORAGE` (maxSdk 28) | ذخیرهٔ دانلود در Downloads در اندروید قدیمی |

`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` و `specialUse` در Google Play نیاز به توجیه policy دارند. اگر قصد انتشار دارید، متن توجیه را مطابق سیاست Play تنظیم کنید.

---

## محدودیت‌های واقعی (مهم)

1. **Sandbox سمت سرور قابل زنده‌سازی نیست.** اگر OpenHands بگوید `Sandbox no longer available`، هیچ WebView، سرویس، Wake Lock یا Heartbeat محلی نمی‌تواند آن را بازگرداند. برنامه فقط تشخیص می‌دهد، هشدار می‌دهد و مسیر «گفتگوی جدید» را پیشنهاد می‌کند.
2. **Foreground Service تضمین ۲۴ ساعته نیست.** Android و سازندگان گوشی (Xiaomi/Huawei/Samsung/…) می‌توانند پردازش را در Doze، Low Memory، یا Battery Saver متوقف کنند. سرویس اولویت را بهتر می‌کند، اما تضمین نمی‌کند WebView یا Renderer زنده بماند.
3. **حفظ DOM/JS به همان نمونهٔ WebView و همان پردازش وابسته است.** اگر سیستم پردازش را بکشد، تنها لایه‌های پشتیبان `saveState`، snapshot رمزنگاری‌شده، کوکی‌ها و DOM Storage هستند؛ DOM زنده بازنمی‌گردد.
4. **HTTP Cache جای DOM/JS زنده را نمی‌گیرد.** این پروژه اولویت را روی نگه‌داشتن همان WebView/Renderer گذاشته و کش را فقط لایهٔ پشتیبان می‌داند.
5. **هیچ Heartbeat یا درخواست مصنوعی برای دور زدن انقضای Sandbox وجود ندارد.** این کار عمداً انجام نشده است.
6. **OAuthهای Popup:** `setSupportMultipleWindows(false)` است. جریان‌های OAuth مبتنی بر redirect همان تب پشتیبانی می‌شوند؛ اگر OpenHands روزی popup جدید باز کند، آن مسیر کار نمی‌کند. این انتخاب برای جلوگیری از چند WebView و نشت نشست است.
7. **Corporate CA / MITM:** فقط system trust anchors پذیرفته می‌شوند. در شبکه‌ای با CA سفارشی، اتصال SSL رد می‌شود (به‌صورت امن).
8. **APK امضاشده با keystore این محیط** برای تست است. برای انتشار، keystore خودتان را جایگزین کنید.

---

## عیب‌یابی سریع

- **صفحه سفید بعد از بازگشت:** تنظیمات → «ذخیره وضعیت»، سپس «بازیابی نشست». اگر Renderer مرده باشد، WebView جدید با همان URL ساخته می‌شود.
- **سرویس فعال نیست:** تنظیمات → «اعلان دائمی» را روشن کنید و مجوز اعلان را بدهید. در Android 13+ اگر مجوز رد شده باشد، دکمهٔ مجوز را بزنید.
- **Battery Optimization:** تنظیمات → «بهینه‌سازی باتری» → معافیت. این کار اختیاری است و بسته به سازنده گوشی رفتار متفاوت دارد.
- **Sandbox از دست رفته:** بنر قرمز را ببندید یا «فهرست گفتگوها» را بزنید و یک گفتگوی جدید بسازید. Reload کردن Sandbox قبلی را برنمی‌گرداند.
- **SSL error:** CA سفارشی یا interception شبکه را بررسی کنید. برنامه عمداً اجازهٔ bypass نمی‌دهد.

---

## مجوز کد

این پروژه برای استفادهٔ شخصی/اختصاصی با OpenHands Cloud ساخته شده است. OpenHands و نشان‌های آن متعلق به صاحبان خود هستند.
