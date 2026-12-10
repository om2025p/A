# گزارش تست

## ۱. محیط

| مورد | مقدار |
|---|---|
| سیستم | Debian 13 (trixie) |
| JDK | OpenJDK 21 |
| Gradle | 8.9 |
| AGP | 8.7.3 |
| Kotlin | 2.0.21 |
| Android SDK | API 35 (build-tools 35.0.0) |
| شبیه‌ساز/دستگاه | **در دسترس نبود** (`/dev/kvm` وجود ندارد) |

## ۲. خروجی ساخت

| خروجی | بایت | حجم تقریبی |
|---|---|---|
| `app-debug.apk` | ۲۱٬۰۷۰٬۶۲۰ | ۲۰٫۱ MiB |
| `app-release.apk` | ۲٬۴۲۲٬۰۴۰ | ۲٫۳۱ MiB |
| `app-release.aab` | ۵٬۸۳۴٬۶۵۵ | ۵٫۵۶ MiB |

- `assembleRelease` با R8 (minify + shrinkResources) موفق.
- `lintVitalRelease` موفق.
- امضای ریلیز: `CN=Private Media Browser`، SHA-256 گواهی `471a9d06…c7d359`.
- `aapt2 dump badging`: پکیج `app.privatemedia.browser`، نسخهٔ `1.13.0` (کد ۱۵)، targetSdk 35.
- هش SHA-256 هر سه فایل و بررسی امضا: [`ARTIFACTS.md`](ARTIFACTS.md).
- مجوزها فقط: `INTERNET`، `ACCESS_NETWORK_STATE`. (مجوز `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` توسط androidx اضافه شده و سطحی است.)

## ۳. تست‌های واحد (JVM)

`./gradlew :app:testDebugUnitTest` → **۲۳ تست، ۰ خطا**.

| کلاس | تعداد | پوشش |
|---|---|---|
| `AdBlockEngineTest` | ۶ | allowlist سایت/رسانه، دامنه و زیردامنهٔ تبلیغ، ردیاب، عدم تطبیق پسوند شبیه (`notjuicyads.com`) |
| `FavoritesCodecTest` | ۶ | افزودن/حذف ستاره، ترتیب جدیدترین، تفکیک عکس/ویدیو، round-trip متن فارسی، JSON خراب، سقف ۲۰۰۰ |
| `MediaUrlRewriterTest` | ۶ | absolute، بازنویسی CDN، جلوگیری از double-encode، میزبان خارجی، `original()` |
| `HtmlTextTest` | ۵ | پاک‌سازی HTML/entity، ISO-8601 duration، JSON-LD `VideoObject`، fallback تگ `<video>`، کیفیت‌های هم‌UUID |

## ۴. تست یکپارچه با سایت واقعی (اختیاری)

اجرا:

```bash
PMB_LIVE=1 ./gradlew :app:testDebugUnitTest --tests '*LiveSiteIntegrationTest'
```

نتیجهٔ اجرای واقعی در همین محیط (۵ تست، همه پاس):

| بررسی | نتیجهٔ واقعی |
|---|---|
| فید عکس | `photos=120`، اولین: `https://kir2kos.net/gallery/Organized_Gallery/Batch_140/photo_140_004.jpg` |
| فید ویدیو | `videos=6`، اولین: `https://kir2kos.net/video/iranian-video-1145999/` |
| resolve ویدیو | `https://dl.bokon.to/c3c63da4-b9bb-56e1-bb9b-8d5e0f49eeda/play_1080p.mp4` (کیفیت‌ها: `[1080]`) |
| اثر CDN resize | تصویر اصلی **۷۱٬۶۶۹ بایت** → بندانگشتی ۳۶۰px **۶٬۸۲۰ بایت** (کاهش ۹۰٫۵٪) |
| AdBlock روی دامنهٔ واقعی | `onclckmn.com` و `rapidfire.cc` → تبلیغ، `googletagmanager.com` → ردیاب، دارایی‌های `kir2kos.net` و `dl.bokon.to` → آزاد |

این اعداد از پاسخ واقعی سرور در همین اجرا گرفته شده‌اند؛ هیچ عددی تخمینی نیست.

## ۵. آنچه در این محیط قابل اجرا نبود

اجرای برنامه روی دستگاه/شبیه‌ساز ممکن نشد، چون کانتینر بدون `/dev/kvm` است و شبیه‌ساز نرم‌افزاری برای این حجم گرافیک قابل استفاده نبود. بنابراین:

- هیچ عدد FPS، زمان فریم، یا مصرف حافظهٔ «روی دستگاه» در این گزارش نیست.
- رفتار واقعی WebView، پخش ویدیو، و رندر تصاویر باید روی گوشی سنجیده شود (بخش ۶).

## ۶. چک‌لیست پذیرش روی دستگاه

برای هر مورد، روش اندازه‌گیری واقعی ذکر شده است. اعداد را از `adb` بگیرید، نه از حس شخصی.

| # | مورد | روش تأیید | معیار قبولی |
|---|---|---|---|
| ۱ | بازشدن صفحهٔ اصلی | اجرای برنامه | گالری تصاویر سایت لود شود |
| ۲ | اسکرول طولانی | `adb shell dumpsys gfxinfo app.privatemedia.browser reset` سپس اسکرول ۳۰ ثانیه و `dumpsys gfxinfo` | p95 فریم < ۱۶ms یا «janky frames» کم |
| ۳ | بارگذاری چند تصویر | اسکرول تا ۳ صفحه | بندانگشتی‌ها تدریجی بیایند، بدون ANR |
| ۴ | تصویر تمام‌صفحه | کلیک روی عکس | نسخهٔ اصلی، زوم دو انگشتی، سوایپ |
| ۵ | پخش ویدیو | تب ویدیو → کلیک | پخش با Media3، کنترل صدا/پیشرفت |
| ۶ | دکمهٔ بازگشت | back در صفحهٔ عکس/خانه | ترتیب: تمام‌صفحه → تب → تاریخچه → خروج |
| ۷ | پاپ‌آپ | بازدید ۵ صفحهٔ تبلیغ‌دار | هیچ تب/پنجرهٔ جدید؛ شمارندهٔ پاپ‌آپ افزایش |
| ۸ | عدم مسدودسازی رسانه | مقایسه با مرورگر | تصاویر/ویدیوی اصلی سایت همه نمایش داده شوند |
| ۹ | حافظه | `adb shell dumpsys meminfo app.privatemedia.browser` قبل/بعد از ۵ دقیقه اسکرول | رشد پایدار نداشته باشد (بدون leak) |
| ۱۰ | حفظ وضعیت | اسکرول → رفتن به تب گالری → بازگشت به خانه | همان موقعیت، بدون reload |
| ۱۱ | اینترنت ضعیف | Network Link Conditioner یا قطع/وصل | پیام خطای فارسی + «تلاش مجدد» |
| ۱۲ | استفادهٔ طولانی | ۳۰ دقیقه گردش بین تب‌ها | بدون کرش؛ `logcat -b crash` خالی |

### مقایسهٔ AdBlock روشن/خاموش

1. `dumpsys meminfo` و `dumpsys gfxinfo` را با AdBlock روشن ثبت کنید.
2. در تنظیمات خاموش کنید، کش را پاک کنید، همان مسیر را تکرار کنید.
3. تفاوت «تعداد درخواست» را از شمارندهٔ برنامه و `chrome://net-export` (در نسخهٔ دیباگ) بگیرید.

اعداد این مقایسه فقط پس از اجرا روی دستگاه معتبرند و در این گزارش ثبت نشده‌اند.

## ۷. بررسی‌های ایستا

- `largeHeap=false`، `allowBackup=false`، `usesCleartextTraffic=false`.
- `allowFileAccess=false`، `allowContentAccess=false`، `mixedContentMode=NEVER_ALLOW`.
- بدون `addJavascriptInterface` (هیچ پل بومی به محتوای وب).
- مجوزهای runtime: هیچ.
