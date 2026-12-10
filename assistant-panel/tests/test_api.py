"""API tests run against a temporary SQLite database.

Network providers are not exercised here; they are covered by manual checks
and by the seed script, which fails loudly instead of inventing data.
"""

from __future__ import annotations

import os
import re
import tempfile
from pathlib import Path

os.environ.setdefault("PANEL_DB", str(Path(tempfile.mkdtemp(prefix="panel-test-")) / "test.db"))

import pytest  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402

from panel.app import app  # noqa: E402
from panel import store  # noqa: E402

client = TestClient(app)


@pytest.fixture(autouse=True)
def clean_database():
    with store.connect() as conn:
        for table in ("contents", "content_versions", "notes", "conversations"):
            conn.execute(f"DELETE FROM {table}")
    yield


def sample_document(**overrides):
    document = {
        "id": "doc-1",
        "conversation_id": "conv-1",
        "kind": "article",
        "title": "عنوان آزمایشی",
        "status": "complete",
        "blocks": [
            {"type": "heading", "level": 2, "text": "بخش", "id": "part"},
            {"type": "paragraph", "text": "متن آزمایشی"},
        ],
        "sources": [{"title": "منبع", "url": "https://example.org", "publisher": "نمونه"}],
        "images": [],
        "meta": {},
    }
    document.update(overrides)
    return document


def test_create_read_and_conversation_listing():
    created = client.post("/api/contents", json=sample_document())
    assert created.status_code == 200, created.text
    assert created.json()["content"]["version"] == 1

    detail = client.get("/api/contents/doc-1")
    assert detail.status_code == 200
    assert detail.json()["content"]["title"] == "عنوان آزمایشی"

    conversations = client.get("/api/conversations").json()["conversations"]
    assert any(item["id"] == "conv-1" for item in conversations)
    contents = client.get("/api/conversations/conv-1/contents").json()["contents"]
    assert [item["id"] for item in contents] == ["doc-1"]


def test_patch_appends_blocks_and_keeps_history():
    client.post("/api/contents", json=sample_document())
    patched = client.patch(
        "/api/contents/doc-1",
        json={
            "status": "generating",
            "append_blocks": [{"type": "paragraph", "text": "بخش دوم"}],
            "meta": {"reading_time_min": 3},
        },
    )
    assert patched.status_code == 200
    content = patched.json()["content"]
    assert content["version"] == 2
    assert content["status"] == "generating"
    assert len(content["blocks"]) == 3
    assert content["meta"] == {"reading_time_min": 3}

    versions = client.get("/api/contents/doc-1/versions").json()["versions"]
    assert [item["version"] for item in versions] == [2, 1]
    old = client.get("/api/contents/doc-1/versions/1").json()["content"]
    assert len(old["blocks"]) == 2


def test_meta_patch_merges_existing_keys():
    client.post("/api/contents", json=sample_document(meta={"reading_status": "reading", "x": 1}))
    client.patch("/api/contents/doc-1", json={"meta": {"reading_status": "done"}})
    content = client.get("/api/contents/doc-1").json()["content"]
    assert content["meta"] == {"reading_status": "done", "x": 1}


def test_unverified_image_gets_explicit_note():
    document = sample_document(
        blocks=[
            {
                "type": "image",
                "image": {"kind": "searched", "title": "بدون منبع", "url": "https://example.org/a.jpg"},
            }
        ]
    )
    client.post("/api/contents", json=document)
    image = client.get("/api/contents/doc-1").json()["content"]["blocks"][0]["image"]
    assert image["verified"] is False
    assert "تأیید نشده" in image["note"]


def test_generated_image_is_labelled():
    document = sample_document(
        images=[{"kind": "generated", "title": "طرح", "url": "https://example.org/g.png", "verified": True}]
    )
    client.post("/api/contents", json=document)
    image = client.get("/api/contents/doc-1").json()["content"]["images"][0]
    assert image["label"] == "تولیدشده با هوش مصنوعی"


def test_active_svg_is_rejected():
    document = sample_document(
        blocks=[{"type": "diagram", "svg": '<svg xmlns="http://www.w3.org/2000/svg"><script>alert(1)</script></svg>'}]
    )
    response = client.post("/api/contents", json=document)
    assert response.status_code == 422


def test_notes_roundtrip():
    client.post("/api/contents", json=sample_document())
    created = client.post("/api/contents/doc-1/notes", json={"text": "یادداشت"})
    assert created.status_code == 200
    note_id = created.json()["note"]["id"]
    notes = client.get("/api/contents/doc-1/notes").json()["notes"]
    assert [note["text"] for note in notes] == ["یادداشت"]
    assert client.delete(f"/api/notes/{note_id}").status_code == 200
    assert client.get("/api/contents/doc-1/notes").json()["notes"] == []


def test_notes_for_missing_content_return_404():
    assert client.post("/api/contents/missing/notes", json={"text": "x"}).status_code == 404


def test_delete_content_removes_versions_and_notes():
    client.post("/api/contents", json=sample_document())
    client.post("/api/contents/doc-1/notes", json={"text": "y"})
    assert client.delete("/api/contents/doc-1").status_code == 200
    assert client.get("/api/contents/doc-1").status_code == 404
    assert client.get("/api/contents/doc-1/versions").json()["versions"] == []


def test_disabled_providers_report_501_honestly():
    translation = client.post("/api/translate", json={"text": "hello"})
    assert translation.status_code == 501
    assert "تنظیم نشده" in translation.json()["detail"]
    generation = client.post("/api/images/generate", json={"prompt": "cat"})
    assert generation.status_code == 501
    assert generation.json()["enabled"] is False


def test_health_home_and_library():
    assert client.get("/healthz").json() == {"status": "ok"}
    for path in ("/", "/library"):
        page = client.get(path)
        assert page.status_code == 200
        assert "پنل دانش" in page.text
        assert "/static/app.js" in page.text


def test_status_shape():
    payload = client.get("/api/status").json()
    assert {item["id"] for item in payload["capabilities"]} == {
        "image-search",
        "book-research",
        "image-generation",
        "translation",
    }
    assert payload["write_protected"] is False


def test_store_init_is_idempotent():
    store.init_db()
    store.init_db()
    assert store.list_contents() is not None


def test_files_block_and_reading_status_listing():
    document = sample_document(
        id="book-1",
        kind="book",
        blocks=[
            {
                "type": "files",
                "title": "سند پژوهشی",
                "items": [{"title": "PDF", "url": "https://example.org/a.pdf", "kind": "PDF"}],
            }
        ],
        meta={"reading_status": "reading"},
    )
    created = client.post("/api/contents", json=document)
    assert created.status_code == 200, created.text
    assert created.json()["content"]["blocks"][0]["type"] == "files"
    item = client.get("/api/conversations/conv-1/contents").json()["contents"][0]
    assert item["meta"]["reading_status"] == "reading"


def test_comparison_seed_has_table_and_sources():
    from panel.seed import comparison_doc

    document = comparison_doc()
    tables = [block for block in document["blocks"] if block["type"] == "table"]
    assert document["kind"] == "comparison"
    assert tables and tables[0]["headers"][0] == "ویژگی"
    assert document["sources"] and all(source["url"] for source in document["sources"])


def test_git_snapshot_restores_translated_article():
    from panel import snapshot

    created = snapshot.restore_missing()
    assert created["contents"] >= 1
    document = store.get_content("bruce-astral-world")
    assert document is not None
    assert document["meta"]["translated_from"] == "en"
    assert any(block["type"] == "glossary" for block in document["blocks"])
    versions = [item["version"] for item in store.list_versions("bruce-astral-world")]
    assert versions == sorted(versions, reverse=True)
    assert max(versions) >= 2


def test_bruce_article_illustrates_every_paragraph():
    from panel import snapshot

    snapshot.restore_missing()
    document = store.get_content("bruce-astral-world")
    assert document is not None
    blocks = document["blocks"]
    paragraphs = [i for i, block in enumerate(blocks) if block["type"] == "paragraph"]
    images = [block for block in blocks if block["type"] == "image"]
    assert len(paragraphs) == 42
    assert len(images) == 42
    for index in paragraphs:
        assert blocks[index + 1]["type"] == "image"
        assert blocks[index + 1]["image"]["compact"] is True
        assert blocks[index + 1]["image"]["source_url"].startswith("http")
    assert any(block["image"]["animated"] for block in images)
    assert all(block["image"]["alt"] for block in images)


def test_export_page_uses_reading_theme_sources_and_signature():
    document = sample_document(
        subtitle="زیرعنوان آزمایشی",
        blocks=[
            {"type": "heading", "level": 2, "text": "بخش", "id": "part"},
            {"type": "paragraph", "text": "متن آزمایشی"},
            {
                "type": "image",
                "caption": "تصویر آزمایشی",
                "image": {
                    "kind": "searched",
                    "title": "تصویر",
                    "url": "/static/media/ppsd/01-astral-body.jpg",
                    "thumb_url": "/static/media/ppsd/01-astral-body.jpg",
                    "site": "Wikimedia Commons",
                    "author": "نمونه",
                    "license": "Public domain",
                    "verified": True,
                    "compact": True,
                },
            },
        ],
    )
    client.post("/api/contents", json=document)
    response = client.get("/e/doc-1")
    assert response.status_code == 200
    assert 'class="article"' in response.text
    assert "src=\"/static/media/ppsd/01-astral-body.jpg\"" in response.text
    assert "منابع" in response.text
    assert "https://t.me/PictureLucidDream1" in response.text
    assert "رویابین حرفه‌ای" in response.text
    assert "هوش مصنوعی" not in response.text


def test_export_zip_keeps_animated_gif_and_assets():
    manifest = __import__("json").loads((ROOT / "content" / "bruce_images.json").read_text(encoding="utf-8"))
    gif = next(item for item in manifest if item["animated"])
    document = sample_document(
        blocks=[
            {
                "type": "image",
                "caption": "GIF آزمایشی",
                "image": {
                    "kind": "searched",
                    "title": gif["title"],
                    "url": gif["file"],
                    "thumb_url": gif["file"],
                    "file": gif["file"],
                    "site": "Wikimedia Commons",
                    "author": gif["author"],
                    "license": gif["license"],
                    "verified": True,
                    "animated": True,
                    "compact": True,
                },
            }
        ]
    )
    client.post("/api/contents", json=document)
    response = client.get("/e/doc-1/download.zip")
    assert response.status_code == 200
    assert "attachment" in response.headers["content-disposition"]
    archive = __import__("zipfile").ZipFile(__import__("io").BytesIO(response.content))
    names = archive.namelist()
    assert "index.html" in names
    assert "assets/styles.css" in names
    gif_name = next(name for name in names if name.endswith(".gif"))
    source = ROOT / gif["file"].lstrip("/")
    assert archive.read(gif_name) == source.read_bytes()


def test_export_site_zip_contains_index_and_pages():
    client.post("/api/contents", json=sample_document())
    response = client.get("/e/site.zip")
    assert response.status_code == 200
    archive = __import__("zipfile").ZipFile(__import__("io").BytesIO(response.content))
    names = archive.namelist()
    assert "index.html" in names
    assert "v/doc-1.html" in names
    assert "assets/styles.css" in names
    assert "https://t.me/PictureLucidDream1" in archive.read("v/doc-1.html").decode("utf-8")


ROOT = Path(__file__).resolve().parent.parent


def test_bruce_image_manifest_has_provenance_for_every_paragraph():
    images = __import__("json").loads((ROOT / "content" / "bruce_images.json").read_text(encoding="utf-8"))
    assert len(images) == 42
    assert len({item["slug"] for item in images}) == 42
    assert sum(1 for item in images if item["animated"]) >= 6
    for item in images:
        assert item["file"].startswith("/static/media/bruce/")
        assert item["title"] and item["author"] and item["license"]
        assert item["page_url"].startswith("http")
        assert item["source_url"].startswith("http")
        assert item["verified"] is True
        assert item["alt"]
        path = ROOT / item["file"].lstrip("/")
        assert path.is_file(), item["file"]
        assert path.stat().st_size > 500


def test_source_article_images_replaces_diagrams_and_keeps_paragraph_order():
    from tools.source_article_images import build

    images = __import__("json").loads((ROOT / "content" / "bruce_images.json").read_text(encoding="utf-8"))
    blocks = [{"type": "callout", "variant": "hypothesis", "text": "ادعا. تصویرهای این نسخه قدیمی‌اند."}]
    blocks += [{"type": "heading", "level": 2, "text": f"بخش {i}", "id": f"h-{i}"} for i in range(1, 4)]
    for i in range(42):
        blocks.append({"type": "paragraph", "text": f"پاراگراف {i + 1}"})
        blocks.append({"type": "diagram", "concept_visual": True, "svg": "<svg/>"})
    out = build({"id": "x", "blocks": blocks}, images)
    assert sum(1 for b in out["blocks"] if b["type"] == "image") == 42
    assert sum(1 for b in out["blocks"] if b["type"] == "diagram") == 0
    first_image = next(i for i, b in enumerate(out["blocks"]) if b["type"] == "image")
    assert out["blocks"][first_image]["image"]["animated"] is False
    assert "تصویرهای این نسخه" in out["blocks"][0]["text"]
    assert "Wikimedia Commons" in out["blocks"][0]["text"]


def test_image_ref_accepts_sourced_media_fields():
    from panel.models import ImageRef

    ref = ImageRef(
        url="/static/media/bruce/01-astral-body.jpg",
        source_url="https://example.org/original.jpg",
        page_url="https://example.org/page",
        author="Author",
        license="CC BY 4.0",
        alt="توضیح",
        animated=True,
        compact=True,
    )
    assert ref.animated and ref.compact and ref.source_url.endswith(".jpg")
