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
    diagrams = [block for block in blocks if block.get("concept_visual")]
    assert len(paragraphs) == 42
    assert len(diagrams) == 42
    for index in paragraphs:
        assert blocks[index + 1].get("concept_visual")
    ids = re.findall(r'id="bg(\d+)"', "".join(block["svg"] for block in diagrams))
    assert len(ids) == 42
    assert len(set(ids)) == 42
    assert "طرحوارهٔ مفهومی" in diagrams[0]["svg"]
    assert all(block.get("svg_mobile") for block in diagrams)
    assert 'viewBox="0 0 360 300"' in diagrams[0]["svg_mobile"]
