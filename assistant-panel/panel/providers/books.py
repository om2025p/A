"""Book research through Open Library.

Only metadata that the API actually returns is exposed. Missing fields stay
empty; the panel never guesses a page count, table of contents or license.
"""

from __future__ import annotations

from typing import Any

import httpx

from ..config import HTTP_TIMEOUT, USER_AGENT
from . import ProviderUnavailable

FIELDS = (
    "key,title,author_name,first_publish_year,publisher,number_of_pages_median,"
    "subject,edition_count,ebook_access,has_fulltext,language,cover_i,isbn"
)

ACCESS_FA = {
    "public": "دسترسی کامل عمومی (اسکن آزاد)",
    "borrowable": "قابل امانت در کتابخانه اینترنتی",
    "printdisabled": "محدود به دسترس‌پذیری چاپی",
    "no_ebook": "نسخه الکترونیکی آزاد ندارد",
    "unknown": "وضعیت دسترسی نامشخص",
}

COPYRIGHT_NOTE = (
    "وضعیت حق نشر پیش از هر استفاده‌ای باید بررسی شود. این پنل هیچ لینک دانلود غیرمجاز ارائه نمی‌کند."
)


def _access(book: dict[str, Any]) -> tuple[str, str]:
    raw = (book.get("ebook_access") or "unknown").lower()
    return raw, ACCESS_FA.get(raw, ACCESS_FA["unknown"])


def search_books(query: str, limit: int = 6, with_details: bool = True) -> dict[str, Any]:
    query = query.strip()
    if not query:
        raise ValueError("query is required")
    limit = max(1, min(limit, 10))

    params = {"q": query, "limit": str(limit), "fields": FIELDS}
    try:
        with httpx.Client(timeout=HTTP_TIMEOUT, headers={"User-Agent": USER_AGENT}) as client:
            response = client.get("https://openlibrary.org/search.json", params=params)
            response.raise_for_status()
            payload = response.json()
    except Exception as exc:
        raise ProviderUnavailable(f"Open Library در دسترس نبود ({type(exc).__name__})") from exc

    results: list[dict[str, Any]] = []
    for book in payload.get("docs", []):
        access_raw, access_fa = _access(book)
        key = book.get("key", "")
        item: dict[str, Any] = {
            "key": key,
            "title": book.get("title", ""),
            "authors": book.get("author_name", []),
            "first_publish_year": book.get("first_publish_year"),
            "publishers": (book.get("publisher") or [])[:5],
            "pages": book.get("number_of_pages_median"),
            "subjects": (book.get("subject") or [])[:10],
            "edition_count": book.get("edition_count"),
            "languages": (book.get("language") or [])[:5],
            "ebook_access": access_raw,
            "access_status": access_fa,
            "has_fulltext": bool(book.get("has_fulltext")),
            "work_url": f"https://openlibrary.org{key}" if key else "",
            "cover_url": (
                f"https://covers.openlibrary.org/b/id/{book['cover_i']}-L.jpg"
                if book.get("cover_i")
                else ""
            ),
            "description": "",
            "table_of_contents": [],
            "copyright_note": COPYRIGHT_NOTE,
            "source": "Open Library",
        }
        if with_details and key:
            _enrich(item, key)
        results.append(item)

    return {"query": query, "count": len(results), "results": results}


def _enrich(item: dict[str, Any], key: str) -> None:
    try:
        with httpx.Client(timeout=HTTP_TIMEOUT, headers={"User-Agent": USER_AGENT}) as client:
            response = client.get(f"https://openlibrary.org{key}.json")
            response.raise_for_status()
            work = response.json()
    except Exception:
        return
    description = work.get("description")
    if isinstance(description, dict):
        description = description.get("value")
    if description:
        item["description"] = str(description)[:2000]
    toc = work.get("table_of_contents")
    if isinstance(toc, list):
        item["table_of_contents"] = [
            entry.get("title") if isinstance(entry, dict) else str(entry) for entry in toc
        ][:60]
