# معماری

```text
OpenHandsApp
 └─ AppGraph
     ├─ SettingsRepository (DataStore)
     ├─ SecureSnapshotStore (Android Keystore + AES-GCM)
     ├─ SessionRepository
     ├─ NetworkMonitor
     └─ AppStateBus
         ├─ MainActivity (singleTask)
         │   ├─ WebViewConfigurator
         │   ├─ OpenHandsWebViewClient
         │   ├─ OpenHandsChromeClient
         │   ├─ WebSession
         │   ├─ TextSelectionSupport
         │   ├─ بنرها و صفحهٔ خطای بومی
         │   └─ دانلود، فایل‌چوزر و Chrome Custom Tabs
         ├─ TemporaryWebActivity (تب WebView جایگزین)
         ├─ SettingsActivity
         └─ SessionService (Foreground، specialUse)
```

## حفظ نشست

- یک WebView واحد در MainActivity.
- `configChanges` برای چرخش صفحه و تغییر اندازه/تم.
- `saveState()` / `restoreState()` و snapshot رمزنگاری‌شده.
- URL، عنوان، اسکرول و وضعیت Sandbox در snapshot.
- کوکی‌ها، DOM Storage، IndexedDB و کش HTTP فعال.

## WebView سنگین

- `hardwareAccelerated` و `largeHeap` در Manifest.
- `setOffscreenPreRaster(true)` برای canvas/WebGL.
- `mediaPlaybackRequiresUserGesture=false` برای بازی‌ها و کتابخانه‌های تعاملی.
- `useWideViewPort=true` و zoom فعال؛ `loadWithOverviewMode` خاموش تا رابط OpenHands بازچینش نشود.
- WebGL/WebGL2 توسط WebView سیستمی و GPU تأمین می‌شود.

## انتخاب متن

- `TextSelectionSupport` پس از پایان صفحه CSS `user-select: text !important` را تزریق می‌کند.
- کلاس‌های `select-none` و هندلرهای `contextmenu`/`selectstart` خنثی می‌شوند.
- هیچ JavaScript Bridge ثبت نمی‌شود.
- گزینهٔ «انتخاب و کپی متن» در منو همین عملیات را دوباره اجرا می‌کند.

## خطا و Sandbox

- `ErrorClassifier` خطای شبکه، DNS، Timeout، SSL، HTTP، Renderer و Safe Browsing را جدا می‌کند.
- `SandboxDetector` پیام `Sandbox no longer available` را در سه لایه بررسی می‌کند.
- تشخیص Sandbox هیچ Reload یا درخواست مصنوعی/Heartbeat ایجاد نمی‌کند.
- `ReloadGuard` از حلقهٔ Reload بی‌نهایت جلوگیری می‌کند.

## لینک‌ها و تمام‌صفحه

- لینک خارجیِ کلیک‌شده، لینک‌های عمومی `all-hands.dev` و میزبان‌های `*.prod-runtime.all-hands.dev` در Chrome Custom Tabs باز می‌شوند.
- `target=_blank` و `window.open` با `WebChromeClient.onCreateWindow` گرفته می‌شوند.
- اگر Custom Tabs باز نشود، `TemporaryWebActivity` یک تب WebView با همان کوکی‌ها باز می‌کند.
- `app.all-hands.dev`، مسیرهای احراز هویت و ریدایرکت‌های OAuth در WebView اصلی می‌مانند.
- حالت تمام‌صفحه دکمهٔ شناور ندارد؛ خروج با یک بار زدن دکمهٔ بازگشت گوشی انجام می‌شود.
