#!/usr/bin/env python3
"""Publish content from the chat into the knowledge panel.

Examples
--------
    python tools/publish.py --conversation demo-neuro --kind article \
        --title "..." --file article.json

    python tools/publish.py --conversation demo-neuro --kind article \
        --title "..." --markdown notes.md --status generating

    python tools/publish.py --patch brain-structure --file patch.json

The document format is documented in docs/PLAN.md. When --markdown is used,
headings (## / ###), paragraphs, bullet/numbered lists, tables and blockquotes
are converted to blocks. Anything else becomes a paragraph.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
from pathlib import Path

import httpx

DEFAULT_URL = os.environ.get("PANEL_URL", "http://127.0.0.1:12000")


def markdown_to_blocks(text: str) -> list[dict]:
    blocks: list[dict] = []
    paragraph: list[str] = []
    list_items: list[str] = []
    list_ordered = False

    def flush_paragraph() -> None:
        if paragraph:
            blocks.append({"type": "paragraph", "text": " ".join(paragraph).strip()})
            paragraph.clear()

    def flush_list() -> None:
        if list_items:
            blocks.append({"type": "list", "ordered": list_ordered, "items": list(list_items)})
            list_items.clear()

    lines = text.splitlines()
    index = 0
    while index < len(lines):
        line = lines[index].rstrip()
        stripped = line.strip()
        if not stripped:
            flush_paragraph()
            flush_list()
            index += 1
            continue
        heading = re.match(r"^(#{2,4})\s+(.*)$", stripped)
        if heading:
            flush_paragraph()
            flush_list()
            blocks.append({"type": "heading", "level": len(heading.group(1)), "text": heading.group(2).strip()})
            index += 1
            continue
        bullet = re.match(r"^[-*]\s+(.*)$", stripped)
        numbered = re.match(r"^\d+[.)]\s+(.*)$", stripped)
        if bullet or numbered:
            flush_paragraph()
            if list_items and list_ordered != bool(numbered):
                flush_list()
            list_ordered = bool(numbered)
            list_items.append((bullet or numbered).group(1).strip())
            index += 1
            continue
        if stripped.startswith(">"):
            flush_paragraph()
            flush_list()
            quote_lines = []
            while index < len(lines) and lines[index].strip().startswith(">"):
                quote_lines.append(lines[index].strip().lstrip(">").strip())
                index += 1
            blocks.append({"type": "quote", "text": " ".join(quote_lines)})
            continue
        if stripped.startswith("|") and index + 1 < len(lines) and re.match(r"^\|?[\s:-]+\|", lines[index + 1].strip()):
            flush_paragraph()
            flush_list()
            header = [cell.strip() for cell in stripped.strip("|").split("|")]
            index += 2
            rows = []
            while index < len(lines) and lines[index].strip().startswith("|"):
                rows.append([cell.strip() for cell in lines[index].strip().strip("|").split("|")])
                index += 1
            blocks.append({"type": "table", "headers": header, "rows": rows})
            continue
        paragraph.append(stripped)
        index += 1
    flush_paragraph()
    flush_list()
    return blocks


def post(url: str, path: str, payload: dict, token: str | None) -> dict:
    headers = {"Content-Type": "application/json"}
    if token:
        headers["X-Panel-Token"] = token
    response = httpx.post(url.rstrip("/") + path, json=payload, headers=headers, timeout=60)
    if response.status_code >= 400:
        raise SystemExit(f"خطا {response.status_code}: {response.text[:600]}")
    return response.json()


def main() -> None:
    parser = argparse.ArgumentParser(description="انتشار محتوا در پنل دانش")
    parser.add_argument("--url", default=DEFAULT_URL)
    parser.add_argument("--token", default=os.environ.get("PANEL_WRITE_TOKEN"))
    parser.add_argument("--conversation", default="demo")
    parser.add_argument("--kind", default="article",
                        choices=["article", "translation", "gallery", "book", "comparison", "research"])
    parser.add_argument("--title", default="")
    parser.add_argument("--subtitle", default="")
    parser.add_argument("--id", default=None)
    parser.add_argument("--status", default="complete",
                        choices=["draft", "generating", "complete", "error"])
    parser.add_argument("--file", type=Path, help="فایل JSON سند کامل")
    parser.add_argument("--markdown", type=Path, help="فایل Markdown برای تبدیل به بلوک")
    parser.add_argument("--patch", metavar="CONTENT_ID", help="شناسه محتوایی که باید وصله شود")
    args = parser.parse_args()

    if args.patch:
        if not args.file:
            raise SystemExit("--patch به --file نیاز دارد")
        payload = json.loads(args.file.read_text(encoding="utf-8"))
        result = post(args.url, f"/api/contents/{args.patch}", payload, args.token)
        print(json.dumps(result, ensure_ascii=False, indent=2)[:2000])
        return

    if args.file:
        document = json.loads(args.file.read_text(encoding="utf-8"))
    elif args.markdown:
        document = {
            "conversation_id": args.conversation,
            "kind": args.kind,
            "title": args.title or args.markdown.stem,
            "subtitle": args.subtitle or None,
            "status": args.status,
            "blocks": markdown_to_blocks(args.markdown.read_text(encoding="utf-8")),
        }
    else:
        document = json.load(sys.stdin)

    document.setdefault("conversation_id", args.conversation)
    document.setdefault("kind", args.kind)
    document.setdefault("status", args.status)
    if args.title:
        document["title"] = args.title
    if args.subtitle:
        document["subtitle"] = args.subtitle
    if args.id:
        document["id"] = args.id
    document = {key: value for key, value in document.items() if value is not None}

    result = post(args.url, "/api/contents", document, args.token)
    content = result["content"]
    print(f"published {content['id']} (version {content['version']}, blocks {len(content['blocks'])})")
    print(f"{args.url.rstrip('/')}/v/{content['id']}")


if __name__ == "__main__":
    main()
