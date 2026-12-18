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
