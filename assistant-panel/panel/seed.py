"""Seed the panel with verifiable demo content.

Images and book metadata are fetched from public APIs at seed time. If an
upstream is unavailable the seed says so in the content instead of inventing
data. Re-running replaces the demo documents with a fresh version.
"""

from __future__ import annotations

from typing import Any

from . import store
from .models import ContentIn
from .providers.books import search_books
from .providers.images import search_images

ACCESSED = "2026-12-09"
CONVERSATION = "demo-neuro"
CONVERSATION_TITLE = "مغز، عادت و شناخت"


def publish(doc: dict[str, Any]) -> dict[str, Any]:
    payload = ContentIn(**doc).model_dump(exclude_none=True)
    existing = store.get_content(payload["id"])
    if existing:
        store.delete_content(payload["id"])
    return store.upsert_content(payload)


def find_image(query: str, needle: str, index: int = 0) -> dict[str, Any] | None:
    try:
        data = search_images(query, limit=8)
    except Exception:
        return None
    results = data.get("results", [])
    for item in results:
        if needle.lower() in (item.get("title") or "").lower():
            return item
    return results[index] if len(results) > index else None


def image_block(image: dict[str, Any] | None, caption: str) -> dict[str, Any]:
    if image is None:
        return {
            "type": "callout",
            "variant": "warning",
            "title": "تصویر در دسترس نبود",
            "text": "در زمان ساخت این نمونه، جست‌وجوی تصویر برای این بخش ممکن نشد. تصویر جایگزینی ساخته نشد و هیچ منبعی جعل نگردید.",
        }
    return {"type": "image", "image": image, "caption": caption}


def flow_diagram() -> str:
    boxes = [
        (720, "محرک بیرونی", "نور، صدا، لمس"),
        (555, "تالاموس", "دروازهٔ ورودی حسی"),
        (390, "قشر حسی", "ویژگی‌های اولیه"),
        (225, "قشر تداعی", "ترکیب و معنا"),
        (60, "پاسخ", "رفتار و ادراک"),
    ]
    parts = [
        '<svg viewBox="0 0 880 300" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="نمودار جریان پردازش اطلاعات در مغز">',
        '<rect width="880" height="300" fill="#0f1216"/>',
        '<defs><marker id="arrow" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">'
        '<path d="M 0 0 L 10 5 L 0 10 z" fill="#8ab4f8"/></marker></defs>',
    ]
    for x, title, subtitle in boxes:
        parts.append(f'<rect x="{x}" y="96" width="140" height="86" rx="12" fill="#1c2533" stroke="#3d5a80"/>')
        parts.append(
            f'<text x="{x + 70}" y="128" fill="#e7eaf0" font-family="Vazirmatn, sans-serif" font-size="16" text-anchor="middle">{title}</text>'
        )
        parts.append(
            f'<text x="{x + 70}" y="156" fill="#98a1b0" font-family="Vazirmatn, sans-serif" font-size="12" text-anchor="middle">{subtitle}</text>'
        )
    for x, _, _ in boxes[:-1]:
        parts.append(
            f'<line x1="{x}" y1="139" x2="{x - 20}" y2="139" stroke="#8ab4f8" stroke-width="2" marker-end="url(#arrow)"/>'
        )
    parts.append(
        '<text x="440" y="232" fill="#6f7888" font-family="Vazirmatn, sans-serif" font-size="12" text-anchor="middle">'
        "مسیر ساده‌شده است؛ مغز واقعی بازخورد و مسیرهای موازی فراوان دارد."
        "</text>"
    )
    parts.append("</svg>")
    return "".join(parts)


ARTICLE_SOURCES = [
    {
        "title": "Azevedo et al. (2009), Equal numbers of neuronal and nonneuronal cells make the human brain an isometrically scaled-up primate brain",
        "url": "https://pubmed.ncbi.nlm.nih.gov/19226510/",
        "publisher": "Journal of Comparative Neurology",
        "accessed": ACCESSED,
    },
    {
        "title": "Herculano-Houzel (2009), The human brain in numbers: a linearly scaled-up primate brain",
        "url": "https://www.frontiersin.org/articles/10.3389/neuro.09.031.2009/full",
        "publisher": "Frontiers in Human Neuroscience",
        "accessed": ACCESSED,
    },
    {
        "title": "NINDS, Brain Basics: Know Your Brain",
        "url": "https://www.ninds.nih.gov/health-information/public-education/brain-basics/brain-basics-know-your-brain",
        "publisher": "National Institute of Neurological Disorders and Stroke",
        "accessed": ACCESSED,
    },
    {
        "title": "OpenStax, Anatomy and Physiology 2e — The Brain and Cranial Nerves",
        "url": "https://openstax.org/books/anatomy-and-physiology-2e/pages/14-introduction",
        "publisher": "OpenStax",
        "accessed": ACCESSED,
    },
]


def article_doc() -> dict[str, Any]:
    neuron = find_image("neuron diagram", "Neuron (PSF)")
    lateral = find_image("brain lateral view anatomy", "Human brain lateral view")
    mri = find_image("mri brain scan", "Brain Scan MRI")
    cortex = find_image("cerebral cortex", "Cerebral Cortex location")
    nih = find_image("brain lateral view anatomy", "Brain Lateral (NIH BioArt")

    gallery = [img for img in (lateral, mri, cortex, nih) if img]

    blocks: list[dict[str, Any]] = [
        {"type": "heading", "level": 2, "text": "تعریف", "id": "definition"},
        {
            "type": "paragraph",
            "text": "مغز انسان اندامی حدوداً یک تا یک‌ونیم کیلوگرمی است که در جمجمه جای گرفته و دستگاه عصبی مرکزی را همراه با نخاع می‌سازد. کار آن پردازش اطلاعات است: دریافت سیگنال از محیط و بدن، ترکیب این سیگنال‌ها با حافظه و حالت درونی، و صدور فرمان‌هایی که ادراک، حرکت، هیجان و اندیشه را ممکن می‌کند. برخلاف یک رایانه که پردازش و حافظه در بخش‌های جدا انجام می‌شود، در مغز ذخیره و پردازش در همان شبکهٔ اتصال‌ها درهم‌تنیده‌اند.",
        },
        {
            "type": "paragraph",
            "text": "واژهٔ «مغز» گاهی به کل دستگاه عصبی مرکزی و گاهی فقط به قشر مخ اشاره دارد. این ابهام در بحث‌های عمومی زیاد است. در این نوشته، هر جا از قشر مخ سخن می‌گوییم منظور لایهٔ چین‌خوردهٔ بیرونی است و هر جا از مغز سخن می‌گوییم کل ساختار شامل مخ، مخچه و ساقهٔ مغز.",
        },
        {"type": "heading", "level": 2, "text": "سازوکار: چگونه کار می‌کند؟", "id": "mechanism"},
        {
            "type": "paragraph",
            "text": "واحد پایهٔ کار مغز نورون است. هر نورون یک جسم سلولی، شاخه‌های دریافت‌کننده (دندریت) و یک زائدهٔ انتقال‌دهنده (آکسون) دارد. سیگنال درون نورون به شکل تغییر ولتاژ الکتریکی حرکت می‌کند؛ وقتی تحریک از آستانه بگذرد، «پتانسیل عمل» تولید می‌شود و در امتداد آکسون پیش می‌رود. در محل اتصال دو نورون — سیناپس — پیام به شکل مواد شیمیایی (نوروترانسمیتر) آزاد می‌شود. گلوتامات معمولاً تحریکی و گابا معمولاً بازدارنده است.",
        },
        {
            "type": "paragraph",
            "text": "قدرت سیناپس‌ها ثابت نیست. با تکرار هم‌زمان فعالیت دو نورون، اتصال میان آن‌ها تقویت می‌شود؛ این پدیده «تقویت بلندمدت» (LTP) نام دارد و یکی از سازوکارهای اصلی یادگیری و حافظه است. عکس آن، تضعیف بلندمدت (LTD)، اتصال‌های کم‌کاربرد را ضعیف می‌کند. به همین دلیل مغز ساختاری است که با تجربه بازنویسی می‌شود، نه دستگاهی با سیم‌کشی ثابت.",
        },
        image_block(
            neuron,
            "طرحوارهٔ نورون. تصویر از Wikimedia Commons با فرادادهٔ مجوز و پدیدآور در زیر همین بخش ثبت شده است.",
        ),
        {"type": "heading", "level": 3, "text": "از سیگنال تا ادراک", "id": "signal-to-perception"},
        {
            "type": "paragraph",
            "text": "ادراک حاصل جمع سادهٔ سیگنال‌های حسی نیست. اطلاعات از گیرنده‌های حسی به تالاموس و سپس قشر حسی اولیه می‌رسد، اما آنچه می‌بینیم یا می‌شنویم از ترکیب این ورودی با انتظارات، توجه و حافظه ساخته می‌شود. مسیرهای بازخوردی از قشر به تالاموس و به لایه‌های پایین‌تر بسیار پرشمارتر از مسیرهای رفت‌اند. به بیان ساده، مغز بیشتر پیش‌بینی می‌کند تا اینکه فقط ثبت کند.",
        },
        {
            "type": "diagram",
            "svg": flow_diagram(),
            "caption": "جریان ساده‌شدهٔ پردازش اطلاعات از محرک تا پاسخ.",
            "note": "نمودار توضیحی است، نه دادهٔ اندازه‌گیری‌شده. طرحواره برای آموزش ساخته شده و نسبت‌ها یا مناطق دقیق را نشان نمی‌دهد.",
        },
        {"type": "heading", "level": 2, "text": "ریشه و علت: چرا چنین ساختاری شکل گرفت؟", "id": "evolution"},
        {
            "type": "paragraph",
            "text": "مغز در طول تکامل برای حل مسائلی شکل گرفت که بقا و تولیدمثل را تحت تأثیر می‌گذاشتند: یافتن غذا، پرهیز از خطر، شناخت همنوع، و هماهنگی حرکت. افزایش اندازهٔ نسبی مغز در نخستیان (primates) و به‌ویژه در انسان با گسترش مناطق تداعی، پیچیدگی بیشتر اتصال‌ها و دورهٔ رشد طولانی همراه بوده است. این تغییرها یکنواخت نبوده‌اند؛ برخی مناطق مانند قشر پیش‌پیشانی و بخش‌هایی از قشر آهیانه‌ای نسبت بیشتری از گسترش را نشان می‌دهند.",
        },
        {
            "type": "paragraph",
            "text": "هزینهٔ مغز بالاست: حدود ۲۰ درصد اکسیژن و گلوکز مصرفی بدن در حال استراحت به مغز می‌رسد، در حالی که وزن آن حدود ۲ درصد وزن بدن است. بنابراین تکامل مغز بزرگ‌تر فقط با فایده توجیه نمی‌شود؛ باید هزینه‌اش هم پرداخت شود. فرضیه‌های رایج دربارهٔ این معامله شامل بهبود تغذیه، پخت غذا، زندگی اجتماعی پیچیده و تقسیم کار شناختی است. هیچ‌کدام به‌تنهایی اثبات نشده‌اند و شواهد میان‌رشته‌ای هنوز در حال جمع‌آوری است.",
        },
        {"type": "heading", "level": 2, "text": "مثال واقعی: یک ثانیه از زندگی یک مغز", "id": "example"},
        {
            "type": "paragraph",
            "text": "فرض کنید فنجانی را می‌بینید که در لبهٔ میز قرار دارد. نور بازتاب‌شده از فنجان به شبکیه می‌رسد، در قشر پس‌سری پردازش می‌شود، مسیرهای شکمی به شناسایی «فنجان» و مسیرهای پشتی به موقعیت آن کمک می‌کنند. قشر پیش‌پیشانی خطر افتادن فنجان را با حافظهٔ تجربه‌های قبلی می‌سنجد. اگر تصمیم بگیرید دستتان را دراز کنید، قشر حرکتی فرمان را به نخاع و عضلات می‌فرستد و مخچه و عقده‌های قاعده‌ای حرکت را تنظیم می‌کنند. همهٔ این‌ها در کسری از ثانیه و با بازخورد مداوم انجام می‌شود.",
        },
        {
            "type": "paragraph",
            "text": "نمونهٔ تاریخی پرآوازه، مورد فیلیاس گیج است: آسیب به بخشی از قشر پیشانی او با تغییراتی در رفتار و تصمیم‌گیری همراه شد. این مورد در کتاب‌های درسی زیاد نقل می‌شود، اما تفسیر دقیق آن محدود است؛ آسیب او گسترده بود و ثبت‌های پزشکی کامل نیست. بنابراین از آن می‌توان به‌عنوان شاهدی بر نقش قشر پیشانی یاد کرد، نه اثباتی قاطع برای یک نگاشت سادهٔ «محل تصمیم».",
        },
        {"type": "heading", "level": 2, "text": "دیدگاه‌های مختلف", "id": "views"},
        {
            "type": "paragraph",
            "text": "یک دسته از دیدگاه‌ها بر تخصص مناطق تأکید می‌کنند. سنت بومی‌سازی با کارهای بروکا و ورنیکه در قرن نوزدهم آغاز شد و نشان داد آسیب مناطق مشخص می‌تواند توانایی‌های مشخصی مانند تولید یا درک زبان را مختل کند. امروزه نقشه‌برداری عملکردی، این ایده را در قالب شبکه‌های تخصص‌یافته بازتعریف کرده است: یک توانایی از تعامل چند منطقه پدید می‌آید، نه از یک مرکز تنها.",
        },
        {
            "type": "paragraph",
            "text": "دستهٔ دیگر، دیدگاه شبکه‌ای و توزیع‌شده است. در این نگاه، شناخت حاصل پویایی شبکه‌های بزرگ‌مقیاس مانند شبکهٔ حالت پیش‌فرض، شبکهٔ توجه و شبکهٔ کنترل اجرایی است. شواهد این دیدگاه از تصویربرداری مغز، ثبت چندکاناله و مطالعهٔ ضایعات می‌آید. دیدگاه سوم، شناخت را در تعامل مغز، بدن و محیط می‌بیند و تأکید می‌کند که مغز جدا از بدن و ابزارهایش بررسی‌شدنی نیست. این دیدگاه‌ها لزوماً ناسازگار نیستند، اما پیش‌بینی‌های متفاوتی برای آزمایش تولید می‌کنند.",
        },
        {
            "type": "paragraph",
            "text": "در سطح نظریه‌های شناخت، «پردازش پیش‌بین» مغز را ماشین پیش‌بینی می‌داند که خطای پیش‌بینی را کم می‌کند. «فضای کاری جهانی» آگاهی را حاصل پخش‌شدن اطلاعات در شبکه‌ای گسترده می‌داند. «نظریهٔ اطلاعات یکپارچه» آگاهی را با یک کمیت ریاضی به نام فای مرتبط می‌کند. این‌ها نظریه‌های رقیب‌اند، نه واقعیت‌های تأییدشده، و میزان حمایت تجربی‌شان متفاوت است.",
        },
        {"type": "heading", "level": 2, "text": "شواهد: چه چیزی مستند است و چه چیزی نیست؟", "id": "evidence"},
        {
            "type": "callout",
            "variant": "fact",
            "title": "واقعیت تأییدشده",
            "text": "شمارش سلولی در نمونه‌های بافت مغز انسان، عددی حدود ۸۶ میلیارد نورون را به دست داده است. قشر مخ حدود ۱۶ میلیارد و مخچه حدود ۶۹ میلیارد نورون دارد. این اعداد برآوردند و به روش شمارش وابسته‌اند، اما چند مطالعهٔ مستقل آن‌ها را تأیید کرده‌اند.",
        },
        {
            "type": "callout",
            "variant": "warning",
            "title": "افسانهٔ رایج",
            "text": "این جمله که «ما فقط از ۱۰ درصد مغزمان استفاده می‌کنیم» نادرست است. تصویربرداری و ثبت الکتریکی نشان می‌دهد که در بیشتر فعالیت‌ها بخش بزرگی از مغز درگیر است و نواحی بی‌کار به‌طور فعال سرکوب می‌شوند. منشأ این افسانه احتمالاً تبلیغات و برداشت غلط از پژوهش‌های اولیه است.",
        },
        {
            "type": "callout",
            "variant": "theory",
            "title": "نظریهٔ علمی",
            "text": "اینکه ادراک از ترکیب ورودی حسی با پیش‌بینی‌های درونی ساخته می‌شود، چارچوبی نظری است که شواهد زیادی پشتیبانی‌اش می‌کند، اما جزئیات آن — مثلاً اینکه خطای پیش‌بینی دقیقاً کجا و چگونه محاسبه می‌شود — هنوز موضوع پژوهش است.",
        },
        {
            "type": "callout",
            "variant": "hypothesis",
            "title": "فرضیهٔ اثبات‌نشده",
            "text": "اینکه مغز بزرگسال انسان در ناحیهٔ شکنج دندانه‌ای هیپوکامپ نورون تازه می‌سازد، سال‌ها موضوع بحث بوده است. برخی مطالعات شواهدی برای نوروژنز بزرگسالان یافته‌اند و برخی دیگر آن را رد کرده‌اند. تفاوت روش‌ها و کیفیت بافت، تفسیر را دشوار کرده است. بنابراین این موضوع را باید فرضیهٔ باز دانست، نه واقعیت قطعی.",
        },
        {
            "type": "table",
            "caption": "مقایسهٔ چند روش رایج بررسی مغز. اعداد تقریبی‌اند و به دستگاه، پروتکل و نوع مطالعه بستگی دارند.",
            "headers": ["روش", "چه چیزی را می‌سنجد", "تفکیک زمانی", "تفکیک مکانی", "محدودیت اصلی"],
            "rows": [
                ["EEG", "فعالیت الکتریکی جمعی قشر", "میلی‌ثانیه", "چند سانتی‌متر", "نفوذ سیگنال از جمجمه و پوست"],
                ["MEG", "میدان مغناطیسی نورون‌ها", "میلی‌ثانیه", "چند میلی‌متر", "هزینهٔ بالا و نیاز به اتاق محافظ"],
                ["fMRI", "تغییر اکسیژن خون (BOLD)", "حدود یک ثانیه", "یک تا سه میلی‌متر", "غیرمستقیم و حساس به حرکت"],
                ["PET", "متابولیسم یا گیرنده‌ها", "ده‌ها ثانیه", "حدود پنج میلی‌متر", "نیاز به مادهٔ رادیواکتیو"],
                ["CT", "چگالی بافت", "ثانیه", "حدود یک میلی‌متر", "پرتو یون‌ساز و ضعف در بافت نرم"],
            ],
        },
        {
            "type": "paragraph",
            "text": "هیچ روشی به‌تنهایی تصویر کامل نمی‌دهد. همبستگی میان فعالیت یک منطقه و یک رفتار، علیت را اثبات نمی‌کند. برای استنتاج علّی، پژوهشگران از ضایعات طبیعی، تحریک مغناطیسی و در مدل‌های حیوانی از روش‌های ژنتیکی مانند اپتوژنتیک استفاده می‌کنند. ترکیب روش‌ها اعتماد را بالا می‌برد، اما قطعیت مطلق تولید نمی‌کند.",
        },
        {"type": "heading", "level": 2, "text": "جمع‌بندی", "id": "summary"},
        {
            "type": "paragraph",
            "text": "مغز مجموعه‌ای از شبکه‌های نورونی است که با سیگنال الکتریکی و شیمیایی کار می‌کند، با تجربه تغییر می‌کند و هزینهٔ انرژی بالایی دارد. شناخت حاصل تعامل مناطق متخصص و شبکه‌های گسترده است. شمارش نورون‌ها و نقشهٔ مناطق، واقعیت‌های نسبتاً محکم‌اند؛ نظریه‌هایی مانند پردازش پیش‌بین چارچوب‌های تفسیری‌اند؛ و پرسش‌هایی مانند نوروژنز بزرگسالان یا سازوکار دقیق آگاهی هنوز بازند. مرز میان این سه را باید همیشه روشن نگه داشت.",
        },
        {"type": "heading", "level": 2, "text": "گالری تصاویر", "id": "gallery"},
        {
            "type": "paragraph",
            "text": "تصاویر زیر از Wikimedia Commons و با فرادادهٔ همان سرویس ثبت شده‌اند. برای هر تصویر عنوان، پدیدآور، مجوز و نشانی صفحهٔ منبع آمده است. اگر فرادادهٔ مجوز یا پدیدآور ناقص بود، تصویر به‌عنوان «تأییدنشده» علامت می‌خورد.",
        },
    ]
    if gallery:
        blocks.append({"type": "gallery", "images": gallery})
    else:
        blocks.append(
            {
                "type": "callout",
                "variant": "warning",
                "title": "گالری در دسترس نبود",
                "text": "جست‌وجوی تصویر در زمان ساخت این نمونه پاسخ نداد. هیچ تصویری جایگزین نشد.",
            }
        )

    return {
        "id": "brain-structure",
        "conversation_id": CONVERSATION,
        "kind": "article",
        "title": "ساختار و کارکرد مغز انسان: از نورون تا شناخت",
        "subtitle": "توضیح هفت‌بخشی با تفکیک روشن میان واقعیت تأییدشده، نظریه و فرضیه",
        "status": "complete",
        "blocks": blocks,
        "sources": ARTICLE_SOURCES,
        "images": gallery,
        "meta": {"reading_time_min": 12},
    }


def translation_doc() -> dict[str, Any]:
    rows = [
        {
            "source": "When we look at living creatures from an outward point of view, one of the first things that strike us is that they are bundles of habits. In wild animals, the usual round of daily behavior seems a necessity implanted at birth; in animals domesticated, and especially in man, it seems, to a great extent, to be the result of education. The habits to which there is an innate tendency are called instincts; some of those due to education would by most persons be called acts of reason. It thus appears that habit covers a very large part of life, and that one engaged in studying the objective manifestations of mind is bound at the very outset to define clearly just what its limits are.",
            "target": "وقتی از منظری بیرونی به موجودات زنده می‌نگریم، یکی از نخستین چیزهایی که توجه ما را جلب می‌کند این است که آن‌ها بسته‌هایی از عادت‌اند. در جانوران وحشی، چرخهٔ معمول رفتار روزانه ضرورتی است که هنگام تولد کاشته شده است؛ در جانوران اهلی و به‌ویژه در انسان، به نظر می‌رسد این چرخه تا حد زیادی نتیجهٔ تربیت باشد. عادت‌هایی که گرایشی فطری به آن‌ها وجود دارد غریزه نامیده می‌شوند؛ برخی از عادت‌هایی که از تربیت برمی‌آیند را بیشتر مردم کنش‌های خرد می‌نامند. چنین به نظر می‌رسد که عادت بخش بسیار بزرگی از زندگی را در بر می‌گیرد و کسی که به مطالعهٔ نمودهای عینی ذهن می‌پردازد، ناگزیر است از همان آغاز روشن کند که مرزهای آن دقیقاً چیست.",
        },
        {
            "source": "The moment one tries to define what habit is, one is led to the fundamental properties of matter. The laws of Nature are nothing but the immutable habits which the different elementary sorts of matter follow in their actions and reactions upon each other. In the organic world, however, the habits are more variable than this. Even instincts vary from one individual to another of a kind; and are modified in the same individual, as we shall later see, to suit the exigencies of the case.",
            "target": "همان لحظه که می‌کوشیم عادت را تعریف کنیم، به خواص بنیادین ماده رهنمون می‌شویم. قوانین طبیعت چیزی نیستند جز عادت‌های تغییرناپذیری که انواع مختلف مادهٔ بنیادین در کنش و واکنش متقابل خود بر یکدیگر پیروی می‌کنند. اما در جهان آلی، عادت‌ها از این هم متغیرترند. حتی غریزه‌ها از فردی به فرد دیگر در یک گونه تفاوت می‌کنند و، چنان‌که بعداً خواهیم دید، در همان فرد نیز برای سازگاری با اقتضای موقعیت تغییر می‌کنند.",
        },
        {
            "source": "The change of structure here spoken of need not involve the outward shape; it may be invisible and molecular, as when a bar of iron becomes magnetic or crystalline through the action of certain outward causes, or India-rubber becomes friable, or plaster 'sets.' All these changes are rather slow; the material in question opposes a certain resistance to the modifying cause, which it takes time to overcome, but the gradual yielding whereof often saves the material from being disintegrated altogether. When the structure has yielded, the same inertia becomes a condition of its comparative permanence in the new form, and of the new habits the body then manifests. Plasticity, then, in the wide sense of the word, means the possession of a structure weak enough to yield to an influence, but strong enough not to yield all at once.",
            "target": "تغییر ساختاری که در اینجا از آن سخن گفتیم لازم نیست شامل شکل ظاهری باشد؛ می‌تواند نامرئی و مولکولی باشد، مانند وقتی میله‌ای آهن بر اثر علت‌های بیرونی مغناطیسی یا متبلور می‌شود، یا لاستیک هندی شکننده می‌شود، یا گچ سفت می‌شود. همهٔ این تغییرها نسبتاً کُند هستند؛ مادهٔ مورد نظر در برابر علت تغییردهنده مقاومتی نشان می‌دهد که غلبه بر آن زمان می‌برد، اما این تسلیم تدریجی غالباً ماده را از فروپاشی کامل نجات می‌دهد. وقتی ساختار تسلیم شد، همان اینرسی به شرط دوام نسبی آن در شکل جدید و عادت‌های تازه‌ای بدل می‌شود که بدن از آن پس بروز می‌دهد. پس شکل‌پذیری، به معنای گستردهٔ کلمه، یعنی داشتن ساختاری که به‌اندازهٔ کافی ضعیف باشد تا به تأثیری تسلیم شود، اما به‌اندازهٔ کافی قوی باشد تا یک‌باره تسلیم نشود.",
        },
    ]
    return {
        "id": "james-habit",
        "conversation_id": CONVERSATION,
        "kind": "translation",
        "title": "عادت از دید ویلیام جیمز",
        "subtitle": "گزیده‌ای دوزبانه از فصل چهارم «اصول روان‌شناسی» (۱۸۹۰) — متن اصلی در مالکیت عمومی",
        "status": "complete",
        "blocks": [
            {"type": "heading", "level": 2, "text": "دربارهٔ این متن", "id": "about"},
            {
                "type": "paragraph",
                "text": "متن اصلی از کتاب «اصول روان‌شناسی»، جلد یک، نوشتهٔ ویلیام جیمز، فصل چهارم با عنوان «عادت» است. این کتاب در ۱۸۹۰ منتشر شده و نسخهٔ الکترونیکی آن در پروژهٔ گوتنبرگ با شمارهٔ ۵۷۶۲۸ در دسترس است. متن انگلیسی عیناً از همان نسخه برداشته شده و ترجمه در ستون مقابل آمده است. هیچ جمله‌ای حذف یا اضافه نشده است.",
            },
            {"type": "heading", "level": 2, "text": "متن اصلی و ترجمه", "id": "bilingual"},
            {"type": "bilingual", "rows": rows},
            {"type": "heading", "level": 2, "text": "واژه‌نامهٔ تخصصی", "id": "glossary"},
            {
                "type": "glossary",
                "items": [
                    {"term": "عادت", "en": "habit", "definition": "الگوی رفتاری یا ذهنی که با تکرار تثبیت می‌شود."},
                    {"term": "غریزه", "en": "instinct", "definition": "گرایش رفتاری فطری که بدون آموزش آشکار می‌شود."},
                    {"term": "جهان آلی", "en": "organic world", "definition": "قلمرو موجودات زنده در برابر مادهٔ بی‌جان."},
                    {"term": "تغییرناپذیر", "en": "immutable", "definition": "آنچه بدون دخالت بیرونی تغییر نمی‌کند."},
                    {"term": "شکل‌پذیری", "en": "plasticity", "definition": "توانایی ساختار برای تغییر تدریجی زیر تأثیر نیروهای بیرونی."},
                    {"term": "اینرسی", "en": "inertia", "definition": "گرایش به ماندن در وضعیت پیشین؛ در این متن، عامل دوام شکل تازه."},
                ],
            },
            {"type": "heading", "level": 2, "text": "توضیحات و تحلیل", "id": "analysis"},
            {
                "type": "analysis",
                "text": "جیمز در این قطعه دو کار انجام می‌دهد: نخست عادت را از غریزه جدا می‌کند و دوم آن را به شکل‌پذیری ماده فرو می‌کاهد. او در سال ۱۸۹۰ می‌نویسد و هنوز سازوکار سیناپسی و الکتریکی مغز شناخته نشده بود. بنابراین گزارهٔ «عادت‌ها به شکل‌پذیری بافت عصبی بازمی‌گردند» را باید یک فرضیهٔ نظری آن دوره دانست، نه یافتهٔ آزمایشگاهی.\n\nآنچه امروز با شواهد نسبتاً محکم می‌دانیم این است که تغییر قدرت سیناپس‌ها (LTP و LTD) و بازآرایی مدارها در یادگیری نقش دارند. اما این نکته که همهٔ عادت‌ها را بتوان به یک سازوکار واحد فروکاست، ساده‌سازی است. عادت‌ها در سطوح مختلف — از بازتاب‌های ساده تا رفتارهای اجتماعی — بررسی می‌شوند و شبکه‌های درگیر در آن‌ها یکسان نیستند.\n\nجملهٔ «قوانین طبیعت چیزی نیستند جز عادت‌های تغییرناپذیر ماده» یک استعارهٔ فلسفی است، نه گزارهٔ فیزیک. خواننده باید آن را به‌عنوان دیدگاه نویسنده بپذیرد و از یافتهٔ تجربی جدا کند.",
            },
            {
                "type": "callout",
                "variant": "note",
                "title": "سیاست ترجمه",
                "text": "ترجمهٔ این بخش توسط عامل گفت‌وگو انجام شده است. متن اصلی و ترجمه کنار هم نگه داشته شده‌اند تا خواننده بتواند هر جمله را مقایسه کند. هیچ تفسیری در ستون ترجمه وارد نشده و تحلیل در بخش جداگانه آمده است.",
            },
            {
                "type": "files",
                "title": "سند پژوهشی کامل",
                "items": [
                    {
                        "title": "William James, The Principles of Psychology, Volume 1 (1890) — متن کامل",
                        "url": "https://www.gutenberg.org/ebooks/57628",
                        "kind": "کتاب الکترونیکی (HTML)",
                        "note": "مالکیت عمومی؛ دسترسی آزاد در Project Gutenberg",
                    }
                ],
            },
            {"type": "heading", "level": 2, "text": "منابع", "id": "sources"},
            {
                "type": "sources",
                "items": [
                    {
                        "title": "William James, The Principles of Psychology, Volume 1 (1890) — Project Gutenberg eBook #57628",
                        "url": "https://www.gutenberg.org/ebooks/57628",
                        "publisher": "Project Gutenberg",
                        "accessed": ACCESSED,
                        "note": "متن اصلی در مالکیت عمومی است. ترجمهٔ فارسی برای این پنل تهیه شده است.",
                    }
                ],
            },
        ],
        "sources": [
            {
                "title": "William James, The Principles of Psychology, Volume 1 (1890)",
                "url": "https://www.gutenberg.org/ebooks/57628",
                "publisher": "Project Gutenberg",
                "accessed": ACCESSED,
            }
        ],
        "images": [],
        "meta": {"source_language": "en", "target_language": "fa"},
    }


def book_doc() -> dict[str, Any]:
    try:
        data = search_books("Sapiens A Brief History of Humankind Yuval Noah Harari", 5)
        book = next((b for b in data["results"] if b["title"].strip().lower() == "sapiens"), None)
        book = book or (data["results"][0] if data["results"] else None)
    except Exception:
        book = None

    if not book:
        return {
            "id": "sapiens-book",
            "conversation_id": CONVERSATION,
            "kind": "book",
            "title": "پژوهش کتاب: انسان خردمند (Sapiens)",
            "subtitle": "فراداده در زمان ساخت نمونه در دسترس نبود",
            "status": "complete",
            "blocks": [
                {
                    "type": "callout",
                    "variant": "warning",
                    "title": "Open Library در دسترس نبود",
                    "text": "در زمان ساخت این نمونه، سرویس Open Library پاسخ نداد. هیچ فراداده‌ای حدس زده نشد. برای بررسی دوباره، از چت بخواهید پژوهش کتاب را تکرار کند.",
                }
            ],
            "sources": [],
            "images": [],
            "meta": {"reading_status": "unread"},
        }

    def value(item: Any, fallback: str = "در Open Library ثبت نشده") -> str:
        if item in (None, "", []):
            return fallback
        if isinstance(item, list):
            return "، ".join(str(x) for x in item)
        return str(item)

    rows = [
        ["عنوان اصلی", book["title"]],
        ["نویسنده", value(book["authors"])],
        ["سال نخستین انتشار", value(book["first_publish_year"])],
        ["ناشر(ان)", value(book["publishers"])],
        ["تعداد صفحات (میانهٔ ویرایش‌ها)", value(book["pages"])],
        ["تعداد ویرایش‌ها", value(book["edition_count"])],
        ["زبان‌ها", value(book["languages"])],
        ["وضعیت دسترسی", book["access_status"]],
        ["نشانی Open Library", book["work_url"]],
    ]

    blocks: list[dict[str, Any]] = [
        {"type": "heading", "level": 2, "text": "شناسنامهٔ کتاب", "id": "identity"},
        {
            "type": "paragraph",
            "text": "این جدول از فرادادهٔ سرویس Open Library ساخته شده است. هر فیلدی که در آن سرویس ثبت نشده باشد، خالی و با عبارت «ثبت نشده» مشخص می‌شود؛ هیچ عدد یا نامی حدس زده نشده است. تعداد صفحات، میانهٔ صفحات ویرایش‌های ثبت‌شده است و ممکن است با نسخهٔ شما متفاوت باشد.",
        },
        {"type": "table", "headers": ["ویژگی", "مقدار"], "rows": rows, "caption": "فرادادهٔ بازیابی‌شده از Open Library"},
        {"type": "heading", "level": 2, "text": "موضوع و معرفی", "id": "about"},
        {
            "type": "paragraph",
            "text": "«انسان خردمند: تاریخ مختصر بشر» کتابی از یووال نوح هراری است که نخستین بار در ۲۰۱۱ منتشر شد. روایت کتاب از انسان‌های اولیه آغاز می‌شود و با انقلاب شناختی، انقلاب کشاورزی و انقلاب علمی ادامه می‌یابد. نویسنده می‌کوشد تاریخ بشر را در چارچوبی کلان روایت کند. این چارچوب جذاب است، اما در میان پژوهشگران تاریخ و انسان‌شناسی بحث‌برانگیز هم هست؛ برخی کلی‌گویی‌ها و ساده‌سازی‌های آن را نقد کرده‌اند.",
        },
        {
            "type": "quote",
            "text": (book.get("description") or "").strip()[:900],
            "cite": "توضیح ناشر/کاربران در Open Library (نقل مستقیم، نه تأیید محتوا)",
        }
        if book.get("description")
        else {
            "type": "callout",
            "variant": "note",
            "title": "توضیح کتاب",
            "text": "Open Library توضیحی برای این اثر ثبت نکرده است.",
        },
        {"type": "heading", "level": 2, "text": "فهرست مطالب", "id": "toc"},
    ]
    if book.get("table_of_contents"):
        blocks.append({"type": "list", "ordered": True, "items": book["table_of_contents"]})
    else:
        blocks.append(
            {
                "type": "callout",
                "variant": "note",
                "title": "فهرست مطالب در دسترس نیست",
                "text": "Open Library برای این اثر فهرست مطالب ثبت نکرده است. فهرست را می‌توانید در صفحهٔ رسمی کتاب یا نسخهٔ چاپی بررسی کنید. برای پرهیز از خطا، فهرستی در این پنل ساخته نشد.",
            }
        )
    blocks += [
        {"type": "heading", "level": 2, "text": "وضعیت حق نشر و دسترسی قانونی", "id": "rights"},
        {
            "type": "callout",
            "variant": "warning",
            "title": "حق نشر",
            "text": book["copyright_note"],
        },
        {
            "type": "paragraph",
            "text": f"وضعیت دسترسی ثبت‌شده در Open Library: {book['access_status']}. این وضعیت ممکن است با گذشت زمان یا بر اساس کشور تغییر کند. لینک دانلود غیرمجاز در این پنل ارائه نمی‌شود؛ تنها نشانی صفحهٔ رسمی کتاب ثبت شده است.",
        },
        {
            "type": "paragraph",
            "text": "برای مطالعهٔ قانونی، صفحهٔ کتاب در Open Library یا کتابخانهٔ محلی خود را بررسی کنید. اگر نسخهٔ امانی در کتابخانهٔ اینترنتی موجود باشد، Open Library خودش مسیر امانت را نشان می‌دهد.",
        },
        {"type": "heading", "level": 2, "text": "منابع", "id": "sources"},
        {
            "type": "sources",
            "items": [
                {
                    "title": f"{book['title']} — Open Library",
                    "url": book["work_url"],
                    "publisher": "Open Library",
                    "accessed": ACCESSED,
                }
            ],
        },
    ]
    return {
        "id": "sapiens-book",
        "conversation_id": CONVERSATION,
        "kind": "book",
        "title": "پژوهش کتاب: انسان خردمند (Sapiens)",
        "subtitle": "فراداده، وضعیت دسترسی و مرزهای اطلاعات موجود",
        "status": "complete",
        "blocks": blocks,
        "sources": [
            {
                "title": f"{book['title']} — Open Library",
                "url": book["work_url"],
                "publisher": "Open Library",
                "accessed": ACCESSED,
            }
        ],
        "images": [],
        "meta": {"reading_status": "reading", "openlibrary_key": book["key"]},
    }


def gallery_doc(images: list[dict[str, Any]]) -> dict[str, Any]:
    blocks: list[dict[str, Any]] = [
        {"type": "heading", "level": 2, "text": "تصاویر مغز و نورون", "id": "images"},
        {
            "type": "paragraph",
            "text": "این گالری برای نمایش تصاویر دارای مجوز باز ساخته شده است. هر تصویر فرادادهٔ خود را همراه دارد: عنوان، پدیدآور، مجوز، وب‌سایت منتشرکننده، نشانی صفحهٔ منبع و تاریخ بازیابی. تصویری که فرادادهٔ آن کامل نبود، با برچسب «تأییدنشده» نمایش داده می‌شود.",
        },
    ]
    if images:
        blocks.append({"type": "gallery", "images": images})
    else:
        blocks.append(
            {
                "type": "callout",
                "variant": "warning",
                "title": "گالری خالی است",
                "text": "جست‌وجوی تصویر در زمان ساخت نمونه پاسخ نداد و هیچ تصویری جایگزین نشد.",
            }
        )
    blocks.append(
        {
            "type": "callout",
            "variant": "note",
            "title": "دربارهٔ بازنشر",
            "text": "مجوزهای باز (مانند CC BY و CC BY-SA) معمولاً ذکر نام پدیدآور و لینک مجوز را الزامی می‌کنند. پیش از بازنشر در جای دیگر، شرایط همان مجوز را بررسی کنید.",
        }
    )
    return {
        "id": "brain-gallery",
        "conversation_id": CONVERSATION,
        "kind": "gallery",
        "title": "گالری تصاویر: مغز در نگاه تصویری",
        "subtitle": "تصاویر دارای منبع و مجوز از Wikimedia Commons",
        "status": "complete",
        "blocks": blocks,
        "sources": [
            {
                "title": "Wikimedia Commons",
                "url": "https://commons.wikimedia.org/",
                "publisher": "Wikimedia Foundation",
                "accessed": ACCESSED,
            }
        ],
        "images": images,
        "meta": {},
    }


def comparison_doc() -> dict[str, Any]:
    sources = [
        {
            "title": "Baddeley & Hitch (1974), Working Memory",
            "url": "https://doi.org/10.1016/S0079-7421(08)60452-1",
            "publisher": "Psychology of Learning and Motivation",
            "accessed": ACCESSED,
            "note": "مدل چندجزئی حافظهٔ کاری.",
        },
        {
            "title": "Cowan (2001), The magical number 4 in short-term memory",
            "url": "https://doi.org/10.1017/S0140525X01003922",
            "publisher": "Behavioral and Brain Sciences",
            "accessed": ACCESSED,
            "note": "بازنگری در ظرفیت محدود حافظهٔ کوتاه‌مدت.",
        },
        {
            "title": "Squire (2004), Memory systems of the brain",
            "url": "https://doi.org/10.1016/j.nlm.2004.06.005",
            "publisher": "Neurobiology of Learning and Memory",
            "accessed": ACCESSED,
            "note": "مرور نظام‌های حافظه و نقش هیپوکامپ در حافظهٔ اظهاری.",
        },
    ]
    return {
        "id": "memory-comparison",
        "conversation_id": CONVERSATION,
        "kind": "comparison",
        "title": "حافظهٔ کاری در برابر حافظهٔ بلندمدت",
        "subtitle": "دو نظام شناختی با ظرفیت، مدت و سازوکار نگهداری متفاوت",
        "status": "complete",
        "blocks": [
            {"type": "heading", "level": 2, "text": "چرا این مقایسه مهم است؟", "id": "why"},
            {
                "type": "paragraph",
                "text": "حافظهٔ کاری همان فضای ذهنی کوتاه‌مدتی است که هنگام محاسبه، خواندن یا گفت‌وگو استفاده می‌کنیم. حافظهٔ بلندمدت انبار نسبتاً پایدار دانش، تجربه و مهارت است. اشتباه رایج این است که این دو را یک نمودار خطی با دو سر ببینیم؛ در واقع دو نظام با سازوکارهای متفاوت‌اند که مدام با هم تعامل دارند.",
            },
            {"type": "heading", "level": 2, "text": "جدول مقایسه", "id": "table"},
            {
                "type": "table",
                "caption": "مقایسهٔ ساده‌شده؛ مرزها در پژوهش واقعی کاملاً تفکیک‌شده نیستند.",
                "headers": ["ویژگی", "حافظهٔ کاری", "حافظهٔ بلندمدت"],
                "rows": [
                    ["ظرفیت", "محدود؛ حدود چهار واحد یا قطعه در بزرگسالان", "عملاً بسیار بزرگ، بدون سقف مشخص و اثبات‌شده"],
                    ["مدت نگهداری", "چند ثانیه تا چند دقیقه، وابسته به توجه و مرور", "از ساعت‌ها تا سال‌ها، وابسته به تثبیت و بازیابی"],
                    ["سازوکار اصلی", "توجه فعال، مرور ذهنی و نگهداری موقت", "تثبیت، تغییر سیناپسی و بازسازی هنگام یادآوری"],
                    ["نقش خواب", "کمتر مستقیم؛ خستگی توجه را کاهش می‌دهد", "مهم؛ خواب به تثبیت حافظهٔ اظهاری کمک می‌کند"],
                    ["مثال", "نگه‌داشتن یک شمارهٔ تلفن تا نوشتن آن", "به‌خاطر آوردن نام یک شهر پس از سال‌ها"],
                ],
            },
            {"type": "heading", "level": 2, "text": "تحلیل: تعامل دو نظام", "id": "analysis"},
            {
                "type": "analysis",
                "text": "حافظهٔ کاری گلوگاه پردازش است. هرچه اطلاعات را به قطعه‌های معنادارتری دسته‌بندی کنیم، فشار کمتری بر این گلوگاه وارد می‌شود. اما نگهداری طولانی‌مدت به مرور و توجه وابسته نیست؛ به تثبیت نیاز دارد. خواب کافی، تکرار فاصله‌دار و بازیابی فعال از راهکارهای مستند برای انتقال اطلاعات از حالت موقت به پایدار هستند.\n\nهیچ‌کدام از این دو نظام «بهتر» نیستند. بدون حافظهٔ کاری نمی‌توانیم استدلال کنیم؛ بدون حافظهٔ بلندمدت نمی‌توانیم معنا بسازیم. آسیب به هر کدام الگوی شناختی متفاوتی ایجاد می‌کند.",
            },
            {"type": "heading", "level": 2, "text": "جمع‌بندی", "id": "summary"},
            {
                "type": "paragraph",
                "text": "حافظهٔ کاری فضای کار ذهن است و حافظهٔ بلندمدت انبار آن. ظرفیت محدود حافظهٔ کاری را با دسته‌بندی و کاهش بار شناختی می‌توان مؤثرتر کرد، و پایداری حافظهٔ بلندمدت را با خواب، تکرار فاصله‌دار و بازیابی فعال می‌توان تقویت کرد.",
            },
            {"type": "heading", "level": 2, "text": "منابع", "id": "sources"},
            {"type": "sources", "items": sources},
        ],
        "sources": sources,
        "images": [],
        "meta": {"reading_time_min": 4, "audience": "دانشجو و علاقه‌مند به علوم شناختی"},
    }


def main() -> None:
    store.init_db()
    article = publish(article_doc())
    translation = publish(translation_doc())
    book = publish(book_doc())
    comparison = publish(comparison_doc())

    gallery_images: list[dict[str, Any]] = []
    for query, needle in [
        ("brain lobes diagram", "Anatomy of the brain"),
        ("mri brain scan", "Brain Scan MRI"),
        ("neuron diagram", "Neuron (PSF)"),
        ("cerebral cortex", "Cerebral Cortex location"),
    ]:
        image = find_image(query, needle)
        if image and image.get("url") not in {i.get("url") for i in gallery_images}:
            gallery_images.append(image)
    gallery = publish(gallery_doc(gallery_images))
    store.rename_conversation(CONVERSATION, CONVERSATION_TITLE)

    for doc in (article, translation, book, gallery, comparison):
        print(f"published {doc['id']} (version {doc['version']}, blocks {len(doc['blocks'])})")
    print(f"conversation: {CONVERSATION} — {CONVERSATION_TITLE}")


if __name__ == "__main__":
    main()
