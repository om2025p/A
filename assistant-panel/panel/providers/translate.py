"""Optional translation adapter.

By design the conversation agent performs translation in chat and publishes a
bilingual document; the panel is the presentation and review surface. An
external translation service can be plugged in through environment variables
without touching the rest of the codebase.
"""

from __future__ import annotations

from typing import Any

import httpx

from ..config import HTTP_TIMEOUT, TRANSLATE_KEY, TRANSLATE_URL, USER_AGENT
from . import ProviderUnavailable

DISABLED_REASON = (
    "ترجمه خودکار درون پنل فعال نیست: کلید سرویس ترجمه تنظیم نشده است. "
    "در معماری این پروژه ترجمه در چت توسط عامل انجام می‌شود و نتیجه به‌صورت دوزبانه در پنل منتشر می‌گردد."
)


def is_configured() -> bool:
    return bool(TRANSLATE_URL and TRANSLATE_KEY)


def translate(text: str, source_lang: str = "en", target_lang: str = "fa") -> dict[str, Any]:
    if not is_configured():
        raise ProviderUnavailable(DISABLED_REASON)
    headers = {"Authorization": f"Bearer {TRANSLATE_KEY}", "User-Agent": USER_AGENT}
    body = {"text": text, "source_lang": source_lang, "target_lang": target_lang}
    with httpx.Client(timeout=HTTP_TIMEOUT, headers=headers) as client:
        response = client.post(TRANSLATE_URL, json=body)
        response.raise_for_status()
        payload = response.json()
    translated = payload.get("translation") or payload.get("text")
    if not translated:
        raise ProviderUnavailable("پاسخ سرویس ترجمه قابل خواندن نبود")
    return {"translation": translated, "provider": payload.get("provider", "external")}
