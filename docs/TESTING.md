# تست

## تست‌های واحد

| فایل | تعداد |
|---|---:|
| `SandboxDetectorTest` | ۶ |
| `OpenHandsUrlsTest` | ۴ |
| `ReloadGuardTest` | ۶ |
| `SessionSnapshotTest` | ۴ |
| `ErrorClassifierTest` | ۸ |
| **جمع** | **۲۸** |

نتیجه: ۰ failure، ۰ error.

## Lint

`:app:lintRelease` → ۰ error، ۷ warning.

## build

`:app:assembleRelease` → موفق؛ `apksigner verify` → موفق.

## ماتریس تست دستی

این موارد به دلیل نبود Emulator/دستگاه واقعی در محیط ساخت اجرا نشده‌اند و باید روی گوشی بررسی شوند:

- خروج و بازگشت به گفتگو
- خاموش و روشن شدن صفحه
- رفتن به برنامهٔ دیگر و بازگشت
- قطع و وصل اینترنت
- بسته شدن ناگهانی برنامه
- Restart گوشی
- از بین رفتن WebView Renderer
- دریافت خطای `Sandbox no longer available`
- باز شدن لینک خارجی در Chrome Custom Tabs
- ورود/خروج از حالت تمام‌صفحه و نبود همپوشانی دکمهٔ خروج
- باز کردن یک صفحهٔ سنگین/بازی WebGL و بررسی رفتار
