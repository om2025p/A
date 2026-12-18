# مستندات OpenHands Cloud Dedicated

این شاخهٔ مستقل، نسخهٔ فارسی مستندات، سورس کامل و فایل نصب اپلیکیشن اندروید **OpenHands Cloud Dedicated** است.

## فهرست

| سند | موضوع |
|---|---|
| [`README.md`](../README.md) | معرفی کامل، قابلیت‌ها، معماری، امنیت و محدودیت‌ها |
| [`INSTALL.md`](INSTALL.md) | نصب APK، هش فایل، هش گواهی امضا و به‌روزرسانی |
| [`BUILD.md`](BUILD.md) | ساخت پروژه، اجرای تست‌ها و Lint، امضا |
| [`ARCHITECTURE.md`](ARCHITECTURE.md) | اجزا، جریان داده، نشست و سرویس پس‌زمینه |
| [`SECURITY.md`](SECURITY.md) | مدل امنیتی و کارهایی که عمداً انجام نمی‌شود |
| [`LIMITATIONS.md`](LIMITATIONS.md) | محدودیت‌های واقعی سمت سرور و اندروید |
| [`TESTING.md`](TESTING.md) | تست‌های واحد، Lint و ماتریس تست دستی |

## مشخصات سریع

- بسته: `dev.openhands.cloud`
- نسخه: `1.2.0` / `versionCode 3`
- حداقل اندروید: ۸.۰ (API 26)
- هدف: اندروید ۱۵ (API 35)
- APK: [`dist/OpenHands-Cloud-Dedicated-1.2.0-release.apk`](../dist/OpenHands-Cloud-Dedicated-1.2.0-release.apk)
- هش نصب: [`INSTALL-HASH.txt`](../INSTALL-HASH.txt)
- سورس کامل: همین شاخه، پوشهٔ `app/` و فایل‌های Gradle

## تغییرات ۱.۲.۰

- WebView سنگین‌تر: `largeHeap`، `offscreenPreRaster`، پخش رسانه بدون لمس اضافی و pinch-zoom.
- نوار تمام‌صفحهٔ مستقل: دکمهٔ خروج دیگر روی محتوای WebView همپوشانی ندارد.
- لینک‌های عمومی `all-hands.dev` و `docs.all-hands.dev` در Chrome Custom Tabs باز می‌شوند.
