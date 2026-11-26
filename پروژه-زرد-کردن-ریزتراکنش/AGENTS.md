# AGENTS.md

## What this repo is

`app/` is a local panel for Iranian bank statements (PDF): pick transaction days,
highlight their rows in yellow, export high-resolution PNGs (ZIP) and a single PDF.

## Run

```bash
pip install pymupdf numpy          # only dependencies
python3 "پروژه-زرد-کردن-ریزتراکنش/app/server.py"              # http://127.0.0.1:12000
```

Access requires the access key (query `?k=...`); it is read from
`/workspace/tools/.upload_key` (override with `PANEL_KEY_FILE`).

## Layout

- `app/pdf_highlight.py` — parsing + rendering engine (no web code).
  - `scan(path)` — per-page date inventory plus parsed transaction rows
  - `document_rows(doc)` — all rows with a document-wide column map
  - `row_rects(page, dates)` — rectangles of rows belonging to given days
  - `render(page, rects, dpi)` — RGB pixmap with yellow multiply applied
  - `export(...)` — PNGs + ZIP + PDF, with progress callback
- `app/server.py` — stdlib HTTP server: `/api/files`, `/api/scan`, `/api/preview`,
  `/api/export` (+ `/api/job/<id>`), `/api/download`, `/api/upload`, `/api/delete`.
- `app/static/index.html` — single-page UI (no build step).

## Non-obvious invariants (do not "simplify" these away)

- Highlighting is raster (pixel multiply), not vector: the statement pages carry an
  opaque white background, so shapes drawn behind content stay invisible, and
  highlight annotations end up misplaced on `/Rotate 90` pages.
- Row axis is detected per page: rows stacked along **y** (Crystal Reports) or along
  **x** (JasperReports, rotated). Detection scores which axis puts date cells inside
  distinct rule-line bands.
- Table spans use **medians** of rule-line extents (header blocks add stray rules),
  clamped to `page.mediabox` — never `page.rect`, which is rotation-dependent.
- Text coordinates come from `page.get_text("words")` in unrotated space; the render
  matrix is `page.rotation_matrix * scale`.
- A date counts as a transaction only if it falls inside a rule-line band, which is
  what filters out header dates like "تاریخ دریافت صورتحساب".

## Transaction parsing (card / amount columns)

- Column identity comes from the header labels mapped onto the rule-line bands; the
  reference page is the one whose parse yields the best accounting agreement.
- The deposit column is pinned one band beside withdraw: on rotated layouts the header
  text bleeds into the neighbouring cell (`سند(واریز`), which mislabels it otherwise.
- Card numbers are accepted only when 16 digits start with `6` (Iranian BIN); other
  16-digit runs are reference numbers (BlueBank reports IBAN/shaba instead of cards).
- `validate()` checks `prev ± amount == balance`; statements listed newest-first are
  detected by scoring both directions. Rows that fail are flagged `ok: False` and the
  panel marks them with ⚠ — never trust those amounts silently.

## Documentation map

- `docs/01-user-guide.md` — end-user flow (days tab, transactions tab, export, WhatsApp)
- `docs/02-architecture.md` — components, data flow, storage, security model
- `docs/03-algorithm.md` — row-axis detection, column mapping, multiply rendering, validation
- `docs/04-api.md` — every endpoint with curl examples and error codes
- `docs/05-accuracy.md` — measured accuracy per bank; keep these numbers in sync with tests
- `docs/06-deployment.md`, `docs/07-troubleshooting.md`, `docs/08-changelog.md`
- When behaviour changes, update the matching doc *and* `docs/08-changelog.md` in the same commit.

## Free search

- Every row carries `text` (normalised, 400 chars) so card / shaba / name / amount
  searches work even when the card column is empty (BlueBank).
- Matching tiers in `static/index.html::matchesFree`: text substring → long numeric
  token (>=12 digits) → exact number → numeric substring.
- Rows matched via text rather than the card column show the «در متن» chip.
- Bump the `scanN_` cache prefix in `server.py` whenever the row schema changes.

## برنامه اندروید (android/)

- `android/engine/` موتور الگوریتم است و **نباید** به pdfbox وابسته شود (فقط `PageReader`).
- `android/app/.../AndroidPdf.kt` پل pdfbox-android است؛ بسته‌ها `com.tom_roush.*` و نقاط `android.graphics.PointF`.
- `android/enginejvm/` همان موتور را با Apache PDFBox (`org.apache.*`) روی JVM تست می‌کند؛ اعداد مرجع: کشاورزی ۷۷۲ سطر، بلوبانک ۱۳۶۶ سطر.
- بیلد: `JAVA_HOME=jdk17 ANDROID_HOME=sdk gradle :app:assembleDebug` (Gradle 8.7، AGP 8.5، Kotlin 1.9.24، compileSdk 34).
