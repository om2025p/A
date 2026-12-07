# معماری ایمانا

## نمای کلی

```
┌──────────────────────────────────────────────┐
│  UI (Jetpack Compose)                        │
│  Conversations · Chat · Contacts · Settings  │
└───────────────────┬──────────────────────────┘
                    │ ViewModel (StateFlow)
┌───────────────────▼──────────────────────────┐
│  Outbox (صف ارسال)                           │
│  SendPolicy · ChatSession · SchedulePolicy   │
│  OutboxManager · UndoSendService             │
└───────────────────┬──────────────────────────┘
                    │
┌───────────────────▼──────────────────────────┐
│  SMS Engine                                  │
│  GsmUtils (قطعه‌بندی) · SmsSender (SmsManager)│
│  SmsReceiver · ReplyReceiver · SendAlarm     │
└───────────────────┬──────────────────────────┘
                    │
┌───────────────────▼──────────────────────────┐
│  Data                                        │
│  SmsRepository (ContentProvider)             │
│  Room: outbox · outbox_part · thread_flag    │
│  SettingsRepository (DataStore)              │
└──────────────────────────────────────────────┘
```

## مسیر ارسال یک پیام

```
Composer → ChatViewModel.send()
   ↓
ChatSession.validate(recipients)      ← گیرنده‌ها باید در نشست گفتگو باشند
   ↓
SendPolicy.evaluate(recipients)       ← حداکثر یک گیرنده بدون تأیید صریح
   ↓
OutboxManager.enqueue()               ← درج در outbox با sendAt = now + undoDelay
   ↓
UndoSendService (شمارش معکوس)  یا  AlarmManager (زمان‌بندی)
   ↓
OutboxManager.sendNow()  ← claim اتمیک QUEUED → SENDING (ضد ارسال تکراری)
   ↓
SmsSender.send()  ← SmsManager.sendMultipartTextMessage با UDH
   ↓
SendResultReceiver → refreshState() ← وضعیت هر قطعه جداگانه
   ↓
دو تیک فقط وقتی همه قطعات DELIVERED باشند
```

## قواعد امنیتی

| قاعده | کلاس | رفتار |
|---|---|---|
| گیرنده خارج از گفتگو | `ChatSession` | رد ارسال با پیام فارسی |
| بیش از یک گیرنده بدون تأیید | `SendPolicy` | رد ارسال |
| شماره تکراری | `SendPolicy` | یکی می‌شود |
| بیش از ۲۰ گیرنده | `SendPolicy` | رد |
| متن خالی | `SendPolicy` | رد |
| زمان گذشته | `SchedulePolicy` | رد |

## وضعیت پیام (Outbox)

```
QUEUED ──claim──► SENDING ──► SENT ──► DELIVERED
   │                  │         │
   │                  └─────────┴──► PARTIAL (بخشی از قطعات)
   └──► CANCELLED                └──► FAILED
```

- `claim(id, SENDING)` فقط وقتی `state = 'QUEUED'` است موفق می‌شود؛ همین از ارسال
  دوباره پس از راه‌اندازی مجدد جلوگیری می‌کند.
- `visibleFlow()` همه پیام‌های ذخیره‌نشده در دفترچه را نشان می‌دهد تا پیام ارسال‌شده
  ناپدید نشود.

## شروع سریع برنامه

```
باز شدن برنامه
   ↓
Room: conversation_cache.allOnce()      ← ~۲۰ms، لیست قبلی
   ↓ emit
UI فهرست گفتگوها (کامل با اسم)
   ↓ در پس‌زمینه
scanConversations()  ← خواندن دفترچه پیامک (تا ۳۰۰۰ پیام)
   ↓
به‌روزرسانی لیست + نوشتن در cache
```

کش مخاطبین هم در `ServiceLocator.init` گرم می‌شود تا نام‌ها از اولین قاب درست باشند.

## جستجو

```
متن جستجو (فهرست گفتگوها)
   ↓ debounce ۲۵۰ms
SmsRepository.searchMessages(q)   ← SELECT ... WHERE body LIKE %q% ORDER BY date DESC LIMIT 120
   ↓
MessageHit (شماره، نام، متن، تاریخ، threadId)
   ↓ نمایش با هایلایت (SearchHighlight.matchRanges)
کلیک روی نتیجه
   ↓ chatRoute(threadId, address, target = messageId)
ChatScreen: scrollToItem(index) + چشمک زرد سه‌باره
```

هایلایت با `matchRanges` (خالص و تست‌پذیر) ساخته می‌شود؛ رنگ پس‌زمینه در لایه UI
اعمال می‌شود تا منطق جستجو به Compose وابسته نباشد.

## تعرفه و هزینه

`SettingsRepository.smsTariff` (تومان برای هر قطعه، پیش‌فرض ۰ = غیرفعال).
هزینه تقریبی = تعداد قطعه × تعرفه؛ در کادر نوشتن و پنجره جزئیات نمایش داده می‌شود.

## مهاجرت‌های دیتابیس

| نسخه | تغییر |
|---|---|
| ۱→۲ | ستون `scheduled` و `scheduledAt` در outbox |
| ۲→۳ | ستون `sentAt` و `deliveredAt` در outbox_part |
| ۳→۴ | جدول `conversation_cache` برای نمایش فوری فهرست گفتگوها |
| ۴→۵ | جدول‌های `contact_name` و `cached_message` برای کش نام مخاطب و پیام‌ها |
| ۵→۶ | جدول `messages` (دفترچه داخلی) و حذف جدول‌های کش |

## پنجره پیام‌ها

هر گفتگو حداکثر ۱۵۰۰ پیام آخر را می‌خواند (`ORDER BY date DESC` سپس مرتب‌سازی
صعودی). برای گفتگوهای بسیار طولانی، قدیمی‌ترها بارگذاری نمی‌شوند.

## تست‌ها

| فایل | تعداد | موضوع |
|---|---|---|
| `GsmUtilsTest` | ۱۲ | قطعه‌بندی GSM-7 و UCS-2 |
| `SendPolicyTest` | ۱۰ | قواعد گیرنده |
| `ChatSessionTest` | ۹ | محیط ایزوله |
| `SchedulePolicyTest` | ۵ | زمان‌بندی |
| `ChatItemsTest` | ۶ | ترتیب نمایش |
| `MessageStatsTest` | ۵ | آمار پیام |
| `SearchHighlightTest` | ۴ | بازه‌های مطابقت و برش متن |

اجرا:

```bash
./gradlew testDebugUnitTest
```
