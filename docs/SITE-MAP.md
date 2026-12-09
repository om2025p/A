# نقشهٔ فنی سایت

همهٔ موارد با درخواست GET/HEAD واقعی به سایت بررسی شده‌اند (بدون ذخیرهٔ محتوا).

## ۱. پشته

- WordPress + قالب اختصاصی `k2k`
- Cloudflare (هم CDN و هم Image Resizing)
- REST APIهای اختصاصی با پیشوند `k2k` و `bokon`
- صفحات با `IntersectionObserver` و sentinel به نام `k2k-gallery-sentinel` بارگذاری تدریجی می‌شوند

## ۲. گالری تصاویر (عکس)

| مورد | مقدار |
|---|---|
| صفحهٔ گالری | `https://kir2kos.net/iranian-sexy-images-gallery/` |
| فید REST | `GET /wp-json/k2k/v1/photos?page={N}&pageSize={S}&sort=newest` |
| شکل پاسخ | آرایهٔ `{id, url, permalink, likes, views, time_ago}` |
| تصاویر صفحهٔ اول | ۱۲۲ تصویر |
| تعداد صفحه | ۲۲ |
| صفحهٔ تکی | `/photo/<slug>/` |
| مسیر فایل | `/gallery/Organized_Gallery/Batch_N/photo_N_NNN.jpg` |
| اندازه (نمونهٔ ۷۸ تصویر) | ۸٫۳ MB کل، میانگین ۱۱۰ KB، بیشینه ۳۱۰ KB |
| srcset/width/height | ندارد (به همین دلیل مرورگر همه را تمام‌اندازه می‌گیرد) |
| Image Resizing | فعال: `/cdn-cgi/image/width=360,quality=70/<path>` → نمونه از ۱۹۱ KB به ۴۲ KB |

اندپوینت‌های جانبی: `/wp-json/k2k/v1/photo-like`، `/wp-json/k2k/v1/photo-view`، `/wp-json/bokon/v1/photo-action`.

**استفاده در برنامه:** فید `photos` منبع شبکهٔ گالری است؛ تصویر کامل در نمایش تمام‌صفحه، و نسخهٔ resize فقط برای بندانگشتی.

## ۳. گالری ویدیو

| مورد | مقدار |
|---|---|
| لیست ویدیوها | `/لیست-ویدئوهای-سکسی-ایرانی/` |
| ریلز | `/reels` (فید JSON: `/wp-content/uploads/bokon-shorts-latest-live.json`، ۹۵۰ آیتم) |
| فید شبکه | `GET /wp-json/k2k/v1/grid-page/{latest\|random\|longest}/{all\|low\|sd\|hd\|fhd}/{limit}/{page}` |
| ویدیوی بعدی | `/wp-json/k2k/v1/video-next-latest`، `/wp-json/k2k/v1/video-next-pool` |
| تعداد در `wp/v2/video` | ۹۴٬۹۶۰ |
| تعداد در `wp/v2/posts` | ۴۷٬۵۷۴ |
| تعداد در `wp/v2/media` | ۲۴۷٬۶۱۹ |
| صفحهٔ تکی | `/video/<slug>/` |
| میزبان رسانه | `dl.bokon.to` — `play_720p.mp4` و نسخه‌های 240p تا 1280p |
| دسته‌ها | ۴۵ دسته؛ دستهٔ اصلی ویدیو `291114` با ۸۰٬۹۹۴ آیتم |

**استفاده در برنامه:** `grid-page` منبع شبکهٔ ویدیو؛ برای پخش، اول شناسهٔ پست از انتهای URL استخراج و در کش ریلز جست‌وجو می‌شود؛ در غیر این صورت صفحهٔ ویدیو گرفته و `VideoObject` (JSON-LD) یا تگ `<video id="bokon-main...">` پارس می‌شود.

## ۴. آنچه ویدیو نیست

- `/لیست-داستان-های-سکسی/` — متن است، رسانه ندارد.
- تبلیغات و اسکریپت‌های مهمان (مثل `onclckmn.com`، `rapidfire.cc`، `acscdn.com`، `juicyads.com`) — در AdBlock مسدود می‌شوند.

## ۵. نکتهٔ حقوقی

برنامه فقط همان صفحه‌ها را برای همان کاربر و با همان دسترسی باز می‌کند. هیچ محدودیت سنی، پرداخت، عضویت یا DRM دور زده نمی‌شود و محتوایی بازتوزیع نمی‌شود.
