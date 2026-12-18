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
         │   ├─ بنرها و صفحهٔ خطای بومی
         │   ├─ حالت تمام‌صفحه
         │   └─ دانلود، فایل‌چوزر و Chrome Custom Tabs
         ├─ SettingsActivity
         └─ SessionService (Foreground، specialUse)
```

## حفظ نشست

- یک WebView واحد در MainActivity.
- `configChanges` برای چرخش صفحه و تغییر اندازه/تم.
- `saveState()` / `restoreState()` و snapshot رمزنگاری‌شده.
- URL، عنوان، اسکرول و وضعیت Sandbox در snapshot.
- کوکی‌ها، DOM Storage، IndexedDB و کش HTTP فعال.

## خطا و Sandbox

- `ErrorClassifier` خطای شبکه، DNS، Timeout، SSL، HTTP، Renderer و Safe Browsing را جدا می‌کند.
- `SandboxDetector` پیام `Sandbox no longer available` را در سه لایه بررسی می‌کند.
- تشخیص Sandbox هیچ Reload یا درخواست مصنوعی/Heartbeat ایجاد نمی‌کند.
- `ReloadGuard` از حلقهٔ Reload بی‌نهایت جلوگیری می‌کند.

## Chrome Custom Tabs و تمام‌صفحه

- لینک خارجیِ کلیک‌شده در Chrome Custom Tabs باز می‌شود.
- OpenHands، مسیرهای احراز هویت و ریدایرکت‌های OAuth در WebView می‌مانند.
- حالت تمام‌صفحه نوار ابزار و نوارهای سیستم را پنهان می‌کند؛ خروج با دکمهٔ شناور یا بازگشت.
