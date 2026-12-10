from __future__ import annotations

import time
from concurrent.futures import ThreadPoolExecutor
from typing import Any

import httpx
from fastapi import Depends, FastAPI, Header, HTTPException, Query
from fastapi.responses import FileResponse, HTMLResponse, JSONResponse, Response
from fastapi.staticfiles import StaticFiles

from . import export, snapshot, store
from .config import STATIC_DIR, USER_AGENT, WRITE_TOKEN
from .models import ContentIn, ContentPatch, ImageGenIn, NoteIn, TranslateIn
from .providers import ProviderUnavailable, books, imagegen, images, translate

app = FastAPI(title="پنل دانش", version="1.0.0", docs_url="/api/docs", redoc_url=None)
app.mount("/static", StaticFiles(directory=STATIC_DIR), name="static")


@app.middleware("http")
async def no_store_dynamic(request, call_next):
    response = await call_next(request)
    path = request.url.path
    if path.startswith(("/api/", "/v/", "/c/", "/e/")) or path in ("/", "/e", "/exports"):
        response.headers["Cache-Control"] = "no-store"
    return response


store.init_db()
snapshot.restore_missing()

_STATUS_CACHE: dict[str, Any] = {"at": 0.0, "payload": None}


def require_write_token(x_panel_token: str | None = Header(default=None)) -> None:
    if WRITE_TOKEN and x_panel_token != WRITE_TOKEN:
        raise HTTPException(status_code=401, detail="توکن نوشتن پنل نامعتبر است")


def _probe(name: str, url: str) -> dict[str, Any]:
    started = time.perf_counter()
    try:
        with httpx.Client(timeout=8, headers={"User-Agent": USER_AGENT}) as client:
            response = client.get(url)
        ok = response.status_code < 400
        return {
            "name": name,
            "ok": ok,
            "status": response.status_code,
            "ms": round((time.perf_counter() - started) * 1000),
        }
    except Exception as exc:
        return {
            "name": name,
            "ok": False,
            "status": None,
            "ms": round((time.perf_counter() - started) * 1000),
            "error": type(exc).__name__,
        }


@app.get("/api/status")
def status() -> dict[str, Any]:
    if _STATUS_CACHE["payload"] and time.time() - _STATUS_CACHE["at"] < 60:
        return _STATUS_CACHE["payload"]

    probes = [
        ("Wikimedia Commons", "https://commons.wikimedia.org/w/api.php?action=query&meta=siteinfo&format=json"),
        ("Openverse", "https://api.openverse.org/v1/images/?q=test&page_size=1"),
        ("Open Library", "https://openlibrary.org/search.json?q=test&limit=1&fields=key"),
    ]
    with ThreadPoolExecutor(max_workers=3) as pool:
        results = list(pool.map(lambda p: _probe(*p), probes))

    payload = {
        "providers": results,
        "capabilities": [
            {
                "id": "image-search",
                "title": "جست‌وجوی تصویر با منبع",
                "enabled": any(r["ok"] for r in results if r["name"] in ("Wikimedia Commons", "Openverse")),
                "reason": "" if any(r["ok"] for r in results[:2]) else "سرویس تصویر در دسترس نیست",
            },
            {
                "id": "book-research",
                "title": "پژوهش کتاب",
                "enabled": results[2]["ok"],
                "reason": "" if results[2]["ok"] else "Open Library در دسترس نیست",
            },
            {
                "id": "image-generation",
                "title": "تولید تصویر با هوش مصنوعی",
                "enabled": imagegen.is_configured(),
                "reason": "" if imagegen.is_configured() else imagegen.DISABLED_REASON,
            },
            {
                "id": "translation",
                "title": "ترجمه خودکار درون پنل",
                "enabled": translate.is_configured(),
                "reason": "" if translate.is_configured() else translate.DISABLED_REASON,
            },
        ],
        "write_protected": bool(WRITE_TOKEN),
        "checked_at": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
    }
    _STATUS_CACHE.update(at=time.time(), payload=payload)
    return payload


@app.get("/api/conversations")
def conversations() -> dict[str, Any]:
    return {"conversations": store.list_conversations()}


@app.get("/api/conversations/{conversation_id}/contents")
def conversation_contents(conversation_id: str) -> dict[str, Any]:
    return {"contents": store.list_contents(conversation_id)}


@app.get("/api/contents")
def contents(conversation_id: str | None = None) -> dict[str, Any]:
    return {"contents": store.list_contents(conversation_id)}


@app.get("/api/contents/{content_id}")
def content_detail(content_id: str) -> dict[str, Any]:
    doc = store.get_content(content_id)
    if not doc:
        raise HTTPException(status_code=404, detail="محتوا پیدا نشد")
    return {"content": doc, "notes": store.list_notes(content_id), "versions": store.list_versions(content_id)}


@app.post("/api/contents", dependencies=[Depends(require_write_token)])
def create_content(payload: ContentIn) -> dict[str, Any]:
    doc = store.upsert_content(payload.model_dump(exclude_none=True))
    return {"content": doc}


@app.patch("/api/contents/{content_id}", dependencies=[Depends(require_write_token)])
def update_content(content_id: str, payload: ContentPatch) -> dict[str, Any]:
    doc = store.patch_content(content_id, payload.model_dump(exclude_none=True))
    if not doc:
        raise HTTPException(status_code=404, detail="محتوا پیدا نشد")
    return {"content": doc}


@app.delete("/api/contents/{content_id}", dependencies=[Depends(require_write_token)])
def remove_content(content_id: str) -> dict[str, Any]:
    if not store.delete_content(content_id):
        raise HTTPException(status_code=404, detail="محتوا پیدا نشد")
    return {"deleted": content_id}


@app.get("/api/contents/{content_id}/versions")
def versions(content_id: str) -> dict[str, Any]:
    return {"versions": store.list_versions(content_id)}


@app.get("/api/contents/{content_id}/versions/{version}")
def version_detail(content_id: str, version: int) -> dict[str, Any]:
    doc = store.get_content_at(content_id, version)
    if not doc:
        raise HTTPException(status_code=404, detail="نسخه پیدا نشد")
    return {"content": doc}


@app.get("/api/contents/{content_id}/notes")
def notes(content_id: str) -> dict[str, Any]:
    return {"notes": store.list_notes(content_id)}


@app.post("/api/contents/{content_id}/notes", dependencies=[Depends(require_write_token)])
def add_note(content_id: str, payload: NoteIn) -> dict[str, Any]:
    if not store.get_content(content_id):
        raise HTTPException(status_code=404, detail="محتوا پیدا نشد")
    return {"note": store.add_note(content_id, payload.text, payload.anchor)}


@app.delete("/api/notes/{note_id}", dependencies=[Depends(require_write_token)])
def remove_note(note_id: int) -> dict[str, Any]:
    if not store.delete_note(note_id):
        raise HTTPException(status_code=404, detail="یادداشت پیدا نشد")
    return {"deleted": note_id}


@app.get("/api/images/search")
def image_search(
    q: str = Query(min_length=1),
    limit: int = Query(default=6, ge=1, le=20),
    source: str = Query(default="auto"),
) -> dict[str, Any]:
    try:
        return images.search_images(q, limit, source)
    except ProviderUnavailable as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc


@app.get("/api/books/search")
def book_search(q: str = Query(min_length=1), limit: int = Query(default=5, ge=1, le=10)) -> dict[str, Any]:
    try:
        return books.search_books(q, limit)
    except ProviderUnavailable as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc


@app.post("/api/images/generate", dependencies=[Depends(require_write_token)])
def image_generate(payload: ImageGenIn) -> dict[str, Any]:
    try:
        return {"image": imagegen.generate(payload.prompt, payload.size)}
    except ProviderUnavailable as exc:
        return JSONResponse(status_code=501, content={"detail": str(exc), "enabled": False})


@app.post("/api/translate", dependencies=[Depends(require_write_token)])
def do_translate(payload: TranslateIn) -> dict[str, Any]:
    try:
        return translate.translate(payload.text, payload.source_lang, payload.target_lang)
    except ProviderUnavailable as exc:
        return JSONResponse(status_code=501, content={"detail": str(exc), "enabled": False})


@app.get("/healthz")
def healthz() -> dict[str, str]:
    return {"status": "ok"}


def _page() -> FileResponse:
    return FileResponse(STATIC_DIR / "index.html")


@app.get("/")
def index() -> FileResponse:
    return _page()


@app.get("/library")
def library_page() -> FileResponse:
    return FileResponse(STATIC_DIR / "index.html")


@app.get("/c/{conversation_id}")
def conversation_page(conversation_id: str) -> FileResponse:
    return _page()


@app.get("/e", response_class=HTMLResponse)
@app.get("/e/", response_class=HTMLResponse)
@app.get("/exports", response_class=HTMLResponse)
def export_index() -> HTMLResponse:
    contents = store.list_contents()
    page = export.render_index_page(
        contents,
        panel_assets=True,
        asset_prefix="/static/",
        home_url="/",
        zip_url="/e/site.zip",
    )
    return HTMLResponse(page)


@app.get("/e/site.zip")
def export_site_zip() -> Response:
    data = export.build_site_zip(store.list_contents())
    return Response(
        content=data,
        media_type="application/zip",
        headers={"Content-Disposition": 'attachment; filename="panel-web-export.zip"'},
    )


@app.get("/e/{content_id}/download.zip")
def export_article_zip(content_id: str) -> Response:
    doc = store.get_content(content_id)
    if not doc:
        raise HTTPException(status_code=404, detail="محتوا پیدا نشد")
    data = export.build_article_zip(doc)
    return Response(
        content=data,
        media_type="application/zip",
        headers={"Content-Disposition": f'attachment; filename="{doc["id"]}.zip"'},
    )


@app.get("/e/{content_id}", response_class=HTMLResponse)
def export_content_page(content_id: str) -> HTMLResponse:
    doc = store.get_content(content_id)
    if not doc:
        raise HTTPException(status_code=404, detail="محتوا پیدا نشد")
    conversations = {item["id"]: item.get("title", "") for item in store.list_conversations()}
    page = export.render_article_page(
        doc,
        panel_assets=True,
        home_url="/",
        all_url="/e/",
        zip_url=f"/e/{doc['id']}/download.zip",
        conversation_title=conversations.get(doc.get("conversation_id"), ""),
    )
    return HTMLResponse(page)


@app.get("/v/{content_id}")
def content_page(content_id: str) -> FileResponse:
    return _page()
