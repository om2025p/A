# گزارش فنی ۰۴ — نقشه‌ی API و سرورهای پیناردین

همه‌ی مقادیر این سند از باینری اپ والد (`libapp.so`) و پاسخ واقعی سرور استخراج شده‌اند.

## ۱. میزبان‌ها

| کاربرد | آدرس |
|---|---|
| API اصلی | `https://api.pinardin.com/parent/` |
| Socket | `socket.pinardin.com` |
| مدیا / CDN | `https://media.pinardin.com` |
| لایو (WebRTC سیگنالینگ) | `wss://live.pinardin.com` |
| RTMP | `rtmp://154.91.170.159` |
| وب‌سایت | `https://pinardin.com` · `https://web.pinardin.com` |
| صفحه‌ی نصب فرزند | `https://pnrdn.me/open/` |
| پشتیبانی | `https://t.me/pinardin` · `https://t.me/pinardinfa` |

## ۲. فایل‌های عمومی روی CDN (بدون احتیاج به حساب)

```
https://media.pinardin.com/installer.apk    2,083,706 B   ← نصب‌کننده
https://media.pinardin.com/child.apk       22,651,641 B   ← اپ فرزند (3.7.5)
```
(هر دو با یک HEAD ساده قابل کشف بودند؛ بَکت S3-سازگار با نام `pnrdn` است و لیستینگ نمی‌دهد.)

## ۳. endpointهای عمومی (بدون توکن)

### `GET https://api.pinardin.com/parent/getConfigs/`
کانفیگ کامل اپ. نمونه‌ی فیلدها:

```json
{
  "domain": "pinardin.com",
  "apiUrl": "api.pinardin.com",
  "socketUrl": "socket.pinardin.com",
  "mediaUrl": "media.pinardin.com",
  "liveDomain": "wss://live.pinardin.com",
  "rtmpHost": "rtmp://154.91.170.159",
  "downloadLink": "pnrdn.me",
  "downloadLinkFa": "pnrdn.me",
  "showLifetime": true,
  "showSendToChild": true,
  "iceServers": ["stun:stun.l.google.com:19302", "stun:stun.stunprotocol.org:3478"],
  "turn": "turn:turn.pinardin.com:3478?transport=udp",
  "turnUser": "<redacted>",
  "turnPassword": "<redacted>",
  "dsn": "https://f6bc7c2d…@sentry572.pinardin.com/4",
  "eventUrl": "https://ph571.pinardin.com",
  "eventApiKey": "phc_proh4E…",
  "childRtcV2MinVersion": 340,
  "liveVoiceMinChildVersion": 340,
  "scheduledWindowEnabled": true,
  "videoRecordAllowedIntervals": [15, 30, 60],
  "audioRecordAllowedIntervals": [15, 30, 60],
  "products": { "z": …, "bzr": …, "ply": …, "str": … }
}
```

> اعتبارنامه‌های TURN عمداً ماسک شده‌اند؛ نسخه‌ی کامل در محیط تحلیل محلی
> (`30-analysis/config-public.json`) نگهداری می‌شود و در مخزن قرار نمی‌گیرد.

### `GET https://api.pinardin.com/getPnrdnTexts/`
رشته‌های صفحه‌ی نصب، بدون احتیاج به توکن:
```json
{
  "pnrdn_parent": "If this is the parent's phone, tap here to install Pinardin Parent",
  "pnrdn_child":  "If this is the child's phone, tap here to install Pinardin Child",
  "pnrdn_child_phone_note": "Already have Pinardin on your phone? Now open pnrdn.me on your child's phone.",
  "pnrdn_support": "Support"
}
```

### `POST https://api.pinardin.com/parent/loginByEmail/`
**فرم‌انکد** (نه JSON) — با JSON پاسخ `reason: "empty"` می‌دهد:
```
email=<address>&password=<pass>
→ {"result":200,"message":"success"}      ثبت‌نام/ورود با ایمیل
→ {"result":422,"message":"invalid email","reason":"reserved"}   دامنه‌ی مسدود (مثل example.com)
→ {"result":400,"message":"error timing"}  محدودیت نرخ
```

## ۴. احراز هویت

```
loginByEmail/      ورود/ثبت‌نام با ایمیل + رمز
loginWithNumber/   ورود با شماره موبایل
verifyOtpNumber/   تأیید کد پیامکی
verifyOtp/         تأیید کد
loginWithGoogle/ · loginWithApple/
```

## ۵. گروه‌بندی endpointهای اصلی (۱۵۱ مسیر)

فهرست خام: `data/api-endpoints.txt`

### فرزند و جفت‌سازی
```
openChild/ · childData/ · pairingStatus/ · updateChildInfo/ · deleteChild/
hideApp/ · uninstallProtection/ · getChildReport/
```

### پیام‌ها و شبکه‌های اجتماعی
```
getSocialMessages/ · getSocialRoom/ · getSocialUnread/ · getChildTexts/
sendMessage/ · readMessage/ · deleteMessage/ · toggleReceiveMessages/
getNotifications/ · getInAppNotifications/ · getLatestNotification/
deleteNotifications/ · markNotificationsRead/ · toggleReceiveNotification/
trackNotificationEvent/
```

### صفحه، اسکرین‌شات و ضبط
```
takeScreenshot/ · takeSnapshot/ · getScreenshots/ · getSnapshots/
deleteScreenshot/ · deleteSnapshot/ · setScreenshotInterval/ · setSnapshotInterval/
askForLiveScreen/ · createScreenOffer/ · sendScreenIces/ · disconnectScreen/
disconnectScreenForLive/ · getChildScreenSdp/
video/ · createVideoOffer/ · disconnectVideo/ · getChildVideoSdp/
askVoice/ · askForLiveVoice/ · getChildVoiceSdp/ · switchCamera/ · switchCameraForLive/
```

### تماس و ضبط صدا
```
getCalls/ · deleteCall/ · switchBlockIncomingCalls/ · toggleCallRecorder/
getAudioRecordings/ · deleteAudioRecording/ · setAudioRecordingInterval/
getVideoRecordings/ · deleteVideoRecording/ · setVideoRecordingInterval/
```

### موقعیت
```
startRealtimeLocation/ · stopRealtimeLocation/ · locationsByDate/
switchForceLocation/ · addKnownLocation/
```

### کنترل دستگاه و برنامه‌ها
```
listOfAllApps/ · lockApp/ · unlockApp/ · setScreenLimitation/
setPowerSavingPercent/ · switchForceNetwork/
toggleSafeBrowser/ · toggleSafeSearch/ · addSite/ · removeSite/ · getBlockedSites/
addSearchWord/ · removeSearchWord/ · getWatchWords/ · addWatchWord/ · removeWatchWord/
addSleepLock/ · removeSleepLock/ · addPin/
browserHistory/ · getYoutubeHistory/ · getStatByWeek/ · getStatDetails/
deleteTypedTexts/
```

### تیکت و پشتیبانی
```
tickets/list/ · tickets/create/ · tickets/detail/ · tickets/reply/
tickets/close/ · tickets/rate/ · tickets/config/
agent/sendMessage/ · agent/getHistory/ · agent/image/ · agent/rate/ · agent/rateSession/
sendFeedback/
```

### پرداخت و اشتراک
```
verifyGooglePurchase/ · cryptoInvoice/ · webGatewayInvoice/ · InitWebPurchase/
getInstallments/ · enableInstallments/ · disableInstallments/
paywallViewed/ · getReviews/ · getCountry/ · installReferrer/
```

## ۶. تلمتری

| سرویس | مقدار |
|---|---|
| Sentry (اپ والد) | `…@sentry572.pinardin.com/4` |
| Sentry (نصب‌کننده) | `…@sentry572.pinardin.com/7` |
| PostHog | `https://ph571.pinardin.com` |

نمونه‌ی نرخ نمونه‌گیری رویدادها از `getConfigs`:
`home_viewed 0.25` · `messenger_message_viewed 0.3` · `screenshot_received 0.3` ·
`chat_list_opened 0.5` · `auth_screen_viewed 0.5` …

## ۷. نتیجه‌گیری

سرور یک API معمولی REST با احراز هویت توکنی است — **هیچ آسیب‌پذیری یا بک‌دور مستقیمی
مشاهده نشد**. تنها ورودی‌های بدون احراز هویت `getConfigs/`, `getPnrdnTexts/` و خود
فایل‌های CDN هستند. کل داده‌ی نظارت از سمت اپ فرزند (روی گوشی) جمع و آپلود می‌شود.
