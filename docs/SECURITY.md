# امنیت

- فقط HTTPS؛ `usesCleartextTraffic=false` و trust anchor سیستم.
- هیچ JavaScript Bridge ثبت نمی‌شود (`addJavascriptInterface` صفر).
- `allowFileAccess=false`، `allowContentAccess=false`، `allowFileAccessFromFileURLs=false` و `allowUniversalAccessFromFileURLs=false`.
- `mixedContentMode=NEVER_ALLOW`؛ خطای SSL هرگز bypass نمی‌شود.
- Safe Browsing روشن است.
- snapshot با AES-256-GCM و کلید Android Keystore رمزنگاری می‌شود.
- رمز عبور به‌صورت متن ساده ذخیره نمی‌شود.
- کوکی‌ها فقط در WebView می‌مانند و به سرور ثالث ارسال نمی‌شوند.
- `FLAG_SECURE` اختیاری برای جلوگیری از اسکرین‌شات.
- Backup و Device Transfer برای داده‌های نشست غیرفعال است.
- دامنه‌های مجاز: `all-hands.dev` و زیردامنه‌های آن.
- دانلود فقط HTTPS و با پاک‌سازی نام فایل.
- `intent://` فقط به http/https خارجی و بدون Component دلخواه تبدیل می‌شود.
- `evaluateJavascript` فقط برای تزریق CSS انتخاب متن و بدون Bridge استفاده می‌شود؛ صفحه به API بومی دسترسی ندارد.

## نکتهٔ tradeoff

برای پشتیبانی از بازی‌ها و کتابخانه‌های تعاملی، `mediaPlaybackRequiresUserGesture=false` فعال شده است؛ یعنی صفحهٔ راه‌دور می‌تواند بدون لمس کاربر صدا پخش کند. این رفتار فقط برای محتوای HTTPSِ دامنه‌های مجاز و لینک‌های بازشده در WebView اعمال می‌شود.
