# ساخت و انتشار

## پیش‌نیازها

| مورد | نسخه |
|---|---|
| JDK | ۱۷ |
| Android SDK | Platform 35، Build-Tools 35 |
| Gradle | از طریق wrapper پروژه |

## ساخت

```bash
# تست‌ها (واحد، بدون دستگاه)
./gradlew testDebugUnitTest

# نسخهٔ دیباگ
./gradlew assembleDebug
# خروجی: app/build/outputs/apk/debug/app-debug.apk

# نسخهٔ ریلیز (امضا شده)
./gradlew assembleRelease
# خروجی: app/build/outputs/apk/release/app-release.apk
```

## امضا

کلید از این مسیرها خوانده می‌شود (به ترتیب اولویت):

1. متغیر محیطی `IMANA_KEYSTORE` (مسیر فایل `.jks`)
2. `keystore/imana-release.jks` داخل پروژه

رمزها با `IMANA_KEYSTORE_PASSWORD`، `IMANA_KEY_ALIAS`، `IMANA_KEY_PASSWORD` داده می‌شوند.
اگر کلید نبود، `assembleRelease` نسخهٔ بدون امضا می‌سازد — برای نصب روی گوشی
همیشه نسخهٔ امضاشده را استفاده کن.

## نسخه‌بندی

| فیلد | قاعده |
|---|---|
| `versionCode` | عدد صحیح، هر انتشار +۱ (الان ۲۶) |
| `versionName` | `major.minor.patch` (الان `2.2.2`) |

هر تغییر قابل نصب باید هر دو را بالا ببرد؛ وگرنه اندروید آپدیت را رد می‌کند
(و کاربر فکر می‌کند فایل خراب است 😅).

## چک‌لیست انتشار

1. `./gradlew testDebugUnitTest` → صفر خطا
2. `./gradlew assembleDebug assembleRelease`
3. `aapt2 dump badging app-release.apk | head -1` → `versionCode` و `versionName` درست
4. نصب روی دستگاه واقعی و ارسال/دریافت یک پیام واقعی
5. ثبت تغییرات در `docs/CHANGELOG.md`
6. کامیت و پوش؛ تگ اختیاری: `git tag v2.2.2`

## ساختار کد

```
app/src/main/java/ir/imana/messenger/
├── data/        مخزن داده، Room، تنظیمات، همگام‌سازی دفترچه
├── outbox/      صف ارسال، Undo Send، آلارم‌ها، بازیابی پس از ری‌استارت
├── sms/         GsmUtils، SmsSender، گیرنده‌ها، وضعیت تحویل
├── popup/       PopupActivity، PopupPolicy، PopupRouter
├── service/     HeadlessSmsSendService (لازمهٔ نقش پیامک پیش‌فرض)
├── ui/          Compose: صفحات، تم، کامپوننت‌ها
├── util/        شماره‌ها، زمان شمسی، اعلان‌ها، جستجو، لاگر کرش
└── di/          ServiceLocator (تزریق دستی، بدون Hilt)
```
