# منابع، هش‌ها و محل فایل‌ها

## ۱. فایل‌های ورودی

| فایل | منبع | حجم | SHA-256 |
|---|---|---|---|
| `فایل نصبی.zip` | Telegram channel `-1002617482597`, msg `861115` | 6,084,489 | `24538dd19809af95a1137c2c832e7e62a40ba8cceb4ff5dbffbf4f0a0ac3a6f1` |
| `base.apk` (والد) | داخل zip بالا | 10,724,316 | `4901140ab890d48d325d367c32f1b273b1832519bb631638eab0b86e04716154` |
| `com.pinaidea.pinaguardian.parent-2.7.6.zip` | msg `861169` | 20,860,050 | `ba1d92de3e1127f3e69ffbd98d5c7c777223a9b460e88481b6656de12e7a1ec9` |
| `com.pinaidea.pinaguardian.child.launcher-0.0.83.zip` | msg `861225` / `861253` | 1,852,433 | `e43b5061fc0bdbff4428d3b6f1f73ba070626dde9eb47680beca5a88d2d1dd0e` |
| `child.apk` (اپ فرزند) | `https://media.pinardin.com/child.apk` | 22,651,641 | `c72d6b82480d519217b3cf42b179cbe76446122966c069ff7bb65cfe2c54550d` |

## ۲. splitهای اپ والد

| فایل | حجم |
|---|---|
| `base.apk` | 10,724,316 |
| `split_config.armeabi_v7a.apk` | 14,762,768 |
| `split_config.xxhdpi.apk` | 69,707 |
| `split_config.fa.apk` | 24,786 |
| `split_config.en.apk` | 28,882 |
| `split_config.ar.apk` | 24,786 |
| `split_config.tr.apk` | 24,786 |

## ۳. آدرس‌های کشف‌شده

```
https://api.pinardin.com/parent/          API
https://api.pinardin.com/getConfigs/      کانفیگ عمومی
https://api.pinardin.com/getPnrdnTexts/   رشته‌های صفحه‌ی نصب
https://media.pinardin.com/installer.apk  نصب‌کننده (2,083,706 B)
https://media.pinardin.com/child.apk      اپ فرزند
https://pnrdn.me/open/                    صفحه‌ی «ارسال به گوشی فرزند»
wss://live.pinardin.com                   سیگنالینگ WebRTC
rtmp://154.91.170.159                     RTMP
socket.pinardin.com                       Socket
```

## ۴. محل نگهداری محلی (خارج از مخزن)

```
/workspace/re-project/00-original/            فایل‌های اصلی (read-only)
/workspace/re-project/10-apktool/             دی‌کامپایل اپ والد
/workspace/re-project/11-child-apktool/       دی‌کامپایل نصب‌کننده
/workspace/re-project/12-childapp-apktool/    دی‌کامپایل اپ فرزند  ← مهم‌ترین
/workspace/re-project/21-child-jadx/          سورس جاوا نصب‌کننده
/workspace/re-project/30-analysis/            تحلیل‌ها، رشته‌ها، لاگ‌ها
/workspace/re-project/30-analysis/config-public.json   کانفیگ کامل سرور (با اعتبارنامه)
/workspace/apk-extractor/                     اپ اندرویدی «استخراج APK»
```

فایل‌های باینری (APK) عمداً در مخزن گیت قرار نگرفته‌اند؛ در مسیرهای بالا نگهداری می‌شوند.

## ۵. ابزارهای استفاده‌شده

| ابزار | نسخه |
|---|---|
| OpenJDK | 21.0.13 |
| apktool | 2.7.0 |
| jadx | 1.5.7 |
| Android SDK | platform 34 · build-tools 34/35 |
| Blutter | آخرین نسخه (فقط arm64 — روی این پروژه قابل استفاده نشد) |

## ۶. یادداشت امنیتی

`getConfigs/` شامل اعتبارنامه‌ی سرور TURN است. مقدار کامل فقط در محیط تحلیل محلی
(`config-public.json`) نگهداری می‌شود و در این مخزن ماسک شده است.
Sentry DSN و کلید PostHog داخل خودِ APK عمومی هستند و در سند ۰۴ ذکر شده‌اند.
