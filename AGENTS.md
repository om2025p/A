# AGENTS.md — حافظهٔ پروژهٔ پیام‌رسان ایمانا

این فایل برای عامل بعدی است. هرچه اینجا نوشته شده، در کد بررسی شده — نه حدس.

## مشخصات پایه

| مورد | مقدار |
|---|---|
| نام | پیام‌رسان ایمانا |
| بسته | `ir.imana.messenger` |
| نسخهٔ فعلی | `2.9.2` (versionCode **43**) |
| minSdk / targetSdk | 29 / 34 |
| زبان و UI | Kotlin + Jetpack Compose (Material 3) |
| ذخیره‌سازی | Room (نسخهٔ DB = 8) |
| DI | دستی، `ServiceLocator` — بدون Hilt/Koin |
| معماری | MVVM، `SmsRepository` تنها منبع داده |

## قیدهای سخت (نقض نکن)

- فقط SMS. **MMS ارسال نمی‌شود**؛ MMS دریافتی فقط اعلان می‌گیرد.
- پیام بلند = Concatenated SMS با UDH، در UI یک حباب.
- زمان پشیمانی پیش‌فرض ۳۰ ثانیه و صف پایدار (بعد از ری‌استارت هم می‌ماند).
- دو تیک فقط با DeliveryReport واقعی. هرگز وضعیت جعلی.
- UI فارسی، RTL، اعداد فارسی. آیکون: پس‌زمینهٔ مشکی + «SMS» سفید با Vazirmatn.
- هیچ داده‌ای به سرور بیرونی نمی‌رود.

## ساخت و تست

```bash
# تست واحد + APK ریلیز
/workspace/toolchain/build.sh --no-daemon --console=plain testDebugUnitTest assembleRelease

# فقط ریلیز
/workspace/toolchain/build.sh --no-daemon --console=plain assembleRelease
```

- اگر `/workspace/toolchain/build.sh` نبود: `JAVA_HOME=/opt/jdk ANDROID_HOME=/workspace/android-sdk` و Gradle **۸.۹** لازم است (AGP جدیدتر از ۸.۷ را رد می‌کند).
- خروجی: `app/build/outputs/apk/release/app-release.apk`
- امضا: `keystore/imana-release.jks` (رمز پیش‌فرض `imana2025`، alias `imana`)؛ قابل بازنویسی با `IMANA_KEYSTORE*`
- تست: JUnit + Robolectric (SDK 33، پین‌شده در `app/src/test/resources/robolectric.properties`)
- **اگر `MessageDao` را تغییر دادی، `FlushFallbackTest.FakeDao` را هم به‌روز کن** — وگرنه بیلد تست می‌شکند.

## نسخه‌بندی

- `app/build.gradle.kts`: `versionCode` و `versionName` را با هم بالا ببر.
- «درباره» از `BuildConfig.VERSION_NAME/VERSION_CODE` می‌خواند (`buildConfig = true`). هیچ متن ثابتی ننویس.

## نقشهٔ کد

| مسیر | کار |
|---|---|
| `data/SmsRepository.kt` | خواندن/نوشتن دفترچهٔ سیستم، ارسال، فلگ‌ها |
| `data/SmsSync.kt` | همگام‌سازی provider → جدول `messages` |
| `data/db/` | Room: `messages`, `thread_flag`, `blocked_number`, `pending_send`, ... |
| `sms/SmsReceiver.kt` | دریافت SMS_DELIVER، فیلتر تبلیغ، اعلان، سکوت |
| `sms/SendWorker`/`OutboxManager` | صف ارسال پایدار و DeliveryReport |
| `data/SpamBlocker.kt` | مسدودسازی خودکار + اعلان ۱۵ ثانیه‌ای با «بازگردانی» |
| `util/SpamDetector.kt` | تشخیص «لغو ۱۱» و کلیدواژه‌های سپر/تبلیغ |
| `util/NoticeTimeout.kt` | زمان ناپدیدشدن اعلان‌ها (۰ = پایدار) |
| `ui/screens/` | صفحه‌ها؛ `SpamSettingsCards.kt` زندان و کلیدواژه‌ها |
| `ui/screens/CollapsibleSection.kt` | بخش جمع‌شو برای فهرست‌های تنظیمات |

## نکات غیربدیهی (اینجا نوشته شده تا دوباره کشف نشود)

1. `setTimeoutAfter` را بعضی لانچرها نادیده می‌گیرند؛ برای همین تایمر داخلی هم هست.
2. فلگ `muted` قبلاً ذخیره می‌شد ولی هیچ‌جا خوانده نمی‌شد؛ حالا `SmsRepository.isMuted(threadId)` در `SmsReceiver` بررسی می‌شود.
3. پیام‌های شماره‌های مسدود در آرشیو سیستم ذخیره می‌شوند؛ زندان آن‌ها را از آرشیو می‌خواند، جدول جدا ندارد.
4. آدرس‌ها در آرشیو ممکن است خام باشند (`+98…`)، ولی مسدودها canonical؛ برای همین `flowByAddresses` با فیلتر `sameNumber` استفاده می‌شود.
5. `ConversationsViewModel` گفتگوهای `blocked` را فیلتر می‌کند — مسدودسازی یعنی پنهان از فهرست، نه حذف.
6. هنگام نوشتن فلگ‌ها همیشه از `withPin/withArchive/withMute/withPopup` استفاده کن تا بقیهٔ فیلدها پاک نشوند.

## تب‌های اختصاصی (۲.۸.۰)

- جدول‌ها: `tab_group(id, name, position, createdAt)` و `tab_member(tabId, address)` — DB v9
- `TabDao` در `data/db/Daos.kt`؛ UI در `ui/screens/TabUi.kt`
- عضوها با کلید پایدار `TabKeys.of(address)` ذخیره می‌شوند: شمارهٔ canonical، و برای فرستندهٔ
  بدون رقم (بانک/تاکسی/فروشگاه) `raw:<متن>`. با `PhoneNumbers.canonical` تنها، همهٔ این‌ها کلید
  خالی می‌گرفتند و درج دوم با `IGNORE` بی‌صدا دور ریخته می‌شد (باگ ۲.۹.۲)
- `addMember` = `REPLACE` (خودترمیمی ردیف قدیمی) · `removeMember` شرط `threadId` را فقط وقتی `> 0` می‌گذارد
- فیلتر در `ConversationsViewModel.conversations` با `tabFilter` (تب + اعضا) انجام می‌شود
- «همه» = `selectedTab == null`؛ تب حذف‌شده انتخاب را به «همه» برمی‌گرداند
- اگر تب انتخاب شده باشد، دکمهٔ + و حالت خالی وسط صفحه فعال می‌شوند

## تحویل نسخه

1. `docs/CHANGELOG.md` را با شمارهٔ نسخه و versionCode به‌روز کن.
2. `docs/RELEASE.md` (جدول نسخه‌ها و SHA-256) و `SHA256SUMS.txt` را به‌روز کن.
3. APK را به پنل (`/workspace/panel/dl/`) و کانال تلگرام بفرست.
4. `docs/FEATURES.md` را صادقانه نگه دار: چیزی که تست ندارد، «انجام‌شده» ننویس.

## فهرست مستندات

`ARCHITECTURE.md`, `BUILD.md`, `CHANGELOG.md`, `DATABASE.md`, `FEATURES.md`, `PERMISSIONS.md`, `POPUP.md`, `README.md`, `RELEASE.md`, `ROADMAP.md`, `SEARCH.md`, `SMS-ENGINE.md`, `SPAM.md`, `TESTING.md`, `TROUBLESHOOTING.md`, `UNDO-SEND.md`
