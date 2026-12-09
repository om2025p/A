"""Image generation adapter.

Disabled unless IMAGE_GEN_URL and IMAGE_GEN_KEY are configured on the server.
The panel never fakes a generated image and always labels one.
"""

from __future__ import annotations

from datetime import datetime, timezone
from typing import Any

import httpx

from ..config import HTTP_TIMEOUT, IMAGE_GEN_KEY, IMAGE_GEN_URL, USER_AGENT
from . import ProviderUnavailable

DISABLED_REASON = (
    "تولید تصویر در این نصب فعال نیست: کلید سرویس تصویر تنظیم نشده است. "
    "تا آن زمان فقط تصاویر جست‌وجوشده دارای منبع و نمودارهای توضیحی نمایش داده می‌شود."
)


def is_configured() -> bool:
    return bool(IMAGE_GEN_URL and IMAGE_GEN_KEY)


def generate(prompt: str, size: str = "1024x1024") -> dict[str, Any]:
    if not is_configured():
        raise ProviderUnavailable(DISABLED_REASON)
    headers = {"Authorization": f"Bearer {IMAGE_GEN_KEY}", "User-Agent": USER_AGENT}
    with httpx.Client(timeout=HTTP_TIMEOUT * 2, headers=headers) as client:
        response = client.post(IMAGE_GEN_URL, json={"prompt": prompt, "size": size, "n": 1})
        response.raise_for_status()
        payload = response.json()
    try:
        url = payload["data"][0]["url"]
    except (KeyError, IndexError, TypeError) as exc:
        raise ProviderUnavailable("پاسخ سرویس تولید تصویر قابل خواندن نبود") from exc
    return {
        "kind": "generated",
        "label": "تولیدشده با هوش مصنوعی",
        "title": prompt[:120],
        "url": url,
        "thumb_url": url,
        "site": "سرویس تولید تصویر",
        "author": "مدل تولید تصویر",
        "license": "",
        "license_url": "",
        "retrieved_at": datetime.now(timezone.utc).date().isoformat(),
        "verified": True,
        "note": "این تصویر با هوش مصنوعی تولید شده و سند تاریخی، علمی یا واقعی نیست.",
    }
