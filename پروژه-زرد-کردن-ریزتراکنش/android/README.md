# زردکن ریزتراکنش — برنامه اندروید

نسخه‌ی نصب‌شدنی و **کاملاً آفلاین** پنل زرد کردن ریزتراکنش. بدون سرور، بدون پایتون، بدون ارسال فایل به اینترنت.

- بسته (package): `ir.om.highlight`
- نسخه: `1.1` (versionCode 3)
- حداقل اندروید: ۷ (API 24) — هدف: **۳۳ (اندروید ۱۳)**
- خروجی: `app/build/outputs/apk/release/app-release-unsigned.apk` (~۹MB) که با `apksigner` امضا می‌شود
- آیکون: PNG در همه‌ی چگالی‌ها + آیکون تطبیقی v26

## نصب

1. فایل APK را به گوشی منتقل کن (تلگرام/کابل).
2. بازش کن؛ اگر پرسید «نصب از منابع ناشناس» را اجازه بده.
3. آیکون «زردکن ریزتراکنش» اضافه می‌شود.

## استفاده

1. **انتخاب PDF** → صورت‌حساب بانکی را بده (کشاورزی/Crystal و بلوبانک/Jasper هر دو).
2. برنامه تمام صفحات را می‌خواند و تعداد صفحه/تراکنش و درصد اعتبار زنجیره‌ی مانده را نشان می‌دهد.
3. **تب روزها**: هر روز یک ردیف با تعداد سطر؛ تیک بزن یا «انتخاب همه».
4. **تب تراکنش‌ها**: جست‌وجوی آزاد (شماره کارت/شبا/نام/مبلغ) + فیلتر ۴ رقم آخر، بازه مبلغ.
   - روی هر ردیف بزن → پیش‌نمایش همان صفحه با هایلایت زرد.
5. کیفیت را انتخاب کن (۲۰۰/۳۰۰/۴۰۰ DPI) و **ساخت خروجی** را بزن.
6. **ارسال ZIP** (تصاویر PNG) یا **ارسال PDF** → مستقیم به واتساپ/تلگرام/روبیکا.

«فقط صفحات زرددار» به‌صورت پیش‌فرض روشن است تا حجم کم بماند؛ برای خروجی کل سند خاموشش کن (روی ۹۹ صفحه‌ی ۳۰۰DPI کند و سنگین است).

## دقت اندازه‌گیری‌شده

| سند | صفحه | سطر | زنجیره‌ی مانده | جست‌وجو |
|---|---|---|---|---|
| کشاورزی | ۹۹ | ۷۷۲ | ۹۹.۹٪ | کارت `…4623` → ۱۶۷ سطر |
| بلوبانک | ۹۸ | ۱۳۶۶ | ۸۷.۸٪ | شبا → ۱۰۸ سطر |

این اعداد با نسخه‌ی پایتون یکسان است (پایتون: ۷۷۲ / ۱۳۶۶ و ۱.۰ / ۸۷.۹٪).

## معماری

```
engine/src/main/kotlin/          موتور مشترک، بدون وابستگی به pdfbox
  Engine.kt    Text, Grouping, Layout, PageReader, Engine.scan (سطر، ستون، زنجیره)
app/src/main/java/ir/om/highlight/
  AndroidPdf.kt   پیاده‌سازی PageReader با pdfbox-android (com.tom_roush)
  Renderer.kt     رندر PDFRenderer + هایلایت MULTIPLY + ZIP/PDF
  MainActivity.kt رابط کاربری راست‌به‌چپ
enginejvm/                       هارنس تست JVM با Apache PDFBox (org.apache)
```

نکته‌ی کلیدی: `pdfbox-android` بسته‌ها را به `com.tom_roush.pdfbox` منتقل کرده و از
`android.graphics.PointF` استفاده می‌کند؛ برای همین موتور الگوریتم از کتابخانه جدا شده و
هر پلتفرم فقط پل نازک خودش را دارد (`AndroidPdf` / `JvmPdf`).

جزئیات الگوریتم در `../docs/03-algorithm.md` و صحت‌سنجی در `../docs/05-accuracy.md`.

## ساخت مجدد

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk      # platforms;android-34 + build-tools;34.0.0
gradle :app:assembleDebug
```

تست موتور روی سیستم (بدون گوشی):

```bash
gradle :enginejvm:installDist
java -cp "enginejvm/build/install/enginejvm/lib/*" ir.om.highlight.engine.SelfTestKt "statement.pdf"
java -Djava.awt.headless=true -cp "enginejvm/build/install/enginejvm/lib/*" \
     ir.om.highlight.engine.PreviewKt "statement.pdf" /tmp/preview.png 1
```

## محدودیت‌ها

- PDF اسکن‌شده (تصویری) پشتیبانی نمی‌شود؛ OCR ندارد.
- اگر جدول خط‌کشی نداشته باشد، حالت تقریبی با دقت کمتر فعال می‌شود.
- خروجی PDF تصویری است (نه وکتور با متن انتخاب‌پذیر).
- PDF رمزدار پشتیبانی نمی‌شود (جدول‌های BouncyCastle برای کم‌کردن حجم حذف شده‌اند).
- APK با کلید دیباگ امضا شده؛ برای انتشار در بازار/گوگل‌پلی باید کلید انتشار بسازی.
