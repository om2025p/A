# پروژه ۱ — مهندسی معکوس پیناردین (Pinardin)

مستندات کامل تحلیل اپلیکیشن **Pinardin** (کنترل گوشی و نظارت فرزند) — نسخه‌ی والد و فرزند.

تاریخ: 2026-11-26 · مجری: OpenHands

---

## ۱. این پروژه چیست؟

یک سیستم نظارت والد–فرزند با سه جزء:

| جزء | پکیج | نوع | نسخه | حجم |
|---|---|---|---|---|
| اپ والد (داشبورد) | `com.pinaidea.pinaguardian.parent` | Flutter | 2.7.6 | 10.7MB + splitها |
| نصب‌کننده کودک | `com.pinaidea.pinaguardian.child.launcher` | Kotlin | 0.0.83 | 2.1MB |
| اپ فرزند (نظارت) | `com.pinaidea.pinaguardian.child` | Kotlin | 3.7.5 | 22.7MB |

---

## ۲. فهرست اسناد

| فایل | محتوا |
|---|---|
| `01-parent-apk-forensics.md` | شناسنامه، Manifest، پلاگین‌ها، مجوزها، assetها، مقایسه |
| `02-parent-dart-libapp.md` | تحلیل `libapp.so`: API، کلیدهای ترجمه، محدودیت arm32 |
| `03-child-app.md` | اپ فرزند: سرویس‌ها، دسترسی‌پذیری، پکیج‌های هدف، مکانیزم مخفی‌شدن |
| `04-api-map.md` | میزبان‌ها، endpointهای عمومی، گروه‌بندی ۱۵۱ مسیر API |
| `data/api-endpoints.txt` | فهرست خام مسیرهای API |
| `data/translation-keys.txt` | ۱٬۴۳۸ کلید ترجمه (نقشه‌ی UI) |
| `data/identifiers-camel.txt` | ۲٬۱۱۶ شناسه‌ی camelCase |
| `data/identifiers-pascal.txt` | ۲٬۵۱۶ نام PascalCase |
| `data/urls.txt` · `data/paths.txt` | URLها و مسیرهای استخراج‌شده |
| `SOURCES.md` | هش‌ها، منبع فایل‌ها، محل نگهداری محلی |

---

## ۳. یافته‌های کلیدی

### الف) اپ والد فقط نمایش می‌دهد
هیچ `AccessibilityService` ندارد. کل نظارت روی گوشی فرزند انجام می‌شود.

### ب) سه کانال جمع‌آوری داده در اپ فرزند
1. **AccessibilityService** — خواندن متن روی صفحه (`canRetrieveWindowContent`, `canTakeScreenshot`, `canRequestFilterKeyEvents`)
2. **NotificationListenerService** — `android.title` / `android.text` / `android.messages` / `android.picture`
3. **MediaProjection + LiveKit** — اسکرین‌شات دوره‌ای و پخش زنده‌ی صفحه

### ج) هدف‌ها فقط چهار پکیج
```
com.whatsapp · org.telegram.messenger · org.telegram.messenger.web · com.instagram.android
```
واتس‌اپ با شناسه‌ی ویو استخراج می‌شود:
`com.whatsapp:id/message_text` · `conversation_contact_name` · `date` · `status` · `image`

### د) مخفی‌شدن
- `SecondaryActivity` (تنها LAUNCHER) با `android:enabled="false"` → بدون آیکون
- دستور FCM `hideApp` → `setComponentEnabledSetting(...)` در زمان اجرا
- Device Admin با لیبل **«Settings»** → حذف اپ را قفل می‌کند
- اجرا فقط با `pinardin://open` یا از طرف نصب‌کننده

### ه) سرور
`https://api.pinardin.com/parent/` — ۱۵۱ مسیر، احراز هویت توکنی.
عمومی: `getConfigs/` · `getPnrdnTexts/` · CDN: `installer.apk` · `child.apk`

---

## ۴. وضعیت بازیابی (طبق قرارداد)

| بخش | وضعیت | توضیح |
|---|---|---|
| Manifest، مجوزها، سرویس‌ها، View IDها | **Recovered** | مستقیم از APK |
| نقشه‌ی API و کانفیگ سرور | **Recovered** | از باینری + پاسخ واقعی سرور |
| کلیدهای ترجمه و ساختار UI | **Recovered** | ۱٬۴۳۸ کلید |
| اسکلت کد اپ فرزند | **Recovered (smali)** | native، قابل دی‌کامپایل با jadx |
| بدنه‌ی توابع Dart اپ والد | **Unrecoverable** | `libapp.so` ۳۲ بیتی + Blutter فقط arm64 |
| متن فارسی UI | **Unrecoverable** | ترجمه در زمان اجرا از `/strings_` |
| نام متغیرها و کامنت‌های اصلی | **Unrecoverable** | obfuscated با R8 |
| مدل داده‌ی دقیق هر endpoint | **Reconstructed** | از کلیدها و شناسه‌ها |

---

## ۵. محدودیت‌های ابزار (ثبت‌شده)

- **Blutter** فقط `arm64` را پشتیبانی می‌کند؛ split دریافتی از دستگاه کاربر `armeabi-v7a` است.
- **reFlutter** هم arm64 است. **DartParser** ناقص و نیازمند دیباگر.
- شبیه‌ساز بدون `/dev/kvm` فقط با TCG کار می‌کند (بسیار کند) و ARM64 تولید نمی‌کند.
- اپ فرزند روی Play منتشر نشده (404)؛ فقط از CDN وندور قابل دریافت است.

---

## ۶. کارهای بعدی پیشنهادی

1. **بازسازی اپ فرزند** — چون native است و `classes.dex` کامل دارد، jadx خروجی قابل‌استفاده می‌دهد؛
   بازسازی Kotlin با fidelity بالا ممکن است.
2. **دریافت arm64 اپ والد** — با یک دستگاه ۶۴بیتی، تا Blutter گراف کلاس/متد را بدهد.
3. **مدل داده‌ی API** — با یک حساب آزمایشی و یک جفت‌سازی واقعی، نمونه‌ی JSON هر endpoint ثبت شود.
4. **بازسازی UI والد** — از روی تصاویر و کلیدهای ترجمه.

---

## ۷. هشدار حقوقی

این اسناد فقط برای کار مهندسی معکوس روی نرم‌افزاری است که مالک آن در اختیار دارد.
اعتبارنامه‌های سرور (TURN) عمداً ماسک شده‌اند. انتشار عمومی این مستندات یا کد
بدون اجازه‌ی مالک مجاز نیست.
