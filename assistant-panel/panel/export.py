from __future__ import annotations

import html
import io
import shutil
import tempfile
import zipfile
from pathlib import Path
from typing import Any

from .config import STATIC_DIR

KIND_FA = {
    "article": "مقاله",
    "translation": "ترجمه",
    "gallery": "گالری",
    "book": "پژوهش کتاب",
    "comparison": "مقایسه",
    "research": "تحقیق",
}

STATUS_FA = {
    "complete": "کامل",
    "generating": "در حال تولید",
    "draft": "پیش‌نویس",
    "error": "خطا",
}

READ_FA = {
    "unread": "خوانده نشده",
    "reading": "در حال مطالعه",
    "done": "خوانده شد",
}

CALLOUT_FA = {
    "fact": "واقعیت تأییدشده",
    "theory": "نظریه علمی",
    "hypothesis": "فرضیه",
    "warning": "هشدار",
    "note": "یادداشت",
}

EXPORT_CSS = """
/* web export: same panel palette and article rhythm, without the app chrome */
.export-page .main.export-main { max-width: 1040px; margin: 0 auto; padding: 28px 30px 90px; }
.export-page .content-head, .export-page .article { max-width: 860px; margin-inline: auto; }
.export-page .toc-inline { display: block; }
.export-page .toc-inline .toc { margin-bottom: 0; }
.export-page .card { color: var(--text); text-decoration: none; }
.export-page .card:hover { text-decoration: none; }
.export-page .article h2 { scroll-margin-top: 84px; }
.export-page .article h3 { scroll-margin-top: 84px; }
.export-page .export-topbar .brand { text-decoration: none; }
.export-signature {
  max-width: 860px;
  margin: 38px auto 0;
  padding: 18px 20px;
  background: linear-gradient(135deg, var(--panel), var(--panel-2));
  border: 1px solid var(--border);
  border-radius: var(--radius);
  text-align: center;
}
.export-signature .signature-kicker { color: var(--faint); font-size: 11.5px; letter-spacing: 0.5px; }
.export-signature a { color: var(--accent); font-weight: 700; }
.export-signature p { margin: 8px auto 10px; color: var(--muted); font-size: 13px; line-height: 1.9; max-width: 700px; }
.export-signature .signature-handle { direction: ltr; display: inline-block; }
@media (max-width: 820px) {
  .export-page .main.export-main { padding: 20px 18px 70px; }
  .export-page .content-head h1 { font-size: 23px; }
  .export-page .article h2 { font-size: 20px; }
}
@media print {
  .export-topbar, .export-page .toc-inline { display: none !important; }
  .export-page .main.export-main { padding: 0 !important; }
  .export-signature { break-inside: avoid; }
}
"""

SIGNATURE_URL = "https://t.me/PictureLucidDream1"
SIGNATURE_HANDLE = "@pictureluciddream"
SIGNATURE_TEXT = (
    "هر آنچه که نیاز داشته باشید تا در کمترین زمان یک رویابین حرفه‌ای و سفر اختری روحی را آغاز کنید "
    "در این کانال وجود دارد 💫✨ 👇"
)


def signature_html() -> str:
    return (
        '<footer class="export-signature">'
        '<div class="signature-kicker">امضای کار</div>'
        f'<a href="{esc(SIGNATURE_URL)}" target="_blank" rel="noopener">{esc(SIGNATURE_URL)}</a>'
        f'<p>{esc(SIGNATURE_TEXT)}</p>'
        f'<a class="signature-handle" href="{esc(SIGNATURE_URL)}" target="_blank" rel="noopener">{esc(SIGNATURE_HANDLE)}</a>'
        "</footer>"
    )

LIGHTBOX_HTML = """
<div class="lightbox" id="lightbox" hidden>
  <button class="lightbox-close" id="lightboxClose" aria-label="بستن">×</button>
  <figure class="lightbox-figure">
    <img id="lightboxImg" alt="" />
    <figcaption id="lightboxCaption"></figcaption>
  </figure>
</div>
"""

EXPORT_JS = """
(() => {
  const box = document.getElementById("lightbox");
  const img = document.getElementById("lightboxImg");
  const cap = document.getElementById("lightboxCaption");
  if (!box || !img) return;
  const close = () => { box.hidden = true; img.removeAttribute("src"); };
  document.querySelectorAll("figure img").forEach((node) => {
    node.addEventListener("click", () => {
      img.src = node.dataset.full || node.src;
      img.alt = node.alt || "";
      cap.textContent = node.dataset.caption || node.alt || "";
      box.hidden = false;
    });
  });
  document.getElementById("lightboxClose")?.addEventListener("click", close);
  box.addEventListener("click", (event) => { if (event.target === box) close(); });
  document.addEventListener("keydown", (event) => { if (event.key === "Escape") close(); });
})();
"""


def esc(value: Any) -> str:
    return html.escape("" if value is None else str(value), quote=True)


def safe_url(value: Any) -> str:
    text = str(value or "").strip()
    if text.startswith(("http://", "https://", "/", "#", "./", "../")):
        return text
    return ""


def _image_source(image: dict[str, Any]) -> str:
    return str(image.get("thumb_url") or image.get("url") or image.get("file") or "")


def _local_image(image: dict[str, Any]) -> Path | None:
    source = _image_source(image)
    if source.startswith("/static/"):
        path = STATIC_DIR / source[len("/static/") :]
        return path if path.is_file() else None
    if source.startswith("static/"):
        path = STATIC_DIR / source[len("static/") :]
        return path if path.is_file() else None
    return None


def format_date(value: Any) -> str:
    text = str(value or "")
    if not text:
        return ""
    return text[:10]


class ExportContext:
    """Resolve CSS and image URLs for either the live panel or a copied bundle."""

    def __init__(
        self,
        *,
        asset_prefix: str,
        media_prefix: str = "",
        media_dir: Path | None = None,
        panel_assets: bool = False,
    ) -> None:
        self.asset_prefix = asset_prefix
        self.media_prefix = media_prefix
        self.media_dir = media_dir
        self.panel_assets = panel_assets
        self._copied: dict[Path, str] = {}
        if self.media_dir:
            self.media_dir.mkdir(parents=True, exist_ok=True)

    @property
    def css_href(self) -> str:
        return "/static/styles.css?v=53" if self.panel_assets else f"{self.asset_prefix}styles.css"

    def image_src(self, image: dict[str, Any]) -> str:
        source = _image_source(image)
        local = _local_image(image)
        if local and self.media_dir:
            known = self._copied.get(local)
            if known:
                return known
            name = f"{len(self._copied) + 1:02d}-{local.name}"
            target = self.media_dir / name
            if not target.exists():
                shutil.copy2(local, target)
            url = f"{self.media_prefix}{name}"
            self._copied[local] = url
            return url
        if source.startswith("/static/") and self.panel_assets:
            return source
        return safe_url(source) or source


def attribution_html(image: dict[str, Any]) -> str:
    rows: list[tuple[str, str]] = []
    for label, key in (
        ("عنوان", "title"),
        ("پدیدآور", "author"),
        ("مجوز", "license"),
        ("منبع", "site"),
        ("تاریخ بازیابی", "retrieved_at"),
        ("یادداشت", "note"),
    ):
        value = image.get(key)
        if not value:
            continue
        if key == "license" and image.get("license_url"):
            value_html = f'<a href="{esc(safe_url(image.get("license_url")))}" target="_blank" rel="noopener">{esc(value)}</a>'
        elif key == "site" and image.get("page_url"):
            value_html = f'<a href="{esc(safe_url(image.get("page_url")))}" target="_blank" rel="noopener">{esc(value)}</a>'
        else:
            value_html = esc(value)
        cls = ' class="unverified"' if key == "note" and not image.get("verified") else ""
        rows.append(f"<dt>{esc(label)}</dt><dd{cls}>{value_html}</dd>")
    if image.get("source_url"):
        rows.append(
            '<dt>فایل اصلی</dt><dd><a href="%s" target="_blank" rel="noopener">مشاهده در منبع</a></dd>'
            % esc(safe_url(image.get("source_url")))
        )
    return '<dl class="attribution">%s</dl>' % "".join(rows)


def figure_html(image: dict[str, Any], caption: str | None, ctx: ExportContext) -> str:
    compact = bool(image.get("compact"))
    classes = "block-image" + (" compact" if compact else "")
    src = ctx.image_src(image)
    alt = image.get("alt") or image.get("title") or caption or "تصویر"
    caption_text = caption or image.get("title") or ""
    parts = [f'<figure class="{classes}">']
    if src:
        parts.append(
            f'<img src="{esc(src)}" alt="{esc(alt)}" loading="lazy" '
            f'data-full="{esc(src)}" data-caption="{esc(caption_text)}">'
        )
    parts.append(f'<figcaption><span>{esc(caption_text)}</span>')
    if image.get("animated"):
        parts.append('<span class="animated-tag">GIF متحرک</span>')
    if not image.get("verified"):
        parts.append('<span class="unverified-badge">تأیید نشده</span>')
    parts.append("</figcaption>")
    if compact:
        credit = " · ".join(str(image.get(key) or "") for key in ("author", "license", "site") if image.get(key))
        parts.append(f'<div class="credit-line"><span>تصویر: </span>{esc(credit or "منبع نامشخص")}</div>')
        parts.append(
            '<details class="credit-details"><summary>منبع و مجوز</summary>'
            f"{attribution_html(image)}</details>"
        )
    else:
        parts.append(attribution_html(image))
    parts.append("</figure>")
    return "".join(parts)


def table_html(block: dict[str, Any]) -> str:
    parts = ['<div class="table-wrap block-table"><table>']
    if block.get("caption"):
        parts.append(f'<caption>{esc(block["caption"])}</caption>')
    headers = block.get("headers") or []
    if headers:
        parts.append("<thead><tr>%s</tr></thead>" % "".join(f"<th>{esc(cell)}</th>" for cell in headers))
    parts.append("<tbody>")
    for row in block.get("rows") or []:
        cells = row if isinstance(row, list) else [row]
        parts.append("<tr>%s</tr>" % "".join(f"<td dir=\"auto\">{esc(cell)}</td>" for cell in cells))
    parts.append("</tbody></table></div>")
    return "".join(parts)


def sources_html(sources: list[dict[str, Any]], *, with_title: bool = True) -> str:
    if not sources:
        return ""
    parts = ['<section class="block-sources">']
    if with_title:
        parts.append("<h2>منابع</h2>")
    parts.append('<ol class="sources">')
    for source in sources:
        parts.append("<li>")
        url = safe_url(source.get("url"))
        if url:
            parts.append(f'<a href="{esc(url)}" target="_blank" rel="noopener">{esc(source.get("title") or url)}</a>')
            parts.append(f'<span class="src-url">{esc(url)}</span>')
        else:
            parts.append(f'<span>{esc(source.get("title") or "بدون عنوان")}</span>')
        if source.get("publisher"):
            parts.append(f'<span class="src-pub">{esc(source["publisher"])}</span>')
        if source.get("accessed"):
            parts.append(f'<span class="src-pub">دسترسی: {esc(source["accessed"])}</span>')
        if source.get("note"):
            parts.append(f'<span class="src-pub">{esc(source["note"])}</span>')
        parts.append("</li>")
    parts.append("</ol></section>")
    return "".join(parts)


def files_html(block: dict[str, Any]) -> str:
    parts = ['<div class="files block-files">']
    if block.get("title"):
        parts.append(f'<h3 class="files-title">{esc(block["title"])}</h3>')
    for item in block.get("items") or []:
        title = item.get("title") or item.get("url") or "سند بدون عنوان"
        meta = " · ".join(str(item.get(key)) for key in ("kind", "size") if item.get(key))
        body = [f'<span class="file-name">{esc(title)}</span>']
        if meta:
            body.append(f'<span class="file-meta">{esc(meta)}</span>')
        if item.get("note"):
            body.append(f'<span class="file-note">{esc(item["note"])}</span>')
        if item.get("url"):
            body.append(f'<span class="src-url">{esc(item["url"])}</span>')
        inner = '<span class="file-icon">⇩</span><span class="file-body">%s</span>' % "".join(body)
        url = safe_url(item.get("url"))
        if url:
            parts.append(f'<a class="file-item" href="{esc(url)}" target="_blank" rel="noopener">{inner}</a>')
        else:
            parts.append(f'<div class="file-item">{inner}</div>')
    parts.append("</div>")
    return "".join(parts)


def render_block(block: dict[str, Any], ctx: ExportContext) -> str:
    kind = block.get("type")
    if kind == "heading":
        level = min(max(int(block.get("level") or 2), 2), 4)
        return f'<h{level} id="{esc(block.get("id") or "")}">{esc(block.get("text") or "")}</h{level}>'
    if kind == "paragraph":
        return f'<p class="block-paragraph" dir="auto">{esc(block.get("text") or "")}</p>'
    if kind == "list":
        tag = "ol" if block.get("ordered") else "ul"
        items = "".join(f"<li>{esc(item)}</li>" for item in block.get("items") or [])
        return f"<{tag}>{items}</{tag}>"
    if kind == "table":
        return table_html(block)
    if kind == "image":
        image = block.get("image") or {}
        if not image:
            return ""
        caption = block.get("caption") or image.get("caption") or image.get("title_fa") or image.get("title")
        return figure_html(image, caption, ctx)
    if kind == "gallery":
        return '<div class="gallery block-gallery">%s</div>' % "".join(
            figure_html(image, image.get("title"), ctx) for image in block.get("images") or []
        )
    if kind == "diagram":
        svg = block.get("svg") or ""
        if not svg:
            return ""
        mobile = block.get("svg_mobile") or ""
        box = f'<div class="diagram">{svg}</div>'
        if mobile:
            box = f'<div class="diagram has-mobile">{svg}<div class="diagram-mobile">{mobile}</div></div>'
        caption = f'<figcaption>{esc(block["caption"])}</figcaption>' if block.get("caption") else ""
        note = f'<div class="diagram-note">{esc(block["note"])}</div>' if block.get("note") else ""
        return f'<figure class="block-diagram">{box}{caption}{note}</figure>'
    if kind == "callout":
        variant = block.get("variant") or "note"
        title = block.get("title") or CALLOUT_FA.get(variant, "یادداشت")
        return (
            f'<div class="callout block-callout {esc(variant)}">'
            f'<div class="callout-title">{esc(title)}</div>'
            f'<p dir="auto">{esc(block.get("text") or "")}</p></div>'
        )
    if kind == "quote":
        cite = f'<cite>{esc(block["cite"])}</cite>' if block.get("cite") else ""
        return f'<blockquote class="quote block-quote"><p dir="auto">{esc(block.get("text") or "")}</p>{cite}</blockquote>'
    if kind == "bilingual":
        rows = []
        for row in block.get("rows") or []:
            source = row[0] if isinstance(row, list) else row.get("source")
            target = row[1] if isinstance(row, list) else row.get("target")
            rows.append(
                '<div class="bilingual-row"><div class="tgt">%s</div>'
                '<div class="src" lang="en" dir="ltr">%s</div></div>' % (esc(target), esc(source))
            )
        return f'<div class="bilingual block-bilingual">{"".join(rows)}</div>'
    if kind == "glossary":
        items = []
        for item in block.get("items") or []:
            en = f'<div class="glossary-en">{esc(item["en"])}</div>' if item.get("en") else ""
            items.append(
                '<div class="glossary-item"><div class="glossary-term">%s</div>%s'
                '<div class="glossary-def">%s</div></div>'
                % (esc(item.get("term")), en, esc(item.get("definition")))
            )
        return f'<div class="glossary block-glossary">{"".join(items)}</div>'
    if kind == "analysis":
        paragraphs = "".join(
            f"<p>{esc(part.strip())}</p>" for part in str(block.get("text") or "").split("\n\n") if part.strip()
        )
        return f'<div class="analysis block-analysis"><div class="analysis-title">توضیحات و تحلیل</div>{paragraphs}</div>'
    if kind == "sources":
        return sources_html(block.get("items") or [], with_title=False)
    if kind == "files":
        return files_html(block)
    if kind == "divider":
        return "<hr>"
    return f'<p class="muted">[بلوک ناشناخته: {esc(kind)}]</p>'


def prepare_blocks(blocks: list[dict[str, Any]]) -> list[dict[str, Any]]:
    prepared: list[dict[str, Any]] = []
    for index, block in enumerate(blocks or []):
        item = dict(block)
        if item.get("type") == "heading" and not item.get("id"):
            item["id"] = f"h-{index}"
        prepared.append(item)
    return prepared


def inline_toc(blocks: list[dict[str, Any]]) -> str:
    headings = [block for block in blocks if block.get("type") == "heading" and block.get("text")]
    if not headings:
        return ""
    links = "".join(
        '<a class="level-%s" href="#%s">%s</a>'
        % (min(int(block.get("level") or 2), 3), esc(block.get("id")), esc(block.get("text")))
        for block in headings
    )
    return f'<details class="toc-inline export-toc"><summary>فهرست مطالب</summary><div class="toc">{links}</div></details>'


def content_head_html(doc: dict[str, Any], *, home_url: str | None, conversation_title: str = "") -> str:
    kind = doc.get("kind") or "article"
    status = doc.get("status") or "complete"
    badges = [
        f'<span class="badge kind">{esc(KIND_FA.get(kind, kind))}</span>',
        f'<span class="badge status-{esc(status)}">{esc(STATUS_FA.get(status, status))}</span>',
        f'<span class="badge">نسخه {esc(doc.get("version") or 1)}</span>',
    ]
    if (doc.get("meta") or {}).get("translated_from"):
        badges.append('<span class="badge">ترجمهٔ آزاد</span>')
    if doc.get("updated_at"):
        badges.append(f'<span class="badge">{esc(format_date(doc["updated_at"]))}</span>')
    crumb = ""
    if home_url:
        crumb = f'<div class="breadcrumb"><a href="{esc(home_url)}">خانه</a> / {esc(conversation_title or doc.get("conversation_id") or "")}</div>'
    subtitle = f'<p class="content-sub">{esc(doc["subtitle"])}</p>' if doc.get("subtitle") else ""
    return (
        f'<header class="content-head">{crumb}'
        f'<h1>{esc(doc.get("title") or "")}</h1>'
        f'{subtitle}'
        f'<div class="content-meta">{"".join(badges)}</div></header>'
    )


def topbar_html(*, home_url: str | None, zip_url: str | None, all_url: str | None) -> str:
    actions = []
    if all_url:
        actions.append(f'<a class="ghost-btn" href="{esc(all_url)}">همهٔ مقاله‌ها</a>')
    if zip_url:
        actions.append(f'<a class="ghost-btn" href="{esc(zip_url)}">دانلود ZIP</a>')
    actions.append('<button class="ghost-btn" type="button" onclick="window.print()">چاپ / PDF</button>')
    brand = '<span class="brand-mark">◈</span><span>پنل دانش</span>'
    brand_html = f'<a class="brand" href="{esc(home_url)}">{brand}</a>' if home_url else f'<span class="brand">{brand}</span>'
    return f'<header class="topbar export-topbar">{brand_html}<div class="topbar-actions">{"".join(actions)}</div></header>'


def page_shell(
    *,
    title: str,
    body: str,
    ctx: ExportContext,
    description: str = "",
) -> str:
    extra_css = "" if ctx.panel_assets else ""
    return (
        '<!doctype html><html lang="fa" dir="rtl"><head>'
        '<meta charset="utf-8">'
        '<meta name="viewport" content="width=device-width, initial-scale=1">'
        '<meta name="color-scheme" content="dark light">'
        '<meta name="author" content="PictureLucidDream">'
        f'<link rel="author" href="{esc(SIGNATURE_URL)}">'
        f'<meta name="telegram" content="{esc(SIGNATURE_HANDLE)}">'
        f'<meta name="description" content="{esc(description)}">'
        f'<title>{esc(title)} — پنل دانش</title>'
        f'<link rel="stylesheet" href="{esc(ctx.css_href)}">'
        f"<style>{EXPORT_CSS}</style>{extra_css}</head>"
        f'<body class="export-page">{body}{LIGHTBOX_HTML}<script>{EXPORT_JS}</script></body></html>'
    )


def render_article_page(
    doc: dict[str, Any],
    *,
    panel_assets: bool = False,
    asset_prefix: str = "assets/",
    media_prefix: str = "",
    media_dir: Path | None = None,
    home_url: str | None = None,
    all_url: str | None = None,
    zip_url: str | None = None,
    conversation_title: str = "",
) -> str:
    blocks = prepare_blocks(doc.get("blocks") or [])
    ctx = ExportContext(
        asset_prefix=asset_prefix,
        media_prefix=media_prefix,
        media_dir=media_dir,
        panel_assets=panel_assets,
    )
    article = [
        '<div class="main export-main">',
        content_head_html(doc, home_url=home_url, conversation_title=conversation_title),
        '<article class="article" id="article">',
        inline_toc(blocks),
    ]
    article.extend(render_block(block, ctx) for block in blocks)
    has_sources_block = any(block.get("type") == "sources" for block in blocks)
    if doc.get("sources") and not has_sources_block:
        article.append(sources_html(doc["sources"]))
    article.append("</article>")
    article.append(signature_html())
    article.append("</div>")
    body = topbar_html(home_url=home_url, zip_url=zip_url, all_url=all_url) + "".join(article)
    return page_shell(
        title=doc.get("title") or "مقاله",
        body=body,
        ctx=ctx,
        description=doc.get("subtitle") or "",
    )


def content_card_html(doc: dict[str, Any], href: str) -> str:
    kind = doc.get("kind") or "article"
    status = doc.get("status") or "complete"
    meta = doc.get("meta") or {}
    badges = [
        f'<span class="badge kind">{esc(KIND_FA.get(kind, kind))}</span>',
        f'<span class="badge status-{esc(status)}">{esc(STATUS_FA.get(status, status))}</span>',
    ]
    if kind == "book":
        badges.append(f'<span class="badge read-status">{esc(READ_FA.get(meta.get("reading_status") or "unread", "خوانده نشده"))}</span>')
    subtitle = f'<p>{esc(doc["subtitle"])}</p>' if doc.get("subtitle") else ""
    return (
        f'<a class="card" href="{esc(href)}">'
        f'<div class="card-top">{"".join(badges)}</div>'
        f'<h3>{esc(doc.get("title") or "")}</h3>'
        f'{subtitle}'
        f'<div class="card-foot"><span>{esc(doc.get("conversation_id") or "")}</span>'
        f'<span>{esc(format_date(doc.get("updated_at")))}</span></div></a>'
    )


def render_index_page(
    contents: list[dict[str, Any]],
    *,
    panel_assets: bool = False,
    asset_prefix: str = "assets/",
    home_url: str | None = "index.html",
    zip_url: str | None = None,
) -> str:
    ctx = ExportContext(asset_prefix=asset_prefix, panel_assets=panel_assets)
    cards = "".join(
        content_card_html(doc, f"v/{doc['id']}.html" if not panel_assets else f"/e/{doc['id']}")
        for doc in contents
    )
    body = (
        topbar_html(home_url=home_url, zip_url=zip_url, all_url=None)
        + '<div class="main export-main"><section class="hero"><h1>کتابخانهٔ وب</h1>'
        '<p>نسخهٔ تحت وب مقاله‌ها و پژوهش‌ها، با همان تم و چیدمان خواندن پنل. تصویرها و GIFها در بستهٔ ZIP همراه فایل‌ها می‌آیند.</p>'
        '</section><div class="section-head"><h2>همهٔ محتواها</h2>'
        f'<span class="hint">{len(contents)} مورد</span></div><div class="cards">{cards}</div>'
        f'{signature_html()}</div>'
    )
    return page_shell(title="کتابخانهٔ وب", body=body, ctx=ctx, description="خروجی تحت وب پنل دانش")


def copy_assets(dest: Path) -> None:
    assets = dest / "assets"
    fonts = assets / "fonts"
    fonts.mkdir(parents=True, exist_ok=True)
    for font in (STATIC_DIR / "fonts").glob("*.ttf"):
        shutil.copy2(font, fonts / font.name)
    css = (STATIC_DIR / "styles.css").read_text(encoding="utf-8")
    css = css.replace('url("/static/fonts/', 'url("fonts/')
    (assets / "styles.css").write_text(css, encoding="utf-8")


def build_site(contents: list[dict[str, Any]], dest: Path) -> Path:
    dest.mkdir(parents=True, exist_ok=True)
    copy_assets(dest)
    (dest / "v").mkdir(exist_ok=True)
    (dest / "index.html").write_text(
        render_index_page(contents, asset_prefix="assets/", home_url="index.html"),
        encoding="utf-8",
    )
    from . import store

    for summary in contents:
        doc = store.get_content(str(summary["id"])) or summary
        media_dir = dest / "assets" / "media" / str(doc["id"])
        page = render_article_page(
            doc,
            asset_prefix="../assets/",
            media_prefix=f"../assets/media/{doc['id']}/",
            media_dir=media_dir,
            home_url="../index.html",
            all_url="../index.html",
        )
        (dest / "v" / f"{doc['id']}.html").write_text(page, encoding="utf-8")
    return dest


def _zip_dir(root: Path, target: Path) -> None:
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as archive:
        for path in sorted(root.rglob("*")):
            if path.is_file():
                archive.write(path, path.relative_to(root).as_posix())


def build_site_zip(contents: list[dict[str, Any]]) -> bytes:
    with tempfile.TemporaryDirectory(prefix="panel-site-") as tmp:
        root = Path(tmp) / "site"
        build_site(contents, root)
        buffer = io.BytesIO()
        with zipfile.ZipFile(buffer, "w", zipfile.ZIP_DEFLATED) as archive:
            for path in sorted(root.rglob("*")):
                if path.is_file():
                    archive.write(path, path.relative_to(root).as_posix())
        return buffer.getvalue()


def build_article_zip(doc: dict[str, Any]) -> bytes:
    with tempfile.TemporaryDirectory(prefix="panel-article-") as tmp:
        root = Path(tmp) / "article"
        root.mkdir(parents=True)
        copy_assets(root)
        page = render_article_page(
            doc,
            asset_prefix="assets/",
            media_prefix="assets/media/",
            media_dir=root / "assets" / "media",
            home_url=None,
            all_url=None,
        )
        (root / "index.html").write_text(page, encoding="utf-8")
        buffer = io.BytesIO()
        with zipfile.ZipFile(buffer, "w", zipfile.ZIP_DEFLATED) as archive:
            for path in sorted(root.rglob("*")):
                if path.is_file():
                    archive.write(path, path.relative_to(root).as_posix())
        return buffer.getvalue()
