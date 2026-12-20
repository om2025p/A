# World Explorer — گزارش تست خودکار دکمه‌ها

اجرا: `qa-auto.html` (هارنس) + `qa-game-touch.html` (کپی بازی با لمس شبیه‌سازی‌شده)
روش: هر دکمه با `pointerdown/pointerup/click` زده می‌شود، وضعیت بازی قبل/بعد مقایسه
می‌شود (running، paused، driving، ارتفاع/مختصات، جان، توان، طناب، آتش، آب، HUD،
drawer، نقشه) و خطاهای JS شمرده می‌شوند.

## باگ واقعی که پیدا و رفع شد

**ماژول وسایل کوهنوردی و طناب هیچ‌وقت نصب نمی‌شد.** در لیست بوت:

```
__WE_CLIMB_INSTALL, __WE_AIR_INSTALL, __WE_V4_INSTALL, __WE_FX_INSTALL,
__WE_HOLD_INSTALL, __WE_BUTTONS_INSTALL, __WE_WORLD_INSTALL
```

`__WE_GEAR_INSTALL` تعریف شده بود ولی صدا زده نمی‌شد؛ نتیجه: `window.__gear`
وجود نداشت، دکمهٔ «🪝 قلاب» ساخته نمی‌شد و طناب کار نمی‌کرد.
رفع: `__WE_GEAR_INSTALL(window.__game)` بعد از `__WE_WORLD_INSTALL` (با try/catch).
تأیید: `__gear` = {toggle, throw, release, fit, gate, state}، `#btnRope` ساخته می‌شود،
و با زدن دکمه پیام «طناب به کوه وصل شد» می‌آید.

## نتیجهٔ اجرای خودکار (v67)

تأییدشده (۲۴): btnLayoutReset, btnFixPads, btnLayoutEdit, btnSaveWorld, btnStart,
joy, btnCrouch, btnSit, btnRope, btnDigMode, btnFire, btnVehicles, btnEnterCar,
btnBrake, btnLeft, btnMap, btnPauseMenu, btnSeaPause, btnFixPads2, btnSavePause,
btnBack, btnHudToggle, weDrawerTab, weDeathBtn

بدون خطای JS: ۰ خطا.

نامشخص (محدودیت تست خودکار، نه باگ): btnJump (در ۲۲۰ms باید نمونه‌برداری شود),
btnRun (افت توان در ۳ ثانیه ~۰٫۰۱ است), btnDig (نیاز به نشانه‌گیری به زمین),
btnFullscreen (نیاز به ژست کاربر), optSea/optHaze/optTouchUI (select نیاز به change
رویداد دارد), btnMapEditor, weDrawerAll, چند دکمهٔ ماشین که فقط در حالت خاص نمایش
داده می‌شوند.

## باگ‌های باقی‌ماندهٔ شناخته‌شده

- `btnSam` / `__sam`: سیستم پدافند در این دنیا نصب نمی‌شود (عمداً؛ دنیای v4 توپ را حذف کرده).

## v69 — چهار باگ که کاربر گزارش کرد

| # | مشکل | علت | رفع |
|---|---|---|---|
| ۱ | دکمهٔ نقشه (ماشین) نقشه را باز نمی‌کرد | با هر ضربه `hudPanels` را toggle می‌کرد، پس نقشهٔ باز را می‌بست | همیشه باز می‌کند + پیام «نقشه باز شد» |
| ۲ | دکمهٔ منو (☰) و دکمه‌های HUD کار نمی‌کردند | یک بلوک CSS بعدی `#hud{z-index:30}` و `#touch{z-index:38!important}` را پین کرده بود؛ لایهٔ لمس روی HUD بود و ضربه‌ها به پد نگاه می‌رسید | `#hud` به 45 رفت؛ تست hit-test: `btnPauseMenu > btnLook` شد `btnPauseMenu` |
| ۳ | آتش روشن نمی‌شد | چوب تمام می‌شد و تا ۴۵ ثانیه هیچ چوبی نمی‌رسید | شروع با ۵ چوب، رشد هر ۲۰ ثانیه تا ۹، و اگر دست خالی باشد یک چوب از زمین برداشته می‌شود؛ دکمه z-index 46 + fallback روی click |
| ۴ | لبه‌های صفحه هنگام سرما یخ نمی‌بست | آستانهٔ یخ‌زدگی `tempC < 3` بود، ولی بلندترین نقطهٔ این دنیا ~۲٫۲ کیلومتر است و دما هرگز زیر ۳ نمی‌رسد | آستانه ۱۲ درجه، دامنه ۲۴ → در قله frost ≈ ۰٫۴۸ |

تأیید با تست hit-test و رفتار: fire=1 آتش و wood ۵→۴، منو باز/بسته شد،
`hudPanels.collapsed=false` بعد از دکمهٔ نقشه، `effects.frost=0.477` در قله.

## v70 — آتش و آب

| مورد | علت | رفع |
|---|---|---|
| آتش کل جهان را روشن می‌کرد و از ۲۰ متری فقط نور دیده می‌شد | `classes()` اولین نور صحنه را برمی‌داشت که **خورشید (DirectionalLight)** بود؛ آتش یک خورشید دوم با شدت ۲٫۴ می‌ساخت | فقط `isPointLight` پذیرفته می‌شود (در این صحنه وجود ندارد)، شعله از ۲٫۴ به ۱٫۱۵، و به‌جای نور جهانی یک «برکهٔ نور» افزودنی روی زمین |
| آب فقط تصویر بود؛ نمی‌شد شنا کرد | «محافظ اسپاون» هر بازیکن زیر سطح آب را به قله پرت می‌کرد و هیچ شنا/شناوری نبود | محافظ فقط وقتی بازیکن ۶ متر زیر زمین باشد دخالت می‌کند؛ ماژول v70 روی `player.update` سوار می‌شود: شناوری، پرش = بالا، خم = شیرجه، بی‌حرکتی = فرورفتن، تینت زیر آب، خاموش شدن ماشین در آب، و صدای موج با WebAudio |

تأیید: پس از روشن کردن آتش تعداد نورهای صحنه ۳ می‌ماند (DirectionalLight/Hemisphere/Ambient)
و `fires=1`؛ `__weSwim.patched()===true` و هیچ خطای JS در بارگذاری نیست.
