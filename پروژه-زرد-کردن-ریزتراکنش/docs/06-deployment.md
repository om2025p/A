# ۰۶ — نصب و راه‌اندازی

## ۱. پیش‌نیازها

| مورد | حداقل | پیشنهاد |
|---|---|---|
| پایتون | ۳٫۹ | ۳٫۱۱+ |
| پکیج‌ها | `pymupdf`, `numpy` | همان |
| حافظه | ۲۵۶ مگابایت | ۱ گیگابایت (برای خروجی ۴۰۰ DPI) |
| دیسک | ۵۰۰ مگابایت | ۲ گیگابایت (خروجی‌های موقت) |

```bash
pip install pymupdf numpy
```

هیچ فریم‌ورک وب، دیتابیس یا Node.js لازم نیست.

## ۲. متغیرهای محیطی

| متغیر | پیش‌فرض | کاربرد |
|---|---|---|
| `PORT` | `12000` | پورت شنود |
| `PANEL_WORK` | `/workspace/work` | ریشه‌ی کش و خروجی‌ها |
| `PANEL_KEY_FILE` | `/workspace/tools/.upload_key` | محل فایل کلید |

اگر فایل کلید نبود، سرور یک کلید تصادفی می‌سازد و با مجوز `0600` ذخیره می‌کند و در
لاگ چاپ می‌کند:

```
statement panel on :12000 | sources=['/workspace/uploads', ...] | key=…
```

> اگر پوشه‌های `/workspace/...` روی سیستم تو وجود ندارد، پیش از اجرا آن‌ها را بساز یا
> `PANEL_WORK` را تغییر بده. مسیر پوشه‌ی آپلود در کد ثابت است؛ برای محیط شخصی می‌توانی در
> `server.py` مقدار `UPLOAD_DIR` را عوض کنی.

> پوشه‌ی پروژه نام فارسی دارد (`پروژه-زرد-کردن-ریزتراکنش`). در مسیرهای خط فرمان
> همیشه آن را در گیومه بگذار: `"پروژه-زرد-کردن-ریزتراکنش/app/server.py"`.
> اگر فاصله استفاده کنی، شل مسیر را به دو آرگومان می‌شکند.

## ۳. اجرای ساده

```bash
git clone <repo> && cd <repo>      # ریشه‌ی مخزن A
pip install pymupdf numpy
python3 "پروژه-زرد-کردن-ریزتراکنش/app/server.py"
```

سپس:

```bash
KEY=$(cat /workspace/tools/.upload_key)
echo "http://127.0.0.1:12000/?k=$KEY"
```

## ۴. اجرای دائمی با systemd

```ini
# /etc/systemd/system/statement-panel.service
[Unit]
Description=Statement yellow-highlight panel
After=network.target

[Service]
Type=simple
User=www-data
WorkingDirectory=/opt/A
Environment=PORT=12000
Environment=PANEL_WORK=/var/lib/statement-panel
Environment=PANEL_KEY_FILE=/etc/statement-panel/key
ExecStart=/usr/bin/python3 "/opt/A/پروژه-زرد-کردن-ریزتراکنش/app/server.py"
Restart=on-failure
RestartSec=3

[Install]
WantedBy=multi-user.target
```

```bash
sudo mkdir -p /var/lib/statement-panel /etc/statement-panel
sudo systemctl daemon-reload
sudo systemctl enable --now statement-panel
journalctl -u statement-panel -f
```

## ۵. HTTPS و دسترسی از اینترنت

سرور خودش TLS ندارد. جلوی آن یک پروکسی بگذار:

```nginx
server {
    listen 443 ssl;
    server_name panel.example.com;

    ssl_certificate     /etc/letsencrypt/live/panel.example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/panel.example.com/privkey.pem;

    client_max_body_size 130M;      # آپلود تا ۱۲۰ مگابایت

    location / {
        proxy_pass http://127.0.0.1:12000;
        proxy_read_timeout 600s;     # خروجی ۴۰۰ DPI طول می‌کشد
        proxy_request_buffering off;  # آپلود جریانی
    }
}
```

نکته: خروجی روی سرور ساخته می‌شود، پس حتی اگر مرورگر قطع شود کار ادامه پیدا می‌کند.

## ۶. Docker (اختیاری)

```dockerfile
FROM python:3.12-slim
WORKDIR /app
COPY "پروژه-زرد-کردن-ریزتراکنش/app" ./app
RUN pip install --no-cache-dir pymupdf numpy
ENV PORT=12000 PANEL_WORK=/data PANEL_KEY_FILE=/data/key
VOLUME ["/data"]
EXPOSE 12000
CMD ["python3", "app/server.py"]
```

```bash
docker build -t statement-panel .
docker run -d -p 12000:12000 -v panel-data:/data statement-panel
cat <(docker exec <id> cat /data/key)   # کلید
```

## ۷. نگهداری

| کار | روش |
|---|---|
| دیدن وضعیت | `curl -s localhost:12000/healthz` |
| پاک‌کردن خروجی‌های قدیمی | خودکار (۲ ساعت)؛ دستی: `rm -rf $PANEL_WORK/jobs/*` |
| پاک‌کردن کش تحلیل | `rm -rf $PANEL_WORK/cache/*` (بار بعد دوباره ساخته می‌شود) |
| تغییر کلید | فایل کلید را حذف کن و سرور را ری‌استارت کن |
| ارتقای کد | `git pull && systemctl restart statement-panel` |
| بکاپ | فقط فایل‌های PDF مهم‌اند؛ کش و jobها ارزش بکاپ ندارند |

## ۸. مصرف منابع در عمل

| حالت | مشاهده |
|---|---|
| بیکار | ~۵۰ مگابایت RAM |
| اسکن سند ۱۰۰ صفحه | ~۲–۳ ثانیه، اوج ۱۵۰ مگابایت |
| خروجی ۹۸ صفحه ۳۰۰ DPI | ~۴۲ ثانیه، اوج ~۲۵۰ مگابایت، ۱۰۳ مگابایت دیسک |

## ۹. چک‌لیست بعد از نصب

1. `GET /healthz` → `{"ok": true}`
2. باز کردن `/?k=<کلید>` → پنل با فهرست فایل‌ها
3. انتخاب یک فایل → فهرست تاریخ‌ها پر شود
4. تب تراکنش‌ها → فهرست ردیف‌ها با مبلغ و کارت
5. یک تراکنش را تیک بزن → پیش‌نمایش همان سطر را زرد کند
6. «فقط صفحات زرددار» + ۳۰۰ DPI → دو لینک دانلود کار کند

اگر هر کدام نشد: [07-troubleshooting.md](07-troubleshooting.md)
