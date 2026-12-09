"""Real image search with provenance.

Only public APIs are used. Attribution fields are copied verbatim from the
upstream response; nothing is invented. When the upstream omits a license or
author, the image is returned with verified=false and an explicit note.
"""

from __future__ import annotations

import html
import re
from datetime import datetime, timezone
from typing import Any

import httpx

from ..config import HTTP_TIMEOUT, USER_AGENT
from . import ProviderUnavailable

_TAG_RE = re.compile(r"<[^>]+>")
_WS_RE = re.compile(r"\s+")


def _clean(value: Any) -> str:
    if value is None:
        return ""
    text = html.unescape(_TAG_RE.sub(" ", str(value)))
    return _WS_RE.sub(" ", text).strip()


def _stamp() -> str:
    return datetime.now(timezone.utc).date().isoformat()


def search_wikimedia(query: str, limit: int = 6) -> list[dict[str, Any]]:
    params = {
        "action": "query",
        "format": "json",
        "generator": "search",
        "gsrsearch": f"{query} filetype:bitmap",
        "gsrnamespace": "6",
        "gsrlimit": str(limit),
        "prop": "imageinfo",
        "iiprop": "url|size|mime|extmetadata",
        "iiurlwidth": "900",
    }
    with httpx.Client(timeout=HTTP_TIMEOUT, headers={"User-Agent": USER_AGENT}) as client:
        response = client.get("https://commons.wikimedia.org/w/api.php", params=params)
        response.raise_for_status()
        payload = response.json()

    results: list[dict[str, Any]] = []
    for page in (payload.get("query", {}).get("pages") or {}).values():
        info = (page.get("imageinfo") or [{}])[0]
        mime = info.get("mime", "")
        if not mime.startswith("image/") or mime == "image/svg+xml":
            continue
        meta = info.get("extmetadata", {})
        license_name = _clean(meta.get("LicenseShortName", {}).get("value"))
        license_url = _clean(meta.get("LicenseUrl", {}).get("value"))
        author = _clean(meta.get("Artist", {}).get("value"))
        credit = _clean(meta.get("Credit", {}).get("value"))
        description = _clean(meta.get("ImageDescription", {}).get("value"))
        verified = bool(license_name and (author or credit))
        results.append(
            {
                "kind": "searched",
                "title": _clean(meta.get("ObjectName", {}).get("value")) or _clean(page.get("title", "")).removeprefix("File:"),
                "url": info.get("url", ""),
                "thumb_url": info.get("thumburl") or info.get("url", ""),
                "page_url": info.get("descriptionurl", ""),
                "site": "Wikimedia Commons",
                "author": author or credit,
                "license": license_name,
                "license_url": license_url,
                "retrieved_at": _stamp(),
                "verified": verified,
                "note": "" if verified else "منبع اصلی تصویر تأیید نشده است.",
                "description": description,
            }
        )
    return results


def search_openverse(query: str, limit: int = 6) -> list[dict[str, Any]]:
    params = {"q": query, "page_size": str(limit)}
    with httpx.Client(timeout=HTTP_TIMEOUT, headers={"User-Agent": USER_AGENT}) as client:
        response = client.get("https://api.openverse.org/v1/images/", params=params)
        response.raise_for_status()
        payload = response.json()

    results: list[dict[str, Any]] = []
    for item in payload.get("results", []):
        license_name = _clean(item.get("license"))
        if license_name:
            license_name = license_name.upper()
            if item.get("license_version"):
                license_name = f"{license_name} {item['license_version']}"
        author = _clean(item.get("creator"))
        verified = bool(license_name and author)
        results.append(
            {
                "kind": "searched",
                "title": _clean(item.get("title")) or "بدون عنوان",
                "url": item.get("url", ""),
                "thumb_url": item.get("thumbnail") or item.get("url", ""),
                "page_url": item.get("foreign_landing_url", ""),
                "site": _clean(item.get("source")) or "Openverse",
                "author": author,
                "license": license_name,
                "license_url": item.get("license_url", ""),
                "retrieved_at": _stamp(),
                "verified": verified,
                "note": "" if verified else "منبع اصلی تصویر تأیید نشده است.",
                "description": "",
            }
        )
    return results


def search_images(query: str, limit: int = 6, source: str = "auto") -> dict[str, Any]:
    query = query.strip()
    if not query:
        raise ValueError("query is required")
    limit = max(1, min(limit, 20))
    errors: list[str] = []
    results: list[dict[str, Any]] = []

    order = ["wikimedia", "openverse"] if source in ("auto", "") else [source]
    for provider in order:
        try:
            if provider == "wikimedia":
                results.extend(search_wikimedia(query, limit))
            elif provider == "openverse":
                results.extend(search_openverse(query, limit))
            else:
                raise ValueError(f"unknown source: {provider}")
        except Exception as exc:  # network failures are reported, not hidden
            errors.append(f"{provider}: {type(exc).__name__}")
        if len(results) >= limit:
            break

    if not results and errors:
        raise ProviderUnavailable("جست‌وجوی تصویر در دسترس نبود (" + ", ".join(errors) + ")")

    seen: set[str] = set()
    unique: list[dict[str, Any]] = []
    for image in results:
        key = image.get("url", "")
        if key and key not in seen:
            seen.add(key)
            unique.append(image)
    return {"query": query, "count": len(unique[:limit]), "results": unique[:limit], "errors": errors}
