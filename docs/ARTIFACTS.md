# فایل‌های خروجی و هش نصب

نسخه: **1.9.0** (versionCode `10`)
پکیج: `app.privatemedia.browser`
تاریخ ساخت: 2026-12-10

## هش‌ها

| فایل | بایت | SHA-256 |
|---|---|---|
| `PrivateMediaBrowser-1.9.0-release.apk` | 2,354,184 | `752f6f109d19d7fca5e3db714581d54a0c3ada48dd5d1288e448ad87de2bc2ce` |
| `PrivateMediaBrowser-1.9.0-release.aab` | 5,680,723 | `57f2b2304ab0a87d0742d6f1ee51bb89f5180fd7c43e4532fdb3b1a8217a28b2` |
| `PrivateMediaBrowser-1.9.0-debug.apk` | 21,051,915 | `789fc4356baaa08967dd4859e176d4c299a92e801f74393568958d86fd203844` |

برای نصب روزمره، **APK ریلیز** را استفاده کنید: کوچک‌ترین حجم، امضاشده و بهینه‌شده با R8.

## بررسی هش

فایل `SHA256SUMS-1.9.0.txt` در کنار خروجی‌ها قرار دارد.

```bash
# Linux
sha256sum -c SHA256SUMS-1.9.0.txt

# macOS
shasum -a 256 -c SHA256SUMS-1.9.0.txt

# Termux / اندروید
sha256sum PrivateMediaBrowser-1.9.0-release.apk
```

```powershell
# Windows PowerShell
Get-FileHash .\PrivateMediaBrowser-1.9.0-release.apk -Algorithm SHA256
```

هش باید دقیقاً با جدول بالا یکی باشد. اگر نبود، فایل ناقص دانلود شده یا دستکاری شده است؛ نصبش نکنید.

## بررسی امضا

```bash
apksigner verify --print-certs PrivateMediaBrowser-1.9.0-release.apk
```

مقدار مورد انتظار:

```
Signer #1 certificate DN: CN=Private Media Browser, OU=Android, O=Private, L=NA, ST=NA, C=IR
Signer #1 certificate SHA-256 digest: 471a9d06fb847730e3c888e4ddffc80ddc20ce79830b1807c485047461c7d359
```

اگر گواهی متفاوت بود، APK از منبع دیگری ساخته شده و به‌روزرسانی روی نسخهٔ قبلی نصب نمی‌شود.

## بازسازی هش‌ها

بعد از هر بیلد، این اسکریپت فایل‌ها را به `dist/` کپی و هش‌ها را بازتولید می‌کند:

```bash
./tools/hash-artifacts.sh
```

خروجی را در همین جدول جای‌گذاری کنید. هش‌ها با هر تغییر کد یا تنظیم بیلد عوض می‌شوند؛ هش قدیمی برای نسخهٔ جدید معتبر نیست.

## آرشیو نسخه‌های قبلی

| نسخه | فایل | SHA-256 |
|---|---|---|
| 1.8.0 | `PrivateMediaBrowser-1.8.0-release.apk` | `ac1c78a60d69a0e048aa8779b7c606ea9337f1ae99cd813777680efbc24b0452` |
| 1.7.0 | `PrivateMediaBrowser-1.7.0-release.apk` | `196cc1bf024b2a85b7a6d14d9af6149eb9b04b681d0d6a07a13dd4e777eb21c7` |
| 1.6.0 | `PrivateMediaBrowser-1.6.0-release.apk` | `fd3d6f71665604feb1086464a02f24a7d5c4bd83f5fb94d54bff04717855c597` |
| 1.5.0 | `PrivateMediaBrowser-1.5.0-release.apk` | `6dfcea43bb4373bb81610fe19ae95160cfbcee029cb5d82333db426018dc22f5` |
| 1.4.0 | `PrivateMediaBrowser-1.4.0-release.apk` | `81cc5f2d4f712c5b1abcfd24d2e533c4dbea0c8657054abc40e8f14704aac4ca` |
| 1.3.0 | `PrivateMediaBrowser-1.3.0-release.apk` | `8ec506d942d12aa5fc047c95180ba0f428ccfede3e18192a9fb45e097bd1244e` |
| 1.2.0 | `PrivateMediaBrowser-1.2.0-release.apk` | `366a9f3a4418300c0b64ab5bfd627f8c15000804ed6e8b3682a3f23cb9fcfde2` |
| 1.1.0 | `PrivateMediaBrowser-1.1.0-release.apk` | `c2b069b11c989f0025f9f04807bbadedb9c770bdeb9c71ea89ebb59d197d621b` |
| 1.0.0 | `app-release.apk` | `58a73c5b…b43fe42b` (نسخهٔ اولیه) |
