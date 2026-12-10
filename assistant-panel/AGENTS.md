# AGENTS.md — assistant-panel

## Scope

This directory is an independent Persian RTL knowledge panel. Never modify the
Android messenger project outside `assistant-panel/`.

## Run and test

```bash
cd assistant-panel
pip install -r requirements.txt
python -m panel.seed                 # live public sources; replaces demo docs
python -m uvicorn panel.app:app --host 0.0.0.0 --port 12000
python -m pytest -q                  # uses a temporary SQLite database
```

`panel/seed.py` calls Wikimedia Commons, Openverse and Open Library at runtime.
It fails loudly instead of inventing metadata. Do not run it against a database
whose version history or notes must be preserved: it deletes and republishes the
five demo documents.

## Conventions

- FastAPI + SQLite + plain HTML/CSS/JS. No build step and no frontend framework.
- Content is structured as blocks validated by `panel/models.py`. Extend the
  Pydantic models and `renderBlocks` in `static/app.js` together.
- Use local Vazirmatn files in `static/fonts/`; do not add a CDN font.
- Bump every `?v=` in `static/index.html` after changing CSS, JS or fonts.
- UI text is Persian and RTL. Source-language columns keep `dir="ltr"`.
- Sources and image provenance must be real. When provenance is incomplete,
  render `.unverified-badge` instead of claiming verification.
- The status endpoint may report a provider unavailable; the UI must show the
  reason and must not substitute mock data.
- Translation is never silent. `openTranslateDialog` exposes a copyable brief;
  the conversation agent translates and republishes with the same content id.
  `meta.translated_from` must be set, and the opening callout must say the
  translation is unofficial and link the original.
- The Bruce article has one sourced image per paragraph, listed in
  `content/bruce_images.json` and copied to `static/media/bruce/`. Do not
  generate replacement art. Each entry must keep title, author, license,
  license URL, source page, original file URL, retrieval date and Persian alt
  text. The article builder is `tools/source_article_images.py`; it removes
  old `concept_visual` diagrams and inserts compact `image` blocks. Some files
  are animated GIFs (`image.animated: true`); print CSS hides the collapsed
  provenance details but images should still render their first frame.
- Live content lives in `data/panel.db`, which is ignored by git. After any
  publish, edit or note change, run `python tools/export_content.py`; this
  writes `content/state.json` with all contents, versions, conversations and
  notes. Commit that file so the panel can restore itself into an empty DB.
- Never commit `data/panel.db`, WAL files or logs; the JSON snapshot is the
  reviewed artifact.

## Print / PDF

- `@page` is A4; `@media print` sets `color-scheme: light` and white
  backgrounds. Keep the light color scheme: `<meta name="color-scheme"
  content="dark light">` otherwise makes Chromium print black page margins.
- Print output must include full source URLs and file URLs (`.src-url`).
- Verify print changes with headless Chromium and inspect the PDF, not only the
  screen:

```bash
chromium --headless=new --disable-gpu --no-sandbox --no-pdf-header-footer \
  --virtual-time-budget=8000 --print-to-pdf=/tmp/check.pdf \
  http://127.0.0.1:12000/v/memory-comparison
```

## Web export

- `panel/export.py` renders standalone reading pages with the panel CSS. Keep
  block rendering in sync with `renderBlocks` in `static/app.js`.
- `/e/<id>` is the live web edition; `/e/<id>/download.zip` is a self-contained
  article bundle; `/e/site.zip` and `tools/export_web.py` build the full site.
- Export pages must copy local media and keep animated GIF bytes unchanged.
- Export pages show sources and image provenance, but no AI-written/translated
  notice at the start or end. Every page ends with the fixed Telegram signature
  from `panel/export.py`.

## Docs

`README.md` covers setup and the feature table. `docs/PLAN.md` is the honest
technical design: keep the real/claimed boundary accurate when capabilities
change.
