# فایل‌های خروجی و هش نصب

نسخه: **1.2.0** (versionCode `3`)
پکیج: `app.privatemedia.browser`
تاریخ ساخت: 2026-12-09

## هش‌ها

| فایل | بایت | SHA-256 |
|---|---|---|
| `PrivateMediaBrowser-1.2.0-release.apk` | 2,305,032 | `366a9f3a4418300c0b64ab5bfd627f8c15000804ed6e8b3682a3f23cb9fcfde2` |
| `PrivateMediaBrowser-1.2.0-release.aab` | 5,561,250 | `3601bcfd06f22c9fcfd3aaeaf09ee7db0459d941210805c784402f5964e166ed` |
| `PrivateMediaBrowser-1.2.0-debug.apk` | 20,906,168 | `8b625b2716a436c7cb40d5e549855438e5060f09d0099a760164698950d1718e` |

برای نصب روزمره، **APK ریلیز** را استفاده کنید: کوچک‌ترین حجم، امضاشده و بهینه‌شده با R8.

## بررسی هش

فایل `SHA256SUMS-1.2.0.txt` در کنار خروجی‌ها قرار دارد.

```bash
# Linux
sha256sum -c SHA256SUMS-1.2.0.txt

# macOS
shasum -a 256 -c SHA256SUMS-1.2.0.txt

# Termux / اندروید
sha256sum PrivateMediaBrowser-1.2.0-release.apk
```

```powershell
# Windows PowerShell
Get-FileHash .\PrivateMediaBrowser-1.2.0-release.apk -Algorithm SHA256
```

هش باید دقیقاً با جدول بالا یکی باشد. اگر نبود، فایل ناقص دانلود شده یا دستکاری شده است؛ نصبش نکنید.

## بررسی امضا

```bash
apksigner verify --print-certs PrivateMediaBrowser-1.2.0-release.apk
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
| 1.1.0 | `PrivateMediaBrowser-1.1.0-release.apk` | `c2b069b11c989f0025f9f04807bbadedb9c770bdeb9c71ea89ebb59d197d621b` |
| 1.1.0 | `PrivateMediaBrowser-1.1.0-release.aab` | `2b0f9537647fe74b2ac6040bd33dd966f5cbcb8976b4ea846afa211e36ce9934` |
| 1.0.0 | `app-release.apk` | `58a73c5b…b43fe42b` (نسخهٔ اولیه، در مخزن نگهداری نمی‌شود) |
