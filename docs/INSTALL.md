# نصب و بررسی هش

## فایل نصب

```text
dist/OpenHands-Cloud-Dedicated-1.3.0-release.apk
```

## نصب روی گوشی

```bash
adb install -r dist/OpenHands-Cloud-Dedicated-1.3.0-release.apk
```

این APK با همان keystore نسخه‌های قبلی امضا شده است؛ بنابراین روی نسخهٔ نصب‌شده به‌روزرسانی می‌شود.

## بررسی SHA-256

```bash
sha256sum -c dist/OpenHands-Cloud-Dedicated-1.3.0-release.apk.sha256
```

یا:

```bash
sha256sum -c SHA256SUMS.txt
```

هش کامل و هش گواهی امضا در [`INSTALL-HASH.txt`](../INSTALL-HASH.txt) آمده است.

## مشخصات امضا

- نام گواهی: `CN=OpenHands Cloud Dedicated`
- SHA-256 گواهی: `ed01e0196173f60254208c090b9ccca071d729317ee4533b4500d8b8ba04e25f`

> برای انتشار در Google Play باید keystore و رمزهای خودتان را جایگزین کنید. بدون همان keystore، به‌روزرسانی APK نصب‌شده ممکن نیست.
