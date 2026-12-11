# معماری فنی

## ۱. تصمیم‌های اصلی

| تصمیم | دلیل |
|---|---|
| یک `Activity` + Compose | ساده، کم‌مصرف، بدون Fragment transaction |
| یک `WebView` سراسری که هرگز detach نمی‌شود | هر detach/re-attach یعنی از دست رفتن DOM و reload کامل |
| دو مسیر دادهٔ جدا | گالری/ویدیو از REST می‌خوانند، نه از DOM؛ سریع‌تر و مقاوم‌تر به تغییر قالب |
| Media3 برای ویدیو | کنترل کیفیت، خطا و چرخهٔ عمر بهتر از `<video>` داخل WebView |
| Coil 3 با OkHttp مشترک | همان کش HTTP و همان UA، بدون دوبرابر کردن اتصال‌ها |
| بدون JS Bridge | سطح حملهٔ صفر بین محتوای وب و کد بومی |

## ۲. چرخهٔ عمر

```
Application.onCreate
 ├─ Net.init            OkHttp + Cache(100MB)
 ├─ Settings.init       DataStore
 ├─ AdBlockEngine.init  assets → Set<host>
 └─ BlockStats.init     SharedPreferences

MainActivity (configChanges: orientation|screenSize|...)
 └─ AppRoot
     ├─ webView = remember(crashToken) { createWebView() }
     ├─ LaunchedEffect(tab) { onResume / onPause }
     ├─ ON_PAUSE → saveScrollNow()
     └─ BackHandler: fullscreen → tab → history → finish

onRenderProcessGone → state.crash() → crashToken++ → WebView جدید
```

## ۳. لایهٔ WebView

- `WebViewClient.shouldInterceptRequest`: فقط زیرمنبع‌ها؛ `AdBlockEngine.classify` → پاسخ خالی.
- `WebViewClient.shouldOverrideUrlLoading`: طرح‌های غیر http/https مسدود؛ دامنهٔ تبلیغاتی مسدود؛ خارج از allowlist مسدود (مگر تنظیم).
- `PageScripts.init`: در `onPageStarted`، `onPageCommitVisible` و `onPageFinished` تزریق می‌شود و idempotent است (`window.__pmbInit`).
- `WebChromeClient.onShowCustomView`: ویدیوی تمام‌صفحه در یک `FrameLayout` روی decor، با ایمن‌سازی سیستم UI.
- `onCreateWindow` → `false` و شمارندهٔ پاپ‌آپ.

## ۴. استراتژی تصویر

```
URL اصلی:   https://kir2kos.net/gallery/Batch_3/photo_3_012.jpg
بندانگشتی:  https://kir2kos.net/cdn-cgi/image/width=360,quality=70/gallery/Batch_3/photo_3_012.jpg
تمام‌صفحه:  URL اصلی (بدون تغییر)
```

- بازنویسی فقط برای میزبان سایت و مسیرهای `/gallery/` و `/wp-content/` انجام می‌شود.
- URLهایی که از قبل `/cdn-cgi/image/` دارند دست نمی‌خورند (بدون double-encode).
- تصاویر دور از دید به GIF شفاف تبدیل می‌شوند تا بیت‌مپ decode‌شده آزاد شود؛ با نزدیک شدن، `src` اصلی برگردانده می‌شود.
- شبکهٔ گالری بومی از Coil استفاده می‌کند: حافظه ۲۰٪ RAM، دیسک ۱۵۰MB.

## ۵. ویدیو

```
VideoCard.url ──► postIdFromUrl ──► ReelsCache (JSON کوتاه، TTL ۱۰ دقیقه)
                        │ (نبود)
                        └──► GET /video/<slug>/ ──► JSON-LD VideoObject
                                                 └─ fallback: <video id="bokon-main">
                        ▼
              ExoPlayer (MediaItem) ──► PlayerView
```

- کیفیت: همهٔ `play_*p.mp4` با همان UUID جمع می‌شوند و به‌صورت chip نمایش داده می‌شوند.
- خطای پخش: `PlaybackException` گرفته و پیام فارسی + تلاش مجدد.
- `FLAG_KEEP_SCREEN_ON` فقط در صفحهٔ پخش.

## ۵٫۱. ستاره‌ها و کپی لینک

- `core/Favorites.kt` دو بخش دارد: `FavoritesCodec` خالص (encode/decode/toggle/remove) و `Favorites` که همان توابع را روی `SharedPreferences` اعمال می‌کند.
- کلید یکتا `pageUrl` است (permalink؛ اگر خالی بود، آدرس فایل). عکس و ویدیو با `kind` از هم جدا می‌شوند.
- `Favorites.items` یک `mutableStateOf` است، پس هر تغییر بلافاصله در همهٔ صفحه‌ها recompose می‌شود؛ نیازی به Flow یا ViewModel نیست.
- سقف ۲۰۰۰ مورد؛ ذخیره با `apply()` و بدون I/O روی مسیر بحرانی UI.
- کپی لینک با `ClipboardManager` انجام می‌شود (بدون مجوز اضافه). «لینک مستقیم فایل» ویدیو با همان `VideoApi.resolve` حل می‌شود و در صورت شکست، پیام فارسی نمایش می‌دهد.

## ۵٫۳. پرش به صفحه

- `ui/PageJump.kt` یک کامپوزبل مستقل است: نشانگر، دیالوگ و اعتبارسنجی ورودی. گالری و ویدیو هر دو همان را استفاده می‌کنند.
- نشانگر فقط هنگام `isScrollInProgress` دیده می‌شود و `LaunchedEffect(scrolling)` یک ثانیه و نیم پس از توقف آن را محو می‌کند؛ پس در حالت عادی هیچ عنصر اضافه‌ای روی شبکه نیست.
- `jumpTo(page)` در `GalleryController`/`VideoController` همان endpoint صفحه‌بندی سایت را با `PAGE_SIZE` صدا می‌زند، فهرست را جایگزین می‌کند، شمارهٔ صفحه را به‌روز می‌کند و در صورت صفحهٔ خالی یا خطا پیام فارسی برمی‌گرداند بدون تغییر دادهٔ فعلی.
- پس از پرش موفق، `scrollToItem(0)` اجرا می‌شود و اسکرول بی‌نهایت از صفحهٔ جدید ادامه می‌یابد.

## ۵٫۲. حفظ موقعیت اسکرول

- `AppRoot` یک `rememberSaveableStateHolder` دارد و محتوای هر تب با `SaveableStateProvider(tab.name)` بسته می‌شود؛ بنابراین `LazyGridState`/`LazyListState` هر تب (که خودشان saveable هستند) با سوئیچ تب و چرخش صفحه برمی‌گردند.
- `GalleryController` و `VideoController` فهرست بارگذاری‌شده، شمارهٔ صفحه و پرچم پایان را در `companion object` نگه می‌دارند؛ کنترلر تازه با دادهٔ کش شروع می‌شود، پس بازگردانی آفست روی فهرست خالی انجام نمی‌شود.
- WebView هرگز detach نمی‌شود؛ `saveScrollNow`/`restoreScrollNow` آفست پیکسلی را بر اساس URL نگه می‌دارند و هنگام بازگشت به تب خانه سه بار (۰/۱۴۰/۲۸۰ms) اعمال می‌شود.

## ۵٫۴. تب ستاره‌ها

- `ui/FavoritesScreen.kt` هر دو بخش را با یک شبکهٔ سه‌ستونه نشان می‌دهد: `chunked(3)` داخل `LazyColumn` و ردیف‌هایی با `weight(1f)` تا کارت‌ها هم‌عرض و هم‌ارتفاع بمانند.
- یک کامپوزبل مشترک `FavMediaCell` برای هر دو نوع استفاده می‌شود؛ تفاوت ویدیو فقط نشانگر پخش روی تصویر است.
- منبع بندانگشتی ویدیو، فیلد `thumb` ذخیره‌شده در ستاره است؛ اگر خالی بود، `MediaUrlRewriter.thumb` استفاده می‌شود.
- گروه‌بندی بر اساس روز محلی: `Jalali.dayStart(addedAt)` کلید هر گروه است و `Jalali.dayLabel` سرصفحه را می‌سازد («امروز»/«دیروز» یا «شنبه ۱۹ آذر ۱۴۰۵»).
- `core/JalaliDate.kt` تبدیل تاریخ را بدون وابستگی بیرونی انجام می‌دهد؛ `java.time` روی minSdk 24 بدون desugaring در دسترس نیست. صحت تبدیل با `JalaliTest` بررسی می‌شود (نوروز ۱۴۰۳/۱۴۰۵، ۱۹ آذر ۱۴۰۵ و ۱ ژانویهٔ ۲۰۲۵).

## ۵٫۵. پشتیبان‌گیری

- `core/Backup.kt`: `BackupPayload` (schema, appVersion, createdAt, settings, favorites, blockStats) با kotlinx.serialization؛ `BackupCodec.decode` فقط schema های ۱..۱ را می‌پذیرد و کلیدهای ناشناخته را نادیده می‌گیرد.
- `Settings.replaceAll`, `Favorites.replaceAll`, `BlockStats.setAll` تنها راه‌های نوشتن دسته‌جمعی هستند و فقط از مسیر بازیابی صدا زده می‌شوند.
- `ui/BackupControls.kt` از Storage Access Framework استفاده می‌کند (`CreateDocument`/`OpenDocument`)، پس مجوز ذخیره‌سازی لازم نیست؛ نوشتن با `openOutputStream(uri, "wt")` و فالبک `"w"` انجام می‌شود.
- `Favorites.clear()` و دکمهٔ «پاک‌کردن همهٔ ستاره‌ها» در 1.6.0 حذف شدند؛ حذف فقط مورد‌به‌مورد است.

## ۵٫۶. حافظهٔ صفحه

- `core/PageMemory.kt` شمارهٔ صفحه و ایندکس اسکرول گالری/ویدیو را در `pmb_pages` نگه می‌دارد.
- `GalleryController.restoreOrLoad()` و `VideoController.restoreOrLoad()` در شروع سرد همان صفحه را با `jumpTo` می‌گیرند و در صورت خطا به صفحهٔ ۱ برمی‌گردند.
- ایندکس ذخیره‌شده نسبت به شروع صفحهٔ آخر است (`index - (pageNumber - 1) * PAGE_SIZE`)، چون فقط همان صفحه دوباره بارگذاری می‌شود.
- کش استاتیک کنترلر (`cacheItems`/`cacheVideos`) فقط برای جابه‌جایی تب و چرخش صفحه است و با مرگ پروسه پاک می‌شود؛ `PageMemory` همان شکاف را پر می‌کند.

## ۵٫۷. چند سایت و حافظهٔ اسکرول

- `core/Sites.kt`: فهرست سایت‌ها (`Site(id, name, url)`) در `SharedPreferences` (`pmb_sites`)، سایت فعال، و آخرین نشانی هر سایت (`last_<id>`). `normalizeUrl` نشانی بدون طرح را با `https://` کامل می‌کند و ورودی بی‌host را رد می‌کند.
- `core/ScrollStore.kt`: نگاشت `url -> y` در `pmb_scroll`، سقف ۲۰۰ نشانی، نوشتن در `saveScrollNow`.
- `WebState.scrollMemory` با `ScrollStore.all()` پر می‌شود و سقفش ۲۰۰ است؛ بنابراین اسکرول بعد از تعویض سایت و بعد از بستن برنامه باقی می‌ماند.
- `AppRoot` با `LaunchedEffect(Sites.activeId)` سایت فعال را می‌سنجد؛ اگر میزبان فعلی WebView با سایت فعال فرق داشت، اسکرول فعلی ذخیره و `lastUrl` سایت مقصد (یا نشانی خانه) بارگذاری می‌شود.
- `WebViewClient.doUpdateVisitedHistory` نشانی دیده‌شده را برای سایتی که میزبانش با آن مطابق است ثبت می‌کند.

## ۵٫۸. موتور گالری و ویدیو بر پایهٔ سایت

- `Site.kind` مقدار `k2k` یا `wordpress` را نگه می‌دارد؛ خالی باشد از روی میزبان حدس زده می‌شود تا فهرست‌های ذخیره‌شده در 1.8.0 خراب نشوند (`Sites.engineOf`).
- `gallery/WordPressApi.kt`: آرشیو `/page/N/` را با regex می‌خواند (`<article data-post-id>`, `data-main-thumb`, `class="duration"`, `class="hd-video"`). فقط کارت‌های رسانه‌ای (`video-preview-item` یا `post-thumbnail`) قبول می‌شوند تا مطالب متنی وارد نشوند.
- `WordPressApi.photos` پوستر کارت‌ها را به `PhotoItem` و `WordPressApi.videos` کارت‌ها را به `VideoCard` تبدیل می‌کند.
- `WordPressApi.resolve` صفحهٔ پست را می‌خواند و از `HtmlText.videoMeta` استفاده می‌کند؛ این تابع حالا `<video src>` و `<source src>` سادهٔ HTML5 را هم می‌فهمد.
- `VideoApi.resolveAny` بر اساس `Sites.siteOf(url)` موتور درست را انتخاب می‌کند.
- کنترلرها کش و شمارهٔ صفحه را در نقشه‌های کلید‌دار با `siteId` نگه می‌دارند (`itemsBySite`, `pageBySite`, `endBySite`) و `PageMemory` هم کلید هر سایت را جدا ذخیره می‌کند.
- پایان آرشیو وردپرس با `HTTP 404` تشخیص داده می‌شود و به‌جای خطا، «پایان فهرست» علامت می‌خورد.

## ۵٫۹. پایداری صفحه در برابر خطا

- `PageMemory.migrateLegacy(activeSite)` مقادیر قدیمی `gallery_page`/`video_page` را در اولین اجرا به کلید سایت فعال کپی می‌کند تا ارتقا از 1.8.0 صفحه را صفر نکند.
- `restoreOrLoad()` در خطای شبکه صفحهٔ حافظه را تغییر نمی‌دهد؛ فقط خطای «صفحه وجود ندارد» باعث بازگشت به صفحهٔ ۱ می‌شود.
- `retry()` اگر شبکه خالی باشد همان صفحه را دوباره می‌گیرد و اگر بخشی از آیتم‌ها بارگذاری شده باشد صفحهٔ بعد را.
- نوشتن در `PageMemory` فقط از مسیر موفق (`remember()` بعد از fetch) انجام می‌شود.

## ۵٫۱۰. زوم پخش‌کننده

- `res/layout/view_player.xml` یک `PlayerView` با `surface_type="texture_view"` می‌سازد؛ بدون آن `scaleX/scaleY` روی `SurfaceView` اثر نمی‌کند.
- `video/PlayerZoom.kt` سه ورودی را مدیریت می‌کند: `ScaleGestureDetector` برای زوم، جابه‌جایی مرکز دو انگشت برای pan، و `GestureDetector.onDoubleTap` برای جابه‌جایی ۱ ↔ ۲٫۵.
- `OnTouchListener` همیشه `false` برمی‌گرداند تا `PlayerView` تک‌ضربه و کنترل‌هایش را از دست ندهد.
- جابه‌جایی با `limit = size * (scale - 1) / 2` محدود می‌شود تا تصویر از کادر بیرون نرود.
- حالت زوم در `PlayerScreen` به‌صورت `mutableFloatStateOf` نگه داشته می‌شود و نشانگر × روی همان مقدار تکیه دارد.

## ۵٫۱۱. دیدن در آینده و فیلتر زمان

- `core/WatchLater.kt` همان `Favorite` و `FavoritesCodec` را با کلید جدا (`pmb_watch_later`) به کار می‌برد؛ سقف ۲۰۰۰ و رفتار toggle یکسان است، ولی دو فهرست به هم دست نمی‌زنند.
- `Favorite.addedAt` زمان میلی‌ثانیه‌ای ثبت است؛ `Jalali.timeLabel` و `Jalali.hourOf` آن را به ساعت محلی و ارقام فارسی تبدیل می‌کنند.
- `core/SavedFilter.kt` خالص است: `days()` روزهای موجود را از جدید به قدیم، `hours()` ساعت‌های موجود با فیلتر روز، و `apply()` ترکیب هر دو.
- `FavoritesScreen` دو بخش (ستاره‌ها/دیدن در آینده) و دو ردیف چیپ فیلتر دارد؛ فیلترِ منقضی خودکار پاک می‌شود.
- پشتیبان `SCHEMA = 3` فیلد `watchLater` را اضافه می‌کند؛ پشتیبان‌های schema 1 و 2 همچنان خوانده می‌شوند (فیلد خالی).

## ۵٫۱۲. جستجوی پیشرفته
- `core/Search.kt`: `SearchParser.parse` متن آزاد را به `SearchQuery` تبدیل می‌کند و `SearchMatch.matches` روی یک رشتهٔ Haystack به‌همراه پرچم‌های ستاره/نشانک/HD و مدت تصمیم می‌گیرد. هیچ وابستگی اندرویدی ندارد.
- نرمال‌سازی با NFKD، حذف اعراب، تبدیل ی/ك عربی، حذف نیم‌فاصله و کشیده، و تبدیل ارقام فارسی/عربی؛ بنابراین مقایسهٔ فارسی قابل‌اتکاست.
- `ui/HiddenSearch.kt`: سه حالت — دکمهٔ ۴۰dp، قرص نتیجه، شیت پایین. وضعیت پرس‌وجو در صفحه نگه داشته می‌شود تا فیلتر زنده اعمال شود.
- گالری و ویدیو یک `visible` مشتق‌شده می‌سازند؛ `PhotoPager` و شمارنده از همان استفاده می‌کنند. در حالت جستجو، `loadNext` و ثبت `PageMemory` غیرفعال است تا فهرست ثابت و حافظهٔ اسکرول دست‌نخورده بماند.

## ۵٫۱۳. جستجوی سراسری
- `core/GlobalSearch.kt`: `Crawler.run(maxPages, fromPage, fetch, match, onPage)` صفحه‌ها را پشت‌سرهم می‌خواند، روی صفحهٔ خالی تمام می‌کند، خطا را با حفظ نتایج گزارش می‌دهد و هر صفحه را به `onPage` می‌دهد. `GlobalSearch` همین را در Compose با `results/page/scanned/running/complete/error` و یک `Job` قابل لغو بسته‌بندی می‌کند.
- ۶ کارگر موازی با `AtomicInteger` صفحه برمی‌دارند؛ تجمیع با `Mutex`؛ اولین صفحهٔ خالی `stopAt` را می‌بندد و بقیه کارگرها برمی‌گردند. سقف ایمنی ۲٬۰۰۰ صفحه (عمق واقعی: گالری ۱٬۰۲۴، ویدیو ۱٬۲۰۰).
- رتبه‌بندی در UI: `SearchMatch.score` روی Haystack، سپس `sortedByDescending`؛ عکس و ویدیو هر دو مرتب می‌شوند.
- `SearchMatch.humanize`: `URLDecoder` + تبدیل جداکننده‌ها به فاصله، تا نام فایل فارسی (که درصدکدگذاری شده) قابل تطبیق شود.
- صفحه‌ها فقط متادیتا هستند (بدون تصویر)؛ هر صفحهٔ گالری حدود ۳۷KB است.

## ۵٫۱۵. جستجوی پس‌زمینه
- `core/GlobalSearch` فقط وضعیت و حلقهٔ کرال را دارد؛ Job در `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)` خودش اجرا می‌شود، پس با از بین رفتن Composition نمی‌میرد.
- `search/SearchHub` تسک‌ها را به ازای `siteId` نگه می‌دارد (`photoTask`, `videoTask`)، متن جستجو را روی تسک ذخیره می‌کند، و فقط یک کرال هم‌زمان اجازه می‌دهد.
- `search/SearchService` سرویس Foreground نوع `dataSync` است: نوتیفیکیشن پیشرفت را هر ثانیه به‌روز می‌کند و اکشن «توقف» دارد؛ با پایان یا لغو کرال، `stopService` صدا زده می‌شود.
- UI فقط `start(fetch, match)` را صدا می‌زند؛ `fetch` هر بار از کنترلر فعلی صفحه تزریق می‌شود تا تسک به Activity قدیمی گره نخورد.

## ۵٫۱۶. جستجوی رنگ و کیفیت
- `core/ColorIndex`: برای هر عکس، `thumbUrl` یک نسخهٔ ۱۲۰ پیکسلی از CDN تصویر سایت می‌سازد (`i0.wp.com/<host><encodedPath>?resize=120,120`)، `BitmapFactory` آن را دیکود می‌کند و هیستوگرام Hue (۳۶ خانه، وزن s×v) سبد غالب را می‌دهد. کش `HashMap` + فایل JSON.
- `ColorIndex.annotate` هر صفحه را با `Semaphore(6)` تحلیل می‌کند؛ `fetchForSearch` در گالری قبل از `match` آن را صدا می‌زند، پس `matches` فقط کش را می‌خواند.
- بودجه: `COLOR_PAGES = 5` (~۶۰۰ عکس در هر دور) چون تحلیل رنگ به دانلود بندانگشتی نیاز دارد؛ «ادامه» از صفحهٔ بعد می‌خواند.
- کیفیت ویدیو از `quality:` در `SearchQuery.qualities` می‌آید و روی رشتهٔ کیفیت کارت (`HD`/`FHD`) تطبیق داده می‌شود.

## ۶. حافظه

| منبع | سقف |
|---|---|
| کش HTTP | ۱۰۰ MB |
| کش تصویر دیسک | ۱۵۰ MB |
| کش حافظهٔ Coil | ۲۰٪ RAM |
| نقشهٔ اسکرول | ۴۰ ورودی (LRU) |
| آیتم‌های گالری | ۶۰ در هر صفحه، بدون حذف از لیست (فقط بیت‌مپ آزاد می‌شود) |

`largeHeap=false` است؛ برنامه به heap بزرگ تکیه نمی‌کند.

## ۷. تست‌پذیری

- منطق خالص (AdBlock، بازنویسی URL، پارس HTML/JSON-LD، مدت ISO) در `core` و بدون وابستگی اندروید است و با JUnit تست می‌شود.
- لایهٔ شبکه با `Net` تزریق‌پذیر است (OkHttp مشترک).
