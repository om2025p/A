# فایل‌های خروجی و هش نصب

نسخه: **1.17.0** (versionCode `20`)
پکیج: `app.privatemedia.browser`
تاریخ ساخت: 2026-12-10

## هش‌ها

| فایل | بایت | SHA-256 |
|---|---|---|
| `PrivateMediaBrowser-1.17.0-release.apk` | 2,438,600 | `2df37e038e7ce7bfaeabc17df2a659ee2d6f2ff1420c39c5ca3d0782f00341f9` |
| `PrivateMediaBrowser-1.17.0-release.aab` | 5,886,032 | `aee33db7155c885f947a7fc33a6efe8b1bae52d235d4ed6bacf6fd97e2161700` |
| `PrivateMediaBrowser-1.17.0-debug.apk` | 21,103,611 | `01eb09314943a2b748993d2b90b82e2e909ba154e30418c0ad451cbcb6908451` |

برای نصب روزمره، **APK ریلیز** را استفاده کنید: کوچک‌ترین حجم، امضاشده و بهینه‌شده با R8.

## بررسی هش

فایل `SHA256SUMS-1.17.0.txt` در کنار خروجی‌ها قرار دارد.

```bash
# Linux
sha256sum -c SHA256SUMS-1.17.0.txt

# macOS
shasum -a 256 -c SHA256SUMS-1.17.0.txt

# Termux / اندروید
sha256sum PrivateMediaBrowser-1.17.0-release.apk
```

```powershell
# Windows PowerShell
Get-FileHash .\PrivateMediaBrowser-1.17.0-release.apk -Algorithm SHA256
```

هش باید دقیقاً با جدول بالا یکی باشد. اگر نبود، فایل ناقص دانلود شده یا دستکاری شده است؛ نصبش نکنید.

## بررسی امضا

```bash
apksigner verify --print-certs PrivateMediaBrowser-1.17.0-release.apk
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
| 1.16.1 | `PrivateMediaBrowser-1.16.1-release.apk` | `94b29599685ea45362b82c3197bb0e69a621ebcd71536873e79a988259860151` |
| 1.16.0 | `PrivateMediaBrowser-1.16.0-release.apk` | `0c48937d8961ab24baf919eec05d3f8c2979df68d926dd7e8707be25d0ccbf06` |
| 1.15.0 | `PrivateMediaBrowser-1.15.0-release.apk` | `6d9bc72e728ab94433cdbe83f46180e6fa8a1e9eb20af7ede1457d6f61499bdc` |
| 1.14.0 | `PrivateMediaBrowser-1.14.0-release.apk` | `30d5d49b2b84f30f591ec2d501b4977e2e3c49bd39a36b22d162c1e9d77f91cf` |
| 1.13.0 | `PrivateMediaBrowser-1.13.0-release.apk` | `4dfb19eb09b81c46470914a314577a79b5415774ef62b496026dadda78c24aac` |
| 1.12.0 | `PrivateMediaBrowser-1.12.0-release.apk` | `6f21bc8ed8895be8049601acd8b9fce756fd1b74f1d99505bb23d7f11e7ff1f4` |
| 1.11.0 | `PrivateMediaBrowser-1.11.0-release.apk` | `3692f84b5bbc09edfebbe7b981f017638ebed3bc058c1bf7e9920248ab7b1549` |
| 1.10.0 | `PrivateMediaBrowser-1.10.0-release.apk` | `6bd6271c62c818db370c67d160de3744c3a829917d75504582c530bc4b3e1f64` |
| 1.9.1 | `PrivateMediaBrowser-1.9.1-release.apk` | `27042bb256ee1a1bde4ae37002f6f9f2f4ff076ed73dc782225c101cd253fb21` |
| 1.9.0 | `PrivateMediaBrowser-1.9.0-release.apk` | `752f6f109d19d7fca5e3db714581d54a0c3ada48dd5d1288e448ad87de2bc2ce` |
| 1.8.0 | `PrivateMediaBrowser-1.8.0-release.apk` | `ac1c78a60d69a0e048aa8779b7c606ea9337f1ae99cd813777680efbc24b0452` |
| 1.7.0 | `PrivateMediaBrowser-1.7.0-release.apk` | `196cc1bf024b2a85b7a6d14d9af6149eb9b04b681d0d6a07a13dd4e777eb21c7` |
| 1.6.0 | `PrivateMediaBrowser-1.6.0-release.apk` | `fd3d6f71665604feb1086464a02f24a7d5c4bd83f5fb94d54bff04717855c597` |
| 1.5.0 | `PrivateMediaBrowser-1.5.0-release.apk` | `6dfcea43bb4373bb81610fe19ae95160cfbcee029cb5d82333db426018dc22f5` |
| 1.4.0 | `PrivateMediaBrowser-1.4.0-release.apk` | `81cc5f2d4f712c5b1abcfd24d2e533c4dbea0c8657054abc40e8f14704aac4ca` |
| 1.3.0 | `PrivateMediaBrowser-1.3.0-release.apk` | `8ec506d942d12aa5fc047c95180ba0f428ccfede3e18192a9fb45e097bd1244e` |
| 1.2.0 | `PrivateMediaBrowser-1.2.0-release.apk` | `366a9f3a4418300c0b64ab5bfd627f8c15000804ed6e8b3682a3f23cb9fcfde2` |
| 1.1.0 | `PrivateMediaBrowser-1.1.0-release.apk` | `c2b069b11c989f0025f9f04807bbadedb9c770bdeb9c71ea89ebb59d197d621b` |
| 1.0.0 | `app-release.apk` | `58a73c5b…b43fe42b` (نسخهٔ اولیه) |
