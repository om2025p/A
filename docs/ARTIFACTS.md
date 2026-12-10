# فایل‌های خروجی و هش نصب

نسخه: **1.5.0** (versionCode `6`)
پکیج: `app.privatemedia.browser`
تاریخ ساخت: 2026-12-10

## هش‌ها

| فایل | بایت | SHA-256 |
|---|---|---|
| `PrivateMediaBrowser-1.5.0-release.apk` | 2,337,804 | `6dfcea43bb4373bb81610fe19ae95160cfbcee029cb5d82333db426018dc22f5` |
| `PrivateMediaBrowser-1.5.0-release.aab` | 5,619,599 | `a32d22994851fd278970783453983b4423490c258113c78d80e0e5a02e5c96c4` |
| `PrivateMediaBrowser-1.5.0-debug.apk` | 20,938,936 | `c263b9e5b52011a93b545ca6135260f0c0d2baaa1674be47588953d40f7d1593` |

برای نصب روزمره، **APK ریلیز** را استفاده کنید: کوچک‌ترین حجم، امضاشده و بهینه‌شده با R8.

## بررسی هش

فایل `SHA256SUMS-1.5.0.txt` در کنار خروجی‌ها قرار دارد.

```bash
# Linux
sha256sum -c SHA256SUMS-1.5.0.txt

# macOS
shasum -a 256 -c SHA256SUMS-1.5.0.txt

# Termux / اندروید
sha256sum PrivateMediaBrowser-1.5.0-release.apk
```

```powershell
# Windows PowerShell
Get-FileHash .\PrivateMediaBrowser-1.5.0-release.apk -Algorithm SHA256
```

هش باید دقیقاً با جدول بالا یکی باشد. اگر نبود، فایل ناقص دانلود شده یا دستکاری شده است؛ نصبش نکنید.

## بررسی امضا

```bash
apksigner verify --print-certs PrivateMediaBrowser-1.5.0-release.apk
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
| 1.4.0 | `PrivateMediaBrowser-1.4.0-release.apk` | `81cc5f2d4f712c5b1abcfd24d2e533c4dbea0c8657054abc40e8f14704aac4ca` |
| 1.4.0 | `PrivateMediaBrowser-1.4.0-release.aab` | `165b57213c1a052367446121b803ad11fbbcd68cd6155da79af6a5178eff5701` |
| 1.3.0 | `PrivateMediaBrowser-1.3.0-release.apk` | `8ec506d942d12aa5fc047c95180ba0f428ccfede3e18192a9fb45e097bd1244e` |
| 1.3.0 | `PrivateMediaBrowser-1.3.0-release.aab` | `7ae6507738ffed8c832812f2a064064f99010e33e7236ed9764127e5c87f4588` |
| 1.2.0 | `PrivateMediaBrowser-1.2.0-release.apk` | `366a9f3a4418300c0b64ab5bfd627f8c15000804ed6e8b3682a3f23cb9fcfde2` |
| 1.2.0 | `PrivateMediaBrowser-1.2.0-release.aab` | `3601bcfd06f22c9fcfd3aaeaf09ee7db0459d941210805c784402f5964e166ed` |
| 1.1.0 | `PrivateMediaBrowser-1.1.0-release.apk` | `c2b069b11c989f0025f9f04807bbadedb9c770bdeb9c71ea89ebb59d197d621b` |
| 1.1.0 | `PrivateMediaBrowser-1.1.0-release.aab` | `2b0f9537647fe74b2ac6040bd33dd966f5cbcb8976b4ea846afa211e36ce9934` |
| 1.0.0 | `app-release.apk` | `58a73c5b…b43fe42b` (نسخهٔ اولیه) |
