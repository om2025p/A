# گزارش فنی ۰۳ — اپ فرزند (Pinardin Child)

منبع: `https://media.pinardin.com/child.apk` (CDN عمومی وندور، بدون نیاز به حساب)

| مورد | مقدار |
|---|---|
| پکیج | `com.pinaidea.pinaguardian.child` |
| نسخه | 3.7.5 (versionCode 375) |
| حجم | 22,651,641 بایت |
| SHA-256 | `c72d6b82480d519217b3cf42b179cbe76446122966c069ff7bb65cfe2c54550d` |
| نوع | Native (Kotlin/Java) — برخلاف اپ والد که Flutter است |
| کشف | `classes.dex` ≈ 9.9MB + `classes2.dex` ≈ 3.2MB → smali کامل قابل بازیابی |

این اپ همان چیزی است که واقعاً گوشی فرزند را پایش می‌کند. اپ والد فقط نمایش می‌دهد.

## ۱. سرویس‌ها (Recovered از Manifest)

| سرویس | نقش |
|---|---|
| `child.accessibility.Accessibility` | **AccessibilityService** — خواندن متن روی صفحه |
| `child.MyNotificationListenerService` | **NotificationListenerService** — خواندن نوتیفیکیشن‌ها |
| `child.ScreeningService` | **CallScreeningService** — فیلتر/شناسایی تماس |
| `child.service.KidService` | سرویس اصلی فورگراند |
| `child.MessagingService` | FirebaseMessaging — دریافت دستور از سرور |
| `child.BootCompletedService` | اجرای خودکار پس از بوت |
| `io.livekit.android...ScreenCaptureService` | MediaProjection — پخش زنده‌ی صفحه |
| `androidx.work...SystemForegroundService` | کارهای دوره‌ای |

## ۲. دسترسی‌پذیری — قلب پایش پیام‌ها

`res/xml/accessibility_service_config.xml`:

```xml
<accessibility-service
    android:accessibilityEventTypes="typeViewScrolled|typeViewTextChanged|typeWindowContentChanged|typeWindowStateChanged"
    android:accessibilityFeedbackType="feedbackGeneric|feedbackVisual"
    android:notificationTimeout="50"
    android:accessibilityFlags="flagDefault|flagReportViewIds|flagRetrieveInteractiveWindows"
    android:canRetrieveWindowContent="true"
    android:canRequestFilterKeyEvents="true"
    android:canPerformGestures="true"
    android:canTakeScreenshot="true" />
```

معنی عملی:
- `canRetrieveWindowContent` → کل درخت ویو هر برنامه‌ی باز را می‌خواند
- `canRequestFilterKeyEvents` → تایپ‌ها را هم می‌گیرد
- `canTakeScreenshot` → اسکرین‌شات بدون MediaProjection (اندروید ۱۴+)
- `notificationTimeout=50ms` → تقریباً هم‌زمان با تغییر صفحه

### پکیج‌های هدف (فقط چهار عدد)

```
com.whatsapp
org.telegram.messenger
org.telegram.messenger.web
com.instagram.android
```

### شناسه‌های ویو (View IDs) — استخراج پیام واتس‌اپ

```
com.whatsapp:id/message_text                 ← متن پیام
com.whatsapp:id/conversation_contact_name    ← فرستنده / نام چت
com.whatsapp:id/conversation_layout
com.whatsapp:id/conversation_root_layout
com.whatsapp:id/conversation_row_date_divider
com.whatsapp:id/date                          ← تاریخ
com.whatsapp:id/status
com.whatsapp:id/title
com.whatsapp:id/image                         ← تصویر
com.whatsapp:id/media_container
com.whatsapp:id/document_frame
com.whatsapp:id/main_layout

com.instagram.android:id/ig_browser_text_subtitle
```

یعنی وقتی صفحه‌ی چت واتس‌اپ باز می‌شود، نودهای متنی با `getViewIdResourceName()` جدا و به سرور ارسال می‌شوند: فرستنده، متن، زمان، نوع محتوا.

## ۳. لیسنر نوتیفیکیشن

`MyNotificationListenerService` از نوتیفیکیشن‌ها این‌ها را برمی‌دارد:

```
android.title
android.text
android.messages            (MessagingStyle — چند پیام)
android.picture / android.picture.icon   (عکس/آواتار)
android.largeIcon
messaging_style_picture
```

+ تلمتری داخلی: `notification_listener_connected`, `avatar_extract`, `picture_extract`.

## ۴. مجوزهای درخواستی (کامل)

```
ACCESS_BACKGROUND_LOCATION · ACCESS_COARSE_LOCATION · ACCESS_FINE_LOCATION
ACTIVITY_RECOGNITION            (تشخیص پیاده/سواره)
CAMERA · RECORD_AUDIO · MODIFY_AUDIO_SETTINGS · VIBRATE
READ_CONTACTS · READ_PHONE_STATE
PACKAGE_USAGE_STATS             (زمان استفاده از برنامه‌ها)
MANAGE_EXTERNAL_STORAGE · READ_EXTERNAL_STORAGE
GET_TASKS · QUERY_ALL_PACKAGES
SYSTEM_ALERT_WINDOW · EXPAND_STATUS_BAR
REQUEST_INSTALL_PACKAGES · REQUEST_DELETE_PACKAGES
REQUEST_IGNORE_BATTERY_OPTIMIZATIONS · SCHEDULE_EXACT_ALARM · USE_EXACT_ALARM
RECEIVE_BOOT_COMPLETED · WAKE_LOCK · FOREGROUND_SERVICE (+ CAMERA/DATA_SYNC/LOCATION/
MEDIA_PROJECTION/MICROPHONE/SPECIAL_USE/SYSTEM_EXEMPTED)
BLUETOOTH · POST_NOTIFICATIONS · INTERNET · ACCESS_NETWORK_STATE
```

کتابخانه‌های بومی: `libUVCCamera.so` (دوربین USB)، `libjpeg-turbo212.so`، `libjnidispatch.so`،
`libimage_processing_util_jni.so`، `libandroidx.graphics.path.so`.

## ۵. مکانیزم مخفی‌شدن (Recovered)

### الف) از ابتدا بدون آیکون
```xml
<activity android:name=".SecondaryActivity"
          android:enabled="false"        ← تنها ورودی MAIN/LAUNCHER، غیرفعال
          android:exported="true">
    <intent-filter>
        <action android:name="android.intent.action.MAIN"/>
        <category android:name="android.intent.category.LAUNCHER"/>
    </intent-filter>
</activity>
```
پس از نصب هیچ آیکونی ساخته نمی‌شود.

### ب) اجرا فقط از راه دیپ‌لینک یا نصب‌کننده
```
scheme: pinardin://  ·  host: open
مجوز: com.pinaidea.pinaguardian.child.permission.LAUNCH_CHILD
```

### ج) کلید خاموش/روشن از راه دور (FCM)
`MessagingService` پیام `hideApp` را می‌خواند و بلافاصله:

```smali
const-string v8, "true"
invoke-static {v7, v8}, Luv3;->a(Ljava/lang/Object;Ljava/lang/Object;)Z
invoke-virtual {v8, v7}, ChildInfoModel;->setHideApp(Z)V
if-eqz v7, :cond_13
const/4 v7, 0x2                                    # COMPONENT_ENABLED_STATE_DISABLED
:goto_6
new-instance v9, Landroid/content/ComponentName;
const-class v10, Lcom/pinaidea/pinaguardian/child/SecondaryActivity;
invoke-virtual {v8, v9, v7, v4}, Landroid/content/pm/PackageManager;->setComponentEnabledSetting(...)
```

### د) استتار در Device Admin
```xml
<receiver android:name=".admin.MyAdmin"
          android:label="@string/settings"        ← در UI: «Settings»
          android:description="@string/settings"
          android:exported="true" />
```
`res/xml/device_admin.xml` → `<uses-policies><force-lock/></uses-policies>`
تا وقتی این «Settings» در Device admin apps غیرفعال نشود، حذف اپ ممکن نیست.

### ه) پرچم‌های سروری مرتبط در `ChildInfoModel`
`hideApp` · `hasUninstallProtectionEnabled`

### و) فعالیت‌های کمکی
`excludeFromRecents="true"` + تم‌های `Theme.Transparent` / `Theme.LittleActivity`

**راه کشف:** `Settings → Device admin apps` → آیتمی به نام «Settings»
یا `adb shell pm list packages -d | grep pinaidea`.

## ۶. وضعیت بازیابی

| بخش | وضعیت |
|---|---|
| Manifest، سرویس‌ها، مجوزها، کانفیگ دسترسی‌پذیری | **Recovered** |
| لیست پکیج‌های هدف و View IDها | **Recovered** |
| مکانیزم مخفی‌سازی و دستورهای FCM | **Recovered** |
| کلاس‌ها و منطق کامل Kotlin | **Recovered در سطح smali** (قابل دی‌کامپایل با jadx) |
| نام واقعی متغیرها/کامنت‌ها | **Unrecoverable** (obfuscated با R8) |
