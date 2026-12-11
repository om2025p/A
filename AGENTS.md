
## 1.11.0 (vc 13) — دیدن در آینده
- `core/WatchLater.kt`: فهرست مستقل (`pmb_watch_later`) روی همان `Favorite` + `FavoritesCodec`.
- `core/SavedFilter.kt`: `days()`/`hours()`/`apply()` خالص و تست‌شده (`SavedFilterTest`).
- `Jalali.timeLabel`/`hourOf` برای ساعت محلی با ارقام فارسی.
- `ui/SavedButtons.kt`: `WatchLaterButton` (Bookmark/BookmarkBorder) در کارت‌ها، pager، player و دیالوگ.
- `FavoritesScreen`: دو بخش + چیپ فیلتر روز/ساعت؛ `Tab.Favorites` حالا «ذخیره‌ها» با آیکون Bookmark.
- `BackupCodec.SCHEMA = 3` با `watchLater` (سازگار با 1 و 2).
- کلیدهای فیلتر: انتخاب روز، فیلتر ساعت را صفر می‌کند؛ فیلتر منقضی خودکار پاک می‌شود.

## 1.12.0 (vc 14) — جستجوی پیشرفتهٔ پنهان
- `core/Search.kt`: `SearchParser.parse`/`normalize` + `SearchMatch.matches`/`durationSeconds`؛ بدون وابستگی اندروید.
- نرمال‌سازی NFKD: ی/ك عربی، اعراب، ZWNJ، کشیده، ارقام فارسی/عربی → ASCII.
- `ui/HiddenSearch.kt`: سه حالت (دکمهٔ ۴۰dp، قرص نتیجه، ModalBottomSheet با چیپ‌های star:/saved:/hd:/dur:).
- گالری/ویدیو: `visible` مشتق‌شده؛ در حالت جستجو `loadNext` و ثبت `PageMemory` خاموش؛ PageJumpChip پنهان.
- تست: `SearchTest` ۸ تست (مجموع ۵۶).
- **نکتهٔ محیط**: کانتینر بین دستورها بازنشانی می‌شود و JDK سیستمی می‌پرد. JDK پایدار در `/workspace/toolchain/jdk-21` (Temurin 21.0.13) نصب شد؛ `JAVA_HOME=/workspace/toolchain/jdk-21`.

## 1.13.0 (vc 15) — جستجوی سراسری
- `core/GlobalSearch.kt`: `Crawler.run(maxPages, fromPage, fetch, match, onPage)` + `GlobalSearch` (Compose state + Job قابل لغو).
- سقف‌ها: گالری ۳۰ صفحه (API واقعاً ۱۲۰ مورد در هر صفحه می‌دهد → ۳٬۶۰۰)، ویدیو ۶۰ صفحه × ۲۴ = ۱٬۴۴۰. «ادامه جستجو» با `fromPage = page + 1`.
- نتایج محلی + نتایج کرال ادغام و dedup می‌شوند (`id` برای عکس، `url` برای ویدیو).
- `SearchMatch.humanize`: URLDecoder + جداکننده‌ها به فاصله؛ ~۳۵٪ لینک‌های عکس نام فارسی دارند.
- تست: `CrawlTest` ۴ + humanize ۱ → مجموع ۶۰ (۵ skip).
- نکته: `GalleryApi.PAGE_SIZE=60` ولی سرور ۱۲۰ مورد می‌دهد؛ سقف را بر اساس صفحه بگذار، نه ثابت.

## 1.14.0 (vc 16) — خزندهٔ موازی، بدون سقف
- `Crawler.run` حالا ۶ کارگر موازی دارد: `AtomicInteger` برای صفحهٔ بعد، `Mutex` برای تجمیع، `stopAt` برای اولین صفحهٔ خالی.
- سقف ایمنی `maxPages = 2000`. عمق واقعی سایت: گالری ~۱۰۲۴ صفحه × ۱۲۰ = ~۱۲۳k، ویدیو ~۱۲۰۰ صفحه × ۲۴ = ~۲۸.۸k.
- سرعت اندازه‌گیری‌شده (۴۰ صفحه): ۱ کارگر ۸٫۰s، ۴ کارگر ۱٫۲۱s، ۶ کارگر ۰٫۶۴s.
- `likes:>N` / `views:>N` با `SearchParser.count` (K/M، ارقام فارسی، «هزار»).
- `SearchMatch.score` → مرتب‌سازی `ranked` در هر دو صفحه.
- `durationSeconds` اول `normalize` می‌کند؛ مدت ویدیوها فارسی است («۱:۲۷»).
- تست: CrawlTest ۶، SearchTest ۱۳ → مجموع ۷۲ (۵ skip).
- دادهٔ کامل گالری ~۳۸MB JSON؛ «توقف» را در UI نگه دار.

## 1.15.0 (vc 17) — پس‌زمینه + شروع با دکمه
- جستجو خودکار نیست: `activeQuery` فقط با دکمهٔ «جستجو»/IME Search ست می‌شود؛ `query` متن فیلد است.
- `search/SearchHub`: تسک per-site برای عکس/ویدیو، فقط یک کرال هم‌زمان، `attach/detach` سرویس را صدا می‌زند.
- `search/SearchService`: FGS نوع `dataSync`، نوتیفیکیشن هر ثانیه + اکشن توقف؛ `startForeground(id, n, TYPE_DATA_SYNC)` روی API 29+.
- `GlobalSearch` حالا scope اختصاصی دارد و `start(fetch, match, fromPage)` می‌گیرد؛ `query` را هم نگه می‌دارد تا بازگشت به صفحه ری‌استارت نکند.
- مجوزها: FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC, POST_NOTIFICATIONS (در MainActivity).
- اگر پروسه کشته شود، کرال/نتایج از دست می‌رود (بدون persistence).

## 1.16.0 (vc 18) — رنگ، مدت، کیفیت
- `core/ColorIndex`: رنگ غالب از بندانگشتی CDN (`i0.wp.com/<host><encodedPath>?resize=120,120`). مهم: مسیر باید با HttpUrl ساخته شود تا `%XX` فارسی حفظ شود و `%` دوباره کد نشود.
- تحلیل: هیستوگرام ۳۶ خانه Hue با وزن s*v؛ اگر پیکسل رنگی < ۲۵٪ → سیاه/سفید/خاکستری. سبد نارنجی پوست را جذب می‌کند.
- کش: `filesDir/color_index.json`، ذخیره هر ۴۰ مورد.
- بودجه: `COLOR_PAGES = 5` (~۶۰۰ عکس هر دور) چون هر عکس یک دانلود ۳–۱۱KB لازم دارد.
- `SearchQuery.qualities` (`quality:hd,fhd,4k`) و `color` (`color:قرمز`/`رنگ:آبی`).
- تست: ColorIndexTest ۴ + SearchTest ۳ تازه → ۷۹ کل.

## 1.16.1 (vc 19) — ردیف رنگ‌ها
- باگ: `HiddenSearch` در گالری `showColors` نمی‌گرفت؛ ردیف رنگ ساخته نمی‌شد. حالا `showColors = true`.
- شیت جستجو `verticalScroll` دارد؛ ردیف‌های زیاد روی صفحهٔ کوچک بریده نمی‌شوند.
- پارامتر `pending` به `HiddenSearch`: وقتی `query != activeQuery`، قرص می‌گوید «جستجو را بزنید».

## 1.17.0 (vc 20) — رنگ در ویدیو
- `ColorIndex` کلید رشته‌ای: `photoKey(id)` = `p<id>`، `videoKey(url)` = `v<url>`. فایل کش قدیمی (کلید عددی) دیگر تطبیق نمی‌خورد؛ بی‌خطر است.
- ویدیو: `thumb` سایت (wp-content/uploads/...) از photon گرفته می‌شود، ۳–۵KB. اگر CDN خطا داد، خود فایل گرفته می‌شود.
- `COLOR_PAGES = 24` در ویدیو (صفحه ۲۴تایی) ≈ ۵۷۶ آیتم هر دور؛ گالری همان ۵ صفحه/۶۰۰.
- `fetchForSearch` در هر دو صفحه قبل از `match` تحلیل می‌کند؛ `matches*` فقط کش را می‌خواند.
