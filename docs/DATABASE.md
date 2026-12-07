# دیتابیس (Room)

- نام: `imana.db` — نسخهٔ فعلی: **۷**
- فایل تعریف: `data/db/ImanaDatabase.kt`، جدول‌ها در `Entities.kt`
- اسکیماهای صادرشده: `app/schemas/ir.imana.messenger.data.db.ImanaDatabase/*.json`

## چرا فقط بخشی از داده‌ها در Room است

پیامک‌ها مرجع اصلی‌شان دفترچهٔ گوشی (`content://sms`) است. Room فقط چیزهایی را
نگه می‌دارد که گوشی ندارد: صف ارسال، وضعیت قطعات، فلگ‌های گفتگو، لیست مسدود،
و یک کپی از نام مخاطبین برای جستجوی سریع.

## جدول‌ها

### `outbox` — صف ارسال
| فیلد | معنی |
|---|---|
| `id` | کلید |
| `recipients` | گیرنده‌ها (جدا شده با `,`) |
| `batchId` | گروه ارسال برای «لغو همه» |
| `body` | متن کامل |
| `subscriptionId` | سیم‌کارت انتخابی (`-1` = پیش‌فرض) |
| `threadId` | گفتگوی مربوطه (اختیاری) |
| `partsTotal`, `encoding` | تعداد قطعه و GSM-7/UCS-2 |
| `createdAt`, `sendAt` | زمان ساخت و زمان مجاز ارسال (Undo) |
| `state` | `QUEUED SENDING SENT PARTIAL DELIVERED FAILED CANCELLED` |
| `error` | متن خطای فارسی |
| `providerId`, `insertedIntoProvider` | شناسه در دفترچهٔ گوشی و اینکه ثبت شده یا نه |
| `scheduled` | آلارم ست شده است |

### `outbox_part` — وضعیت هر قطعه
کلید مرکب `(messageId, partIndex)`؛ فیلدهای `sent`, `delivered`, `errorCode`,
`sentAt`, `deliveredAt`. دو تیک فقط وقتی سبز می‌شود که همهٔ ردیف‌ها `delivered = true`
باشند.

### `thread_flag` — تنظیمات هر گفتگو
`threadId` (کلید)، `pinned`, `archived`, `muted`, `popup`.

### `blocked_number`
`number` (کلید، به شکل canonical)، `createdAt`.

### `contact_name`
`key` (شمارهٔ canonical)، `name`, `updatedAt` — کپی برای جستجوی بی‌درنگ.

### `messages`
کپی سبک پیام‌های دفترچه برای جستجو: `id`, `threadId`, `address`, `body`,
`bodyNorm` (نرمال‌شده برای LIKE)، `date`, `isIncoming`. ایندکس روی
`threadId`, `date`, `address`.

## مهاجرت‌ها

هر نسخه یک `Migration` دارد که فقط ستون/جدول جدید اضافه می‌کند؛ هیچ‌وقت داده پاک نمی‌شود.
- نسخهٔ ۶ → ۷: افزودن `thread_flag.popup`
- نسخهٔ ۵ → ۶: جدول `messages` و ایندکس‌ها

قاعده: تغییر اسکیما بدون `Migration` = کرش در دستگاه کاربر. تست مهاجرت در
`TESTING.md` توضیح داده شده.
