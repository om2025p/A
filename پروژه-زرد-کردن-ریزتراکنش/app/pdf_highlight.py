"""Row-level yellow highlighting for Iranian bank statement PDFs.

Statements come in two shapes:
  * rows stacked along y (Crystal Reports style, portrait pages)
  * rows stacked along x (JasperReports style, pages stored with /Rotate 90)

Both are detected from the table's rule lines, so no per-bank configuration is
needed. Highlighting is done on the raster because the pages carry an opaque
white background: vector shapes inserted behind the content stay invisible,
and annotation quads end up misplaced on rotated pages.
"""
import os
import re
import statistics
import unicodedata
import zipfile

import numpy as np
import pymupdf

DATE_RE = re.compile(r"^\d{4}/\d{2}/\d{2}$")
YELLOW = np.array([255, 236, 60], dtype=np.float32) / 255.0
MIN_LINE = 50.0
TOL = 0.6
FALLBACK_ROW_PAD = 4.0


def date_words(page):
    return [(pymupdf.Rect(w[:4]), w[4]) for w in page.get_text("words") if DATE_RE.match(w[4])]


def table_lines(page):
    """Long horizontal / vertical rules as (fixed, start, end) tuples."""
    h, v = [], []
    for item in page.get_drawings():
        for it in item["items"]:
            if it[0] != "l":
                continue
            a, b = it[1], it[2]
            if abs(a.y - b.y) < TOL and abs(b.x - a.x) >= MIN_LINE:
                h.append((round(a.y, 1), round(min(a.x, b.x), 1), round(max(a.x, b.x), 1)))
            elif abs(a.x - b.x) < TOL and abs(b.y - a.y) >= MIN_LINE:
                v.append((round(a.x, 1), round(min(a.y, b.y), 1), round(max(a.y, b.y), 1)))
    return h, v


def _axis_bands(lines, axis):
    """Separator positions plus the table's span across the row axis.

    The span uses medians: header blocks add one or two stray rules that would
    otherwise stretch the highlight past the table border.
    """
    if axis == "y":
        seps = sorted({l[0] for l in lines[0]})
        if not lines[0]:
            return [], None, None
        return seps, statistics.median(l[1] for l in lines[0]), statistics.median(l[2] for l in lines[0])
    seps = sorted({l[0] for l in lines[1]})
    if not lines[1]:
        return [], None, None
    return seps, statistics.median(l[1] for l in lines[1]), statistics.median(l[2] for l in lines[1])


def layout(page):
    """Pick the row axis, returning (axis, bands, span_lo, span_hi, exact)."""
    h, v = table_lines(page)
    words = date_words(page)
    best = None
    for axis in ("y", "x"):
        seps, lo, hi = _axis_bands((h, v), axis)
        if len(seps) < 2 or lo is None:
            continue
        bands = list(zip(seps, seps[1:]))
        used, hits = set(), 0
        for rect, _ in words:
            c = (rect.y0 + rect.y1) / 2 if axis == "y" else (rect.x0 + rect.x1) / 2
            for i, (a, b) in enumerate(bands):
                if a <= c <= b:
                    used.add(i)
                    hits += 1
                    break
        score = (len(used), hits)
        if best is None or score > best[0]:
            best = (score, axis, bands, lo, hi)
    if best and best[0][0] >= 1:
        axis, bands, lo, hi = best[1], best[2], best[3], best[4]
        box = page.mediabox
        if axis == "y":
            lo = max(lo, box.x0)
            hi = min(hi, box.x1)
        else:
            lo = max(lo, box.y0)
            hi = min(hi, box.y1)
        return axis, bands, lo, hi, True

    axis = "x" if page.rotation in (90, 270) else "y"
    rects = [r for r, _ in words]
    if not rects:
        return axis, [], None, None, False
    if axis == "y":
        centers = sorted((r.y0 + r.y1) / 2 for r in rects)
        steps = [b - a for a, b in zip(centers, centers[1:]) if b - a > 1]
        height = (sum(steps) / len(steps)) if steps else 18.0
        bands = [(r.y0 - FALLBACK_ROW_PAD, r.y0 - FALLBACK_ROW_PAD + height) for r in rects]
        return "y", bands, page.rect.x0 + 6, page.rect.x1 - 6, False
    centers = sorted((r.x0 + r.x1) / 2 for r in rects)
    steps = [b - a for a, b in zip(centers, centers[1:]) if b - a > 1]
    width = (sum(steps) / len(steps)) if steps else 18.0
    bands = [(r.x0 - FALLBACK_ROW_PAD, r.x0 - FALLBACK_ROW_PAD + width) for r in rects]
    return "x", bands, page.rect.y0 + 6, page.rect.y1 - 6, False


def page_dates(page):
    """Dates that actually sit inside a table row, with their row counts."""
    axis, bands, _, _, exact = layout(page)
    found = {}
    for rect, text in date_words(page):
        c = (rect.y0 + rect.y1) / 2 if axis == "y" else (rect.x0 + rect.x1) / 2
        if any(a <= c <= b for a, b in bands):
            found[text] = found.get(text, 0) + 1
    return found, exact


def row_rects(page, targets, keys=()):
    """Rectangles covering rows matching dates and/or explicit row keys."""
    if not targets and not keys:
        return [], True
    axis, bands, lo, hi, exact = layout(page)
    wanted = {int(k.split(":")[1]) for k in keys if k.split(":")[0] == str(page.number + 1)}
    out = []
    for a, b in bands:
        if int(round(a * 10)) in wanted:
            out.append(pymupdf.Rect(lo, a, hi, b) if axis == "y" else pymupdf.Rect(a, lo, b, hi))
    for rect, text in date_words(page):
        if text not in targets:
            continue
        c = (rect.y0 + rect.y1) / 2 if axis == "y" else (rect.x0 + rect.x1) / 2
        for a, b in bands:
            if a <= c <= b:
                out.append(pymupdf.Rect(lo, a, hi, b) if axis == "y" else pymupdf.Rect(a, lo, b, hi))
                break
    seen, uniq = set(), []
    for r in out:
        key = (round(r.x0), round(r.y0), round(r.x1), round(r.y1))
        if key not in seen:
            seen.add(key)
            uniq.append(r)
    return uniq, exact


def render(page, rects, dpi):
    scale = dpi / 72.0
    pix = page.get_pixmap(matrix=pymupdf.Matrix(scale, scale), colorspace=pymupdf.csRGB, alpha=False)
    if rects:
        arr = np.frombuffer(pix.samples, dtype=np.uint8).reshape(pix.height, pix.width, pix.n).copy()
        mat = page.rotation_matrix * pymupdf.Matrix(scale, scale)
        for rect in rects:
            box = rect * mat
            x0 = max(0, int(np.floor(min(box.x0, box.x1))))
            x1 = min(pix.width, int(np.ceil(max(box.x0, box.x1))))
            y0 = max(0, int(np.floor(min(box.y0, box.y1))))
            y1 = min(pix.height, int(np.ceil(max(box.y0, box.y1))))
            if x1 > x0 and y1 > y0:
                patch = arr[y0:y1, x0:x1, :3].astype(np.float32) * YELLOW
                arr[y0:y1, x0:x1, :3] = patch.astype(np.uint8)
        pix = pymupdf.Pixmap(pymupdf.csRGB, pix.width, pix.height, arr[:, :, :3].tobytes(), False)
    return pix


def scan(path):
    """Per-page date inventory used by the panel."""
    doc = pymupdf.open(path)
    pages, totals, inexact = [], {}, []
    for pno in range(doc.page_count):
        counts, exact = page_dates(doc[pno])
        for text, n in counts.items():
            totals[text] = totals.get(text, 0) + n
        if counts and not exact:
            inexact.append(pno + 1)
        pages.append({"page": pno + 1, "dates": counts})
    info = {"pages": doc.page_count, "dates": totals, "page_dates": pages, "fallback_pages": inexact}
    _, rows, rate = document_rows(doc)
    info["rows"] = rows
    info["chain_rate"] = round(rate, 3)
    doc.close()
    return info


def export(path, targets, out_dir, dpi=300, only_marked=False, make_pdf=True, progress=None, keys=()):
    """Render highlighted pages to PNG, then bundle a ZIP and a single PDF."""
    os.makedirs(out_dir, exist_ok=True)
    png_dir = os.path.join(out_dir, "pages")
    os.makedirs(png_dir, exist_ok=True)

    doc = pymupdf.open(path)
    selected = []
    for pno in range(doc.page_count):
        page = doc[pno]
        rects, _ = row_rects(page, targets, keys)
        if only_marked and not rects:
            continue
        selected.append((pno + 1, page.rect.width, page.rect.height, rects))

    total = len(selected) or 1
    pngs = []
    for idx, (pno, width, height, rects) in enumerate(selected, 1):
        page = doc[pno - 1]
        pix = render(page, rects, dpi)
        name = f"page_{pno:03d}.png"
        target = os.path.join(png_dir, name)
        pix.save(target)
        pngs.append((pno, width, height, target, bool(rects)))
        if progress:
            progress(idx, total)
    doc.close()

    if not pngs:
        doc.close()
        raise ValueError("هیچ صفحه‌ای برای خروجی پیدا نشد")

    zip_path = os.path.join(out_dir, "highlighted_images.zip")
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as zf:
        for pno, _, _, target, _ in pngs:
            zf.write(target, os.path.basename(target))

    pdf_path = None
    if make_pdf and pngs:
        out = pymupdf.open()
        for _, width, height, target, _ in pngs:
            page = out.new_page(width=width, height=height)
            page.insert_image(page.rect, filename=target)
        pdf_path = os.path.join(out_dir, "highlighted.pdf")
        out.save(pdf_path, deflate=True)
        out.close()

    marked = sum(1 for *_, has in pngs if has)
    return {
        "png_zip": zip_path,
        "pdf": pdf_path,
        "pages": len(pngs),
        "marked_pages": marked,
        "png_bytes": sum(os.path.getsize(t) for _, _, _, t, _ in pngs),
        "zip_bytes": os.path.getsize(zip_path),
        "pdf_bytes": os.path.getsize(pdf_path) if pdf_path else 0,
    }





# ---------------------------------------------------------------- transactions
CARD_RE = re.compile(r"(?<!\d)(\d{16})(?!\d)")
LABELS = {
    "row": ("ردیف",),
    "date": ("تاریخ",),
    "time": ("زمان",),
    "deposit": ("واریز",),
    "withdraw": ("برداشت",),
    "balance": ("مانده",),
    "desc": ("توضیحات", "شرح"),
    "track": ("پیگیری", "شماره سند", "سند"),
}


def norm(text):
    """Presentation forms -> plain Persian letters, Persian digits -> ASCII."""
    out = unicodedata.normalize("NFKC", text)
    out = out.replace("\u064a", "ی").replace("\u0643", "ک").replace("\u200c", "")
    for i, ch in enumerate("۰۱۲۳۴۵۶۷۸۹"):
        out = out.replace(ch, str(i))
    for i, ch in enumerate("٠١٢٣٤٥٦٧٨٩"):
        out = out.replace(ch, str(i))
    return out.strip()


def to_amount(text):
    digits = norm(text).replace(",", "").replace("٬", "")
    return int(digits) if digits.isdigit() else None


def segment_lines(page):
    """Every straight rule on the page as (orientation, fixed, start, end)."""
    out = []
    for item in page.get_drawings():
        for it in item["items"]:
            if it[0] != "l":
                continue
            a, b = it[1], it[2]
            if abs(a.y - b.y) < TOL:
                out.append(("h", round(a.y, 1), min(a.x, b.x), max(a.x, b.x)))
            elif abs(a.x - b.x) < TOL:
                out.append(("v", round(a.x, 1), min(a.y, b.y), max(a.y, b.y)))
    return out


def column_seps(page, axis):
    """Column boundaries along the axis perpendicular to the row axis.

    Rotated statements (rows along x) carry one rule per cell only, so their
    boundaries come from short segments repeated on every row.
    """
    segments = segment_lines(page)
    if axis == "y":
        return sorted({fixed for kind, fixed, s, e in segments if kind == "v" and e - s >= MIN_LINE})
    counts = {}
    for kind, fixed, s, e in segments:
        if kind == "h" and 10 <= e - s <= 90:
            counts[fixed] = counts.get(fixed, 0) + 1
    return sorted({y for y, n in counts.items() if n >= 3})


def label_columns(page, axis, seps):
    """Column label -> centre coordinate of the column holding it."""
    bands = list(zip(seps, seps[1:]))
    cols = {}
    if not bands:
        return cols
    for word in page.get_text("words"):
        text = norm(word[4])
        coord = (word[0] + word[2]) / 2 if axis == "y" else (word[1] + word[3]) / 2
        for key, names in LABELS.items():
            if key in cols or not any(name in text for name in names):
                continue
            for a, b in bands:
                if a <= coord <= b:
                    cols[key] = (a + b) / 2
                    break
            break
    return cols


def to_indices(coords, seps):
    """Label centres -> column index inside this page's own grid."""
    bands = list(zip(seps, seps[1:]))
    out = {}
    for key, centre in coords.items():
        out[key] = min(range(len(bands)), key=lambda i: abs((bands[i][0] + bands[i][1]) / 2 - centre))
    return out


def _parse(page, axis, idx, seps):
    _, bands, _, _, _ = layout(page)
    bands_col = list(zip(seps, seps[1:]))
    if "date" not in idx or len(bands_col) <= max(idx.values()):
        return []
    words = page.get_text("words")
    rows = []
    for a, b in bands:
        if axis == "y":
            row = [w for w in words if a <= (w[1] + w[3]) / 2 <= b]
        else:
            row = [w for w in words if a <= (w[0] + w[2]) / 2 <= b]
        if not row:
            continue
        cells = {}
        for word in row:
            coord = (word[0] + word[2]) / 2 if axis == "y" else (word[1] + word[3]) / 2
            for index, (c0, c1) in enumerate(bands_col):
                if c0 <= coord <= c1:
                    cells.setdefault(index, []).append(word[4])
                    break

        def cell(name):
            return cells.get(idx.get(name, -1), [])

        date = next((t for t in cell("date") if DATE_RE.match(t)), None)
        if not date:
            continue
        card = next((c for c in CARD_RE.findall(" ".join(w[4] for w in row)) if c[0] == "6"), None)
        time_text = next((t for t in cell("time") if re.match(r"^\d{1,2}:\d{2}", norm(t))), None)
        if not time_text:
            time_text = next((t for t in (w[4] for w in row)
                              if re.match(r"^\d{1,2}:\d{2}:\d{2}$", norm(t))), None)
        rows.append({
            "key": f"{page.number + 1}:{int(round(a * 10))}",
            "page": page.number + 1,
            "date": date,
            "time": norm(time_text) if time_text else None,
            "row_no": to_amount((cell("row") or [""])[0]),
            "deposit": to_amount((cell("deposit") or ["0"])[0]) or 0,
            "withdraw": to_amount((cell("withdraw") or ["0"])[0]) or 0,
            "balance": to_amount((cell("balance") or [""])[0]),
            "card": card,
            "desc": norm(" ".join(cell("desc")))[:120] or None,
            "text": norm(" ".join(w[4] for w in row))[:400],
        })
    return rows


def _chain(rows):
    """Mark rows consistent with the running balance in the given order."""
    previous = None
    for item in rows:
        item["ok"] = None
        balance = item.get("balance")
        if previous is not None and balance is not None:
            item["ok"] = abs(previous + item["deposit"] - item["withdraw"] - balance) <= 1
        if balance is not None:
            previous = balance
    return rows


def _rate(rows):
    checked = [r for r in rows if r["ok"] is not None]
    return sum(1 for r in checked if r["ok"]) / len(checked) if checked else 0.0


def validate(rows):
    """Check the balance chain; statements may be listed oldest-first or newest-first."""
    forward = _rate(_chain(list(rows)))
    backward = _rate(_chain(list(reversed(rows))))
    return _chain(rows) if forward >= backward else _chain(list(reversed(rows)))


def page_rows(page, coords):
    """Rows of one page, with the deposit column pinned next to withdraw."""
    axis, _, _, _, _ = layout(page)
    seps = column_seps(page, axis)
    idx = to_indices(coords, seps)
    # The deposit column always sits directly beside withdraw, and its header text
    # bleeds into the neighbouring cell on rotated layouts, so pin it geometrically.
    if "withdraw" in idx:
        taken = {v for k, v in idx.items() if k != "deposit"}
        for candidate in (idx["withdraw"] - 1, idx["withdraw"] + 1):
            if 0 <= candidate < len(seps) - 1 and candidate not in taken:
                idx["deposit"] = candidate
                break
    return validate(_parse(page, axis, idx, seps))


def document_rows(doc):
    """All transactions of a statement, with a document-wide column map."""
    best = ((-1, 0.0, 0), None, None)
    for pno in range(min(doc.page_count, 12)):
        page = doc[pno]
        axis, _, _, _, _ = layout(page)
        seps = column_seps(page, axis)
        cols = label_columns(page, axis, seps)
        if len(cols) < 5:
            continue
        rows = _parse(page, axis, to_indices(cols, seps), seps)
        checked = [r for r in validate(rows) if r["ok"] is not None]
        rate = sum(1 for r in checked if r["ok"]) / len(checked) if checked else 0.0
        score = (1 if rows else 0, round(rate, 3), len(rows))
        if score > best[0]:
            best = (score, axis, cols)
    if not best[1]:
        return None, [], 0.0
    coords = best[2]
    rows = []
    for pno in range(doc.page_count):
        rows += page_rows(doc[pno], coords)
    checked = [r for r in rows if r["ok"] is not None]
    rate = sum(1 for r in checked if r["ok"]) / len(checked) if checked else 0.0
    return best[1], rows, rate
