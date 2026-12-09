"""Data contracts for panel content.

Validation is deliberately strict about provenance: an image must carry a
verification flag, and unverified images are forced to say so in the UI.
"""

from __future__ import annotations

from typing import Any, Literal

from pydantic import BaseModel, ConfigDict, Field, field_validator

UNVERIFIED_NOTE = "منبع اصلی تصویر تأیید نشده است."
GENERATED_LABEL = "تولیدشده با هوش مصنوعی"

ContentKind = Literal["article", "translation", "gallery", "book", "comparison", "research"]
ContentStatus = Literal["draft", "generating", "complete", "error"]
ImageKind = Literal["searched", "generated", "diagram"]
BlockType = Literal[
    "heading",
    "paragraph",
    "list",
    "table",
    "image",
    "gallery",
    "diagram",
    "callout",
    "quote",
    "bilingual",
    "glossary",
    "analysis",
    "sources",
    "files",
    "divider",
]


class ImageRef(BaseModel):
    model_config = ConfigDict(extra="allow")

    kind: ImageKind = "searched"
    title: str = ""
    url: str = ""
    thumb_url: str = ""
    source_url: str = ""
    page_url: str = ""
    site: str = ""
    author: str = ""
    license: str = ""
    license_url: str = ""
    retrieved_at: str = ""
    verified: bool = False
    note: str = ""
    alt: str = ""
    animated: bool = False
    compact: bool = False


def normalize_image(data: dict[str, Any]) -> dict[str, Any]:
    """Force honest provenance fields before a document is stored."""
    out = dict(data)
    if out.get("kind") == "generated":
        out["label"] = GENERATED_LABEL
    if not out.get("verified"):
        out["verified"] = False
        out["note"] = UNVERIFIED_NOTE
    return out


class Source(BaseModel):
    model_config = ConfigDict(extra="allow")

    title: str = ""
    url: str = ""
    publisher: str = ""
    accessed: str = ""
    note: str = ""


class Block(BaseModel):
    model_config = ConfigDict(extra="allow")

    type: BlockType
    text: str | None = None
    level: int | None = None
    id: str | None = None
    items: list[Any] | None = None
    ordered: bool | None = None
    caption: str | None = None
    headers: list[str] | None = None
    rows: list[Any] | None = None
    image: ImageRef | None = None
    images: list[ImageRef] | None = None
    svg: str | None = None
    svg_mobile: str | None = None
    note: str | None = None
    variant: str | None = None
    title: str | None = None
    cite: str | None = None

    @field_validator("svg", "svg_mobile")
    @classmethod
    def only_safe_svg(cls, value: str | None) -> str | None:
        if value is None:
            return None
        lowered = value.lower()
        if "<script" in lowered or "javascript:" in lowered or "onload=" in lowered:
            raise ValueError("SVG contains active content")
        if "<svg" not in lowered:
            raise ValueError("SVG block must contain an <svg> element")
        return value


class ContentIn(BaseModel):
    model_config = ConfigDict(extra="forbid")

    id: str | None = None
    conversation_id: str
    kind: ContentKind
    title: str
    subtitle: str | None = None
    lang: str = "fa"
    status: ContentStatus = "complete"
    blocks: list[Block] = Field(default_factory=list)
    sources: list[Source] = Field(default_factory=list)
    images: list[ImageRef] = Field(default_factory=list)
    meta: dict[str, Any] = Field(default_factory=dict)

    @field_validator("id")
    @classmethod
    def slug(cls, value: str | None) -> str | None:
        if value is None:
            return None
        cleaned = "".join(ch for ch in value if ch.isalnum() or ch in "-_")
        if not cleaned:
            raise ValueError("id must contain letters, digits, - or _")
        return cleaned

    @field_validator("conversation_id")
    @classmethod
    def conversation_slug(cls, value: str) -> str:
        cleaned = "".join(ch for ch in value if ch.isalnum() or ch in "-_")
        if not cleaned:
            raise ValueError("conversation_id must contain letters, digits, - or _")
        return cleaned


class ContentPatch(BaseModel):
    model_config = ConfigDict(extra="forbid")

    title: str | None = None
    subtitle: str | None = None
    status: ContentStatus | None = None
    blocks: list[Block] | None = None
    append_blocks: list[Block] | None = None
    sources: list[Source] | None = None
    images: list[ImageRef] | None = None
    meta: dict[str, Any] | None = None


class NoteIn(BaseModel):
    text: str = Field(min_length=1, max_length=20000)
    anchor: str | None = None


class TranslateIn(BaseModel):
    text: str
    source_lang: str = "en"
    target_lang: str = "fa"


class ImageGenIn(BaseModel):
    prompt: str
    size: str = "1024x1024"
