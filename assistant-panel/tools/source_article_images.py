#!/usr/bin/env python3
"""Attach one openly licensed image to every paragraph of the Bruce article.

The image files and their provenance are listed in content/bruce_images.json.
Nothing is generated here: files were downloaded from Wikimedia Commons,
Openverse, Rawpixel and Wellcome Collection.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any

HERE = Path(__file__).resolve().parent.parent
MANIFEST = HERE / "content" / "bruce_images.json"

INTRO = (
    "تصویرهای این نسخه از Wikimedia Commons، Openverse، Rawpixel و مجموعه‌های "
    "موزه/کتابخانه با مجوز باز گرفته شده‌اند و چند موردشان GIF متحرک است. "
    "این تصویرها برای نمایش مفهوم انتخاب شده‌اند، نه شاهد تجربی یا بازسازی دقیق "
    "ادعاهای متن. منبع، پدیدآور و مجوز هر تصویر زیر آن آمده است."
)


def image_block(entry: dict[str, Any], number: int) -> dict[str, Any]:
    return {
        "type": "image",
        "caption": f"تصویر {number} — {entry['caption']}",
        "image": {
            "kind": "searched",
            "title": entry["title"],
            "url": entry["file"],
            "thumb_url": entry["file"],
            "source_url": entry["source_url"],
            "page_url": entry["page_url"],
            "site": entry["site"],
            "author": entry["author"],
            "license": entry["license"],
            "license_url": entry["license_url"],
            "retrieved_at": entry["retrieved_at"],
            "verified": entry["verified"],
            "note": entry["note"],
            "alt": entry["alt"],
            "animated": entry["animated"],
            "compact": True,
        },
    }


def build(doc: dict[str, Any], images: list[dict[str, Any]]) -> dict[str, Any]:
    paragraphs = [b for b in doc["blocks"] if b.get("type") == "paragraph"]
    if len(paragraphs) != len(images):
        raise ValueError(f"expected {len(images)} paragraphs, found {len(paragraphs)}")

    blocks: list[dict[str, Any]] = []
    index = 0
    for block in doc["blocks"]:
        if block.get("type") == "diagram" and block.get("concept_visual"):
            continue
        if block.get("type") == "callout" and block.get("variant") == "hypothesis":
            block = {**block, "text": block["text"].split("تصویرهای این نسخه")[0].strip() + " " + INTRO}
        blocks.append(block)
        if block.get("type") == "paragraph":
            blocks.append(image_block(images[index], index + 1))
            index += 1
    out = dict(doc)
    out["blocks"] = blocks
    return out


def main() -> None:
    parser = argparse.ArgumentParser(description="افزودن تصویرهای منبع‌دار به مقاله")
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    doc = json.loads(args.input.read_text(encoding="utf-8"))
    images = json.loads(MANIFEST.read_text(encoding="utf-8"))
    out = build(doc, images)
    args.output.write_text(json.dumps(out, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"wrote {args.output}: {len(out['blocks'])} blocks")


if __name__ == "__main__":
    main()
