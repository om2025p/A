# ۰۴ — مرجع API

همه‌ی پاسخ‌ها JSON هستند مگر آنکه صریحاً PNG/ZIP/PDF ذکر شود. احراز هویت با یکی از
دو روش:

```bash
-H "X-KEY: <کلید>"            # هدر
"?k=<کلید>"                    # کوئری‌استرینگ (برای باز کردن پنل در مرورگر)
```

بدون کلید یا با کلید غلط: `401 {"error": "کلید نامعتبر"}`

---

## `GET /` و `GET /index.html`

صفحه‌ی پنل. نیازمند `?k=`. بدون کلید یک صفحه‌ی HTML ساده با پیام «دسترسی لازم است»
و کد ۴۰۱ برمی‌گردد.

## `GET /healthz`

بدون کلید. برای probe سلامت:

```json
{"ok": true}
```

## `GET /static/<file>`

سرو فایل‌های رابط کاربری (فقط از پوشه‌ی `app/static`، فقط basename).

---

## `GET /api/files`

فهرست PDFهای قابل استفاده در سه منبع: `/workspace/uploads`، `/workspace/work/src`،
ریشه‌ی مخزن.

```json
{
  "files": [
    {
      "id": "07599e3b66fd101a",
      "name": "statement-keshavarzi.pdf",
      "dir": "src",
      "pages": 99,
      "size": 328551,
      "mtime": 1764153142
    }
  ]
}
```

| فیلد | معنی |
|---|---|
| `id` | `sha1(realpath)[:16]` — شناسه‌ای که در بقیه‌ی APIها استفاده می‌شود |
| `dir` | پوشه‌ی میزبان (`uploads`, `src`, نام ریشه‌ی مخزن) |
| `pages` | تعداد صفحه (در صورت خطا: `0`) |

## `GET /api/scan?id=<file_id>`

تحلیل کامل سند. بار اول چند ثانیه طول می‌کشد، سپس از کش دیسکی خوانده می‌شود.

```json
{
  "pages": 99,
  "dates": {"1401/11/26": 1, "1401/11/04": 1},
  "page_dates": [{"page": 1, "dates": {"1398/12/03": 1}}],
  "fallback_pages": [],
  "chain_rate": 1.0,
  "rows": [
    {
      "key": "99:1444",
      "page": 99,
      "date": "1401/11/26",
      "time": "10:52",
      "row_no": 772,
      "deposit": 753,
      "withdraw": 0,
      "balance": 301176,
      "card": "6037991111223344",
      "desc": "انتقال از حساب 11111111",
      "text": "162490 1788 02:27 1 1398/12/03 10,041 627 0 11111111 انتقال از حساب",
      "ok": true
    }
  ]
}
```

| فیلد | معنی |
|---|---|
| `dates` | تاریخ → تعداد سطر (فقط تاریخ‌های داخل جدول) |
| `page_dates` | همان اطلاعات به تفکیک صفحه (برای پرش به صفحه‌ی زرددار) |
| `fallback_pages` | صفحه‌هایی که خطوط جدول پیدا نشد و از حالت تقریبی استفاده شد |
| `chain_rate` | نسبت سطرهای سازگار با معادله‌ی مانده (۰ تا ۱) |
| `rows[].key` | کلید پایدار ردیف: `صفحه:round(موقعیت×۱۰)` |
| `rows[].ok` | `true` سازگار، `false` مشکوک، `null` قابل‌سنجش نبود |
| `rows[].text` | متن کامل سطر (نرمال‌شده، حداکثر ۴۰۰ نویسه) — پایه‌ی جست‌وجوی کارت/شبا/نام در رابط |

خطاها: `404 {"error": "فایل پیدا نشد"}`، `500` در صورت خطای تحلیل.

## `POST /api/preview`

بدنه‌ی JSON:

```json
{"id": "…", "page": 99, "dates": ["1401/11/26"], "rows": ["99:1444"], "dpi": 130}
```

پاسخ: `image/png` (خام، نه JSON). `dates` و `rows` می‌توانند هر دو یا فقط یکی پر باشند.
`dpi` پیش‌فرض ۱۲۰.

```bash
curl -s -X POST -H "X-KEY: $KEY" -H "Content-Type: application/json" \
  -d '{"id":"07599e3b66fd101a","page":99,"rows":["99:1444"],"dpi":150}' \
  http://127.0.0.1:12000/api/preview -o page99.png
```

## `POST /api/export`

```json
{
  "id": "…",
  "dates": ["1402/02/08"],
  "rows": ["99:1444", "99:1170"],
  "dpi": 300,
  "only_marked": true,
  "pdf": true
}
```

| فیلد | پیش‌فرض | معنی |
|---|---|---|
| `dates` | `[]` | روزهای کامل |
| `rows` | `[]` | تراکنش‌های مشخص (کلید ردیف) |
| `dpi` | `300` | ۲۰۰/۳۰۰/۴۰۰ |
| `only_marked` | `false` | فقط صفحاتی که هایلایت دارند |
| `pdf` | `true` | ساخت PDF تک‌فایل |

حداقل یکی از `dates` یا `rows` لازم است.

پاسخ فوری:

```json
{"job": "003b4bab9c84"}
```

خطاها:

| کد | معنی |
|---|---|
| `400` | فایل/انتخاب ناقص یا JSON نامعتبر |
| `409` | یک خروجی دیگر در حال ساخت است |
| `404` | فایل پیدا نشد |

## `GET /api/job/<job_id>`

```json
{
  "id": "003b4bab9c84",
  "status": "running",
  "done": 42,
  "total": 98,
  "started": 1764153253
}
```

پس از پایان:

```json
{
  "id": "003b4bab9c84",
  "status": "done",
  "pages": 98,
  "marked_pages": 2,
  "zip_bytes": 48458658,
  "pdf_bytes": 55376547,
  "has_pdf": true
}
```

`status` یکی از `running` / `done` / `error` (در حالت خطا فیلد `error` هم دارد).
کارها فقط در حافظه نگه داشته می‌شوند؛ با ری‌استارت سرور، وضعیت گم می‌شود ولی فایل‌ها
روی دیسک می‌مانند.

## `GET /api/download?job=<id>&kind=zip|pdf`

دانلود مستقیم با `Content-Disposition: attachment`.

| kind | فایل |
|---|---|
| `zip` | `highlighted_images.zip` |
| `pdf` | `highlighted.pdf` |

`404` اگر خروجی نباشد. برای درخواست از مرورگر باید `&k=<کلید>` هم اضافه شود (لینک‌های
پنل خودشان کلید را می‌گذارند).

## `POST /api/upload?name=<filename>`

بدنه = داده‌ی خام فایل (نه multipart). فرمت‌های مجاز: `.pdf` و `.zip`؛ سقف ۱۲۰ مگابایت.

```bash
curl -X POST -H "X-KEY: $KEY" \
  --data-binary @"صورتحساب.pdf" \
  "http://127.0.0.1:12000/api/upload?name=%D8%B5%D9%88%D8%B1%D8%AA%D8%AD%D8%B3%D8%A7%D8%A8.pdf"
```

پاسخ:

```json
{"ok": true, "added": ["صورتحساب.pdf"], "files": [ … ]}
```

اگر ZIP بفرستی، همه‌ی PDFهای داخلش استخراج و اضافه می‌شوند (`added` فهرست آن‌ها را
می‌دهد) و خود ZIP حذف می‌شود.

| کد | معنی |
|---|---|
| `400` | نام/فرمت نامجاز، فایل خالی، ZIP خراب |
| `413` | حجم بیش از ۱۲۰ مگابایت |

## `POST /api/delete`

```json
{"id": "07599e3b66fd101a"}
```

فقط فایل‌های داخل `/workspace/uploads` قابل حذف‌اند (`403` در غیر این صورت).

```json
{"ok": true, "files": [ … ]}
```

---

## نمونه‌ی کامل با اسکریپت

```python
import json, time, urllib.request

KEY = open('/workspace/tools/.upload_key').read().strip()
BASE = 'http://127.0.0.1:12000'

def api(path, payload=None, raw=False):
    req = urllib.request.Request(
        BASE + path,
        data=json.dumps(payload).encode() if payload is not None else None,
        headers={'X-KEY': KEY, 'Content-Type': 'application/json'})
    body = urllib.request.urlopen(req, timeout=180).read()
    return body if raw else json.loads(body)

scan = api('/api/scan?id=07599e3b66fd101a')
rows = [r for r in scan['rows'] if r['date'] == '1401/11/26']
job = api('/api/export', {'id': '07599e3b66fd101a',
                          'rows': [r['key'] for r in rows],
                          'dpi': 300, 'only_marked': True})['job']
while api('/api/job/' + job)['status'] == 'running':
    time.sleep(1)
open('out.pdf', 'wb').write(api(f'/api/download?job={job}&kind=pdf', raw=True))
```

## جدول کدهای خطا

| کد | معنی |
|---|---|
| `400` | پارامتر ناقص / JSON نامعتبر / فایل نامجاز |
| `401` | کلید غلط یا جاافتاده |
| `403` | حذف فایلی خارج از پوشه‌ی آپلود |
| `404` | فایل، کار یا خروجی پیدا نشد |
| `409` | خروجی هم‌زمان دیگر |
| `413` | فایل بزرگ‌تر از سقف |
| `500` | خطای تحلیل/رندر (متن خطا در `error`) |
