# Private Media Browser

مرورگر اندرویدی اختصاصی برای `kir2kos.net` با تمرکز روی سه چیز: اسکرول روان، مصرف حافظهٔ کم، و حذف تبلیغ/پاپ‌آپ.

این برنامه یک «پوستهٔ اندرویدی» است، نه یک وب‌سایت داخل WebView: نوار ابزار، گالری بومی، پخش‌کنندهٔ بومی و تنظیمات، همه کد اندروید هستند.

نسخهٔ فعلی: **1.7.0** (versionCode 8)

---

## ۱. وضعیت واقعی ساخت

| مورد | مسیر | اندازه |
|---|---|---|
| APK دیباگ | `app/build/outputs/apk/debug/app-debug.apk` | ۲۰٫۰ MiB |
| APK ریلیز (امضا‌شده، R8) | `app/build/outputs/apk/release/app-release.apk` | ۲٫۲۴ MiB |
| AAB ریلیز | `app/build/outputs/bundle/release/app-release.aab` | ۵٫۳۹ MiB |

- هش SHA-256 هر فایل، گواهی امضا و روش بررسی: [`docs/ARTIFACTS.md`](docs/ARTIFACTS.md).
- ۲۳ تست واحد JVM: همه پاس.
- `lintVitalRelease`: پاس.
- حداقل اندروید: 7.0 (API 24) — هدف: API 35.

اعداد بالا از خروجی همین مخزن گرفته شده‌اند؛ هیچ عدد ساختگی در این سند نیست.

---

## ۲. نقشهٔ سایت: کدام بخش تصویر است و کدام ویدیو

جزئیات کامل و اندازه‌گیری‌ها در [`docs/SITE-MAP.md`](docs/SITE-MAP.md).

| نوع | صفحه | منبع داده |
|---|---|---|
| گالری تصاویر | `/iranian-sexy-images-gallery/` | `GET /wp-json/k2k/v1/photos?page=N&pageSize=120&sort=newest` |
| تصویر تکی | `/photo/<slug>/` | فایل در `/gallery/Organized_Gallery/Batch_N/` |
| گالری ویدیو (شبکه) | `/لیست-ویدئوهای-سکسی-ایرانی/` | `GET /wp-json/k2k/v1/grid-page/latest/all/{limit}/{page}` |
| ریلز (ویدیو کوتاه) | `/reels` | `GET /wp-content/uploads/bokon-shorts-latest-live.json` |
| ویدیوی تکی | `/video/<slug>/` | `dl.bokon.to/<uuid>/play_{240..1280}p.mp4` |

بخش «داستان‌ها» (`/لیست-داستان-های-سکسی/`) متن است، نه رسانه؛ در برنامه نمایش داده نمی‌شود.

---

## ۳. معماری

```
app/src/main/java/app/privatemedia/browser/
├── PmbApp.kt                 Application: OkHttp، DataStore، AdBlock، Favorites، Coil
├── MainActivity.kt           تنها Activity (Compose)
├── core/
│   ├── Settings.kt           تنظیمات با DataStore
│   ├── Net.kt                OkHttp مشترک + کش HTTP ۱۰۰MB
│   ├── AdBlockEngine.kt      تطبیق دامنه/مسیر + allowlist
│   ├── BlockStats.kt         شمارندهٔ تبلیغ/ردیاب/پاپ‌آپ
│   ├── MediaUrlRewriter.kt   بازنویسی تصویر به CDN resize سایت
│   ├── Favorites.kt          ذخیرهٔ ستاره‌ها (JSON + SharedPreferences)
│   └── HtmlText.kt           پاک‌سازی HTML + استخراج متادیتای ویدیو
├── web/
│   ├── WebShell.kt           WebView، WebViewClient، ChromeClient، تمام‌صفحه
│   └── PageScripts.kt        JS تزریقی (lazy-load، آزادسازی، حفظ اسکرول)
├── gallery/
│   ├── GalleryApi.kt         فید REST عکس
│   └── GalleryScreen.kt      شبکه + نمایش تمام‌صفحه + زوم
├── video/
│   ├── VideoApi.kt           فید شبکه + کش ریلز + resolve صفحهٔ ویدیو
│   └── VideoScreen.kt        شبکه + پخش‌کنندهٔ Media3
└── ui/
    ├── AppRoot.kt            ناوبری، گیت سنی، چرخهٔ عمر WebView
    ├── FavoritesScreen.kt    تب ستاره‌ها
    ├── MediaActions.kt       کپی لینک، اشتراک، دیالوگ عملیات، دکمهٔ ستاره
    ├── Theme.kt              تم تیره
    ├── SettingsScreen.kt     تنظیمات + آمار واقعی حافظه
    └── DownloadsScreen.kt    DownloadManager
```

جریان داده:

```
REST (OkHttp, IO) ──► پارس kotlinx.serialization ──► State کامپوز ──► LazyGrid
                                                        │
                                          کلیک ──► Dialog تمام‌صفحه
                                                     ├─ عکس: Coil + زوم/سوایپ
                                                     └─ ویدیو: resolve + Media3
```

WebView فقط برای صفحهٔ سایت استفاده می‌شود و در تمام مدت جلسه attach می‌ماند (سوئیچ تب باعث reload نمی‌شود).

---

## ۴. بهینه‌سازی‌هایی که واقعاً اعمال شده‌اند

| مشکل | راه‌حل در کد |
|---|---|
| اسکرول تکه‌تکه | `hardwareAccelerated` + `LAYER_TYPE_HARDWARE` + `content-visibility:auto` روی کارت‌های گالری |
| دانلود تصاویر تمام‌اندازه | بازنویسی `src` تصاویر سایت به `/cdn-cgi/image/width=W,quality=70` (همان CDN خود سایت) |
| حافظهٔ Decode زیاد | `IntersectionObserver` تصاویر دور از دید را به GIF شفاف برمی‌گرداند و هنگام نزدیک‌شدن بازمی‌گرداند |
| بارگذاری هم‌زمان زیاد | `loading=lazy` + `decoding=async` + بارگذاری صفحه‌به‌صفحه (۶۰ عکس در هر صفحه) |
| WebView تکراری | یک نمونهٔ سراسری، بدون ساخت مجدد در سوئیچ تب |
| پاپ‌آپ | `window.open` خنثی، `setSupportMultipleWindows(false)`، `onCreateWindow=false`، مسدودسازی ناوبری تبلیغاتی |
| موقعیت اسکرول | ذخیره در `onPause`/قبل از back، بازگردانی با ۱۲ تلاش ۱۴۰ms |
| ویدیوی خارج از دید | `IntersectionObserver` ویدیوهای خارج از دید را pause می‌کند |
| کش | HTTP ۱۰۰MB + تصویر ۱۵۰MB + محدودیت حافظهٔ Coil ۲۰٪ RAM |
| اینترنت ضعیف | timeout کوتاه، پیام خطای فارسی، دکمهٔ تلاش مجدد، کش صفحه‌های دیده‌شده |

هیچ‌کدام از این‌ها محتوای اصلی سایت را حذف یا جایگزین نمی‌کند: نسخهٔ اصلی تصویر همیشه در نمایش تمام‌صفحه بارگذاری می‌شود.

---

## ۵. پرش به شمارهٔ صفحه (نسخهٔ 1.3.0)

- هنگام اسکرول، یک نشانگر کوچک «صفحهٔ N» پایین صفحهٔ گالری یا ویدیو ظاهر می‌شود؛ ۱٫۶ ثانیه بعد از توقف اسکرول محو می‌شود.
- لمس آن، پنجرهٔ فشردهٔ «پرش به صفحه» را باز می‌کند: شمارهٔ صفحه با کیبورد عددی، به‌همراه دکمه‌های صفحهٔ قبلی/بعدی.
- پرش، فهرست را با همان صفحه جایگزین می‌کند، به بالای صفحه می‌رود و اسکرول بی‌نهایت از همان‌جا ادامه پیدا می‌کند.
- صفحهٔ ناموجود یا خطای شبکه، پیام فارسی داخل همان پنجره نشان می‌دهد و صفحهٔ فعلی دست‌نخورده می‌ماند.
- اندازهٔ هر صفحه: گالری ۶۰ تصویر، ویدیو ۲۴ مورد (همان اندازهٔ درخواست‌های API).

## ۶. حفظ موقعیت اسکرول (نسخهٔ 1.2.0)

- **صفحهٔ سایت:** یک WebView برای تمام جلسه، به‌همراه `scrollMemory` بر اساس URL؛ بازگشت از صفحهٔ داخلی یا از تب دیگر، همان نقطه را برمی‌گرداند.
- **گالری و ویدیو:** هر تب `SaveableStateProvider` مخصوص خودش دارد، پس آفست شبکه با سوئیچ تب یا چرخش صفحه از بین نمی‌رود.
- **دادهٔ صفحه‌های بارگذاری‌شده** در `GalleryController`/`VideoController` کش می‌شود؛ برگشت به تب، درخواست دوباره نمی‌فرستد و موقعیت را دقیق بازمی‌گرداند.
- هنگام بازگشت به تب خانه، آفست ذخیره‌شده با سه تلاش کوتاه دوباره اعمال می‌شود (سایت ممکن است هنگام تغییر visibility خودش اسکرول را صفر کند).

## ۷. کپی لینک و ستاره‌ها (1.1.0، شبکه در 1.4.0، گروه‌بندی تاریخ در 1.5.0)

- **کپی لینک صفحه:** ضربهٔ طولانی روی هر کارت تصویر یا ویدیو → «کپی لینک صفحه». همچنین در نوار بالای نمایش تمام‌صفحه و پخش‌کننده دکمهٔ کپی هست.
- **کپی لینک مستقیم فایل:** در دیالوگ ویدیو؛ آدرس `play_*.mp4` را resolve و کپی می‌کند. برای تصویر، آدرس فایل اصلی کپی می‌شود.
- **ستاره:** آیکون ستاره روی کارت ویدیو، در نمایش تمام‌صفحهٔ عکس و در پخش‌کننده. ستاره‌ها در تب **ستاره‌ها** بر اساس **روز خورشیدی** گروه‌بندی می‌شوند: هر سرصفحه یک روز، با تاریخ شمسی و روز هفته (مثل «امروز — پنجشنبه ۱۹ آذر ۱۴۰۵») و شمار تصویر/ویدیوی همان روز. زیر هر سرصفحه، شبکهٔ سه‌ستونهٔ همان روز است و ویدیوها نشانگر پخش روی بندانگشتی دارند.
- ستاره‌ها محلی و خصوصی‌اند: فقط در `SharedPreferences` همان گوشی، بدون ارسال به هیچ سروری. سقف ۲۰۰۰ مورد، جدیدترین‌ها اول.
- حذف: ضربهٔ طولانی روی کارت → دیالوگ → ستارهٔ روشن (حذف همان مورد). دکمهٔ «پاک‌کردن همه» در نسخهٔ 1.6.0 حذف شد تا حذف دسته‌جمعی ممکن نباشد.
- ضربهٔ طولانی روی ویدیو همان دیالوگ تصاویر را باز می‌کند (کپی لینک، اشتراک، حذف ستاره)؛ ضربهٔ کوتاه پخش می‌کند.

---

## ۷٫۱. پشتیبان‌گیری و بازیابی (نسخهٔ 1.6.0)

تنظیمات → بخش «پشتیبان‌گیری»:

- **ساخت پشتیبان:** یک فایل JSON با تنظیمات، همهٔ ستاره‌ها (عکس و ویدیو) و آمار مسدودسازی. فایل با انتخاب خودتان در حافظهٔ گوشی ذخیره می‌شود (Storage Access Framework، بدون مجوز اضافه).
- **بازیابی:** انتخاب همان فایل، نمایش خلاصه و تأیید، سپس جایگزینی کامل تنظیمات، ستاره‌ها و آمار.
- **در پشتیبان نیست:** کش، فایل‌های دانلودشده (در اختیار DownloadManager)، حافظهٔ اسکرول و دادهٔ WebView.
- فایل پشتیبان متن ساده است؛ اگر خصوصی است، در جای امن نگهش دارید.

## ۷٫۲. حفظ صفحه و موقعیت گالری (نسخهٔ 1.7.0)

- شمارهٔ صفحهٔ گالری و ویدیوها و موقعیت اسکرول در `SharedPreferences` (`pmb_pages`) ذخیره می‌شود.
- بعد از بستن کامل برنامه و بازکردن دوباره، همان صفحه بارگذاری می‌شود و اسکرول به همان نقطه برمی‌گردد.
- اگر شبکه در دسترس نباشد، به صفحهٔ ۱ برمی‌گردد و پیام خطا نشان می‌دهد.
- موقعیت ذخیره‌شده نسبت به صفحهٔ آخر محاسبه می‌شود؛ چون در شروع سرد فقط همان صفحه بارگذاری می‌شود، نه همهٔ صفحات قبلی.

## ۸. AdBlock

- دو فهرست داخلی: `assets/adblock_ads.txt` و `assets/adblock_trackers.txt` (تطبیق پسوند دامنه + چند قاعدهٔ مسیر).
- allowlist سخت‌گیرانه: `kir2kos.net`, `dl.bokon.to`, `cdnjs.cloudflare.com`, `s.w.org`, `fonts.*` هرگز مسدود نمی‌شوند.
- مسدودسازی در `shouldInterceptRequest` (فقط زیرمنبع، نه صفحهٔ اصلی) و `shouldOverrideUrlLoading` (پاپ‌آپ/ریدایرکت).
- شمارندهٔ واقعی در `BlockStats` و نمایش در نوار بالا و تنظیمات.
- به‌روزرسانی فهرست از یک URL متنی در تنظیمات.

---

## ۹. حریم خصوصی

- بدون analytics، بدون ارسال تاریخچه، بدون WebView JavaScript Bridge.
- `allowFileAccess=false`، `allowContentAccess=false`، `mixedContentMode=NEVER_ALLOW`، `usesCleartextTraffic=false`.
- پشتیبان‌گیری ابری غیرفعال (`allowBackup=false` + قواعد استخراج داده).
- گیت سنی ۱۸+ در اولین اجرا.

---

## ۱۰. ساخت

```bash
export JAVA_HOME=/path/to/jdk21
export ANDROID_HOME=/path/to/android-sdk
echo "sdk.dir=$ANDROID_HOME" > local.properties

./gradlew :app:assembleDebug          # APK دیباگ
./gradlew :app:testDebugUnitTest      # ۲۳ تست
./gradlew :app:assembleRelease :app:bundleRelease
./tools/hash-artifacts.sh             # کپی خروجی‌ها + تولید SHA-256
```

امضای ریلیز از `keystore.properties` یا متغیرهای محیطی خوانده می‌شود:

```bash
PMB_STORE_FILE=keystore/release.jks \
PMB_STORE_PASS=... PMB_KEY_ALIAS=pmb PMB_KEY_PASS=... \
./gradlew :app:assembleRelease
```

---

## ۱۱. مستندات

- [`docs/INSTALL.md`](docs/INSTALL.md) — نصب
- [`docs/ARTIFACTS.md`](docs/ARTIFACTS.md) — هش SHA-256 و بررسی امضا
- [`docs/SETTINGS.md`](docs/SETTINGS.md) — تنظیمات
- [`docs/SITE-MAP.md`](docs/SITE-MAP.md) — تحلیل سایت
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — معماری فنی
- [`docs/TEST-REPORT.md`](docs/TEST-REPORT.md) — گزارش تست
- [`docs/LIMITATIONS.md`](docs/LIMITATIONS.md) — محدودیت‌های شناخته‌شده
- [`docs/backlog/`](docs/backlog/README.md) — درخواست‌های بررسی‌شده و پیاده‌سازی‌نشده (BL-001 تا BL-003)
