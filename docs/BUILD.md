# ساخت پروژه

## پیش‌نیاز

- JDK 21
- Android SDK 35
- Android Build Tools 35.0.0
- Gradle Wrapper موجود در پروژه

## دستورات

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export ANDROID_HOME=/opt/android-sdk
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
```

خروجی release:

```text
app/build/outputs/apk/release/app-release.apk
```

## امضا

فایل‌های `release.keystore` و `keystore.properties` عمداً در این شاخه نیستند. برای build امضاشده، فایل keystore خودتان را در ریشهٔ پروژه قرار دهید و `keystore.properties` را بسازید:

```properties
storeFile=release.keystore
storePassword=...
keyAlias=...
keyPassword=...
```

برای build بدون امضا یا debug از `:app:assembleDebug` استفاده کنید.

## وضعیت build نسخهٔ ۱.۲.۰

- `:app:testDebugUnitTest` → ۲۸ تست، ۰ خطا
- `:app:lintRelease` → ۰ error، ۷ warning
- `:app:assembleRelease` → موفق
- `apksigner verify` → موفق
