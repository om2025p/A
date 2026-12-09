from __future__ import annotations

import json
import sqlite3
import threading
import uuid
from datetime import datetime, timezone
from typing import Any

from .config import DB_PATH
from .models import normalize_image

_LOCK = threading.RLock()

SCHEMA = """
CREATE TABLE IF NOT EXISTS conversations (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL DEFAULT '',
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS contents (
    id TEXT PRIMARY KEY,
    conversation_id TEXT NOT NULL,
    kind TEXT NOT NULL,
    title TEXT NOT NULL,
    subtitle TEXT,
    lang TEXT NOT NULL DEFAULT 'fa',
    status TEXT NOT NULL DEFAULT 'complete',
    doc TEXT NOT NULL,
    version INTEGER NOT NULL DEFAULT 1,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_contents_conversation ON contents(conversation_id);
CREATE TABLE IF NOT EXISTS content_versions (
    content_id TEXT NOT NULL,
    version INTEGER NOT NULL,
    doc TEXT NOT NULL,
    created_at TEXT NOT NULL,
    PRIMARY KEY (content_id, version)
);
CREATE TABLE IF NOT EXISTS notes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    content_id TEXT NOT NULL,
    anchor TEXT,
    text TEXT NOT NULL,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_notes_content ON notes(content_id);
"""


def now() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


def connect() -> sqlite3.Connection:
    conn = sqlite3.connect(DB_PATH, timeout=10)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA journal_mode=WAL")
    conn.execute("PRAGMA foreign_keys=ON")
    return conn


def init_db() -> None:
    with _LOCK, connect() as conn:
        conn.executescript(SCHEMA)


def normalize_doc(doc: dict[str, Any]) -> dict[str, Any]:
    doc["images"] = [normalize_image(i) for i in doc.get("images", [])]
    for block in doc.get("blocks", []):
        if isinstance(block.get("image"), dict):
            block["image"] = normalize_image(block["image"])
        if isinstance(block.get("images"), list):
            block["images"] = [normalize_image(i) for i in block["images"]]
    return doc


def _touch_conversation(conn: sqlite3.Connection, conversation_id: str, title: str, ts: str) -> None:
    conn.execute(
        """
        INSERT INTO conversations(id, title, created_at, updated_at)
        VALUES(?, ?, ?, ?)
        ON CONFLICT(id) DO UPDATE SET updated_at=excluded.updated_at,
            title=CASE WHEN conversations.title='' THEN excluded.title ELSE conversations.title END
        """,
        (conversation_id, title, ts, ts),
    )


def _write_version(conn: sqlite3.Connection, content_id: str, version: int, doc: dict[str, Any], ts: str) -> None:
    conn.execute(
        "INSERT OR REPLACE INTO content_versions(content_id, version, doc, created_at) VALUES(?,?,?,?)",
        (content_id, version, json.dumps(doc, ensure_ascii=False), ts),
    )


def upsert_content(doc: dict[str, Any]) -> dict[str, Any]:
    doc = normalize_doc(dict(doc))
    ts = now()
    content_id = doc.get("id") or f"{doc['kind']}-{uuid.uuid4().hex[:8]}"
    doc["id"] = content_id
    with _LOCK, connect() as conn:
        row = conn.execute("SELECT version, created_at FROM contents WHERE id=?", (content_id,)).fetchone()
        version = (row["version"] + 1) if row else 1
        created_at = row["created_at"] if row else ts
        doc["created_at"] = created_at
        doc["updated_at"] = ts
        doc["version"] = version
        conn.execute(
            """
            INSERT INTO contents(id, conversation_id, kind, title, subtitle, lang, status, doc, version, created_at, updated_at)
            VALUES(?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(id) DO UPDATE SET
                conversation_id=excluded.conversation_id, kind=excluded.kind, title=excluded.title,
                subtitle=excluded.subtitle, lang=excluded.lang, status=excluded.status,
                doc=excluded.doc, version=excluded.version, updated_at=excluded.updated_at
            """,
            (
                content_id,
                doc["conversation_id"],
                doc["kind"],
                doc["title"],
                doc.get("subtitle"),
                doc.get("lang", "fa"),
                doc.get("status", "complete"),
                json.dumps(doc, ensure_ascii=False),
                version,
                created_at,
                ts,
            ),
        )
        _touch_conversation(conn, doc["conversation_id"], doc["title"], ts)
        _write_version(conn, content_id, version, doc, ts)
    return doc


def get_content(content_id: str) -> dict[str, Any] | None:
    with connect() as conn:
        row = conn.execute("SELECT doc FROM contents WHERE id=?", (content_id,)).fetchone()
    return json.loads(row["doc"]) if row else None


def get_content_at(content_id: str, version: int) -> dict[str, Any] | None:
    with connect() as conn:
        row = conn.execute(
            "SELECT doc FROM content_versions WHERE content_id=? AND version=?", (content_id, version)
        ).fetchone()
    return json.loads(row["doc"]) if row else None


def list_versions(content_id: str) -> list[dict[str, Any]]:
    with connect() as conn:
        rows = conn.execute(
            "SELECT version, created_at FROM content_versions WHERE content_id=? ORDER BY version DESC",
            (content_id,),
        ).fetchall()
    return [dict(r) for r in rows]


def list_contents(conversation_id: str | None = None) -> list[dict[str, Any]]:
    query = (
        "SELECT id, conversation_id, kind, title, subtitle, status, version, updated_at, "
        "json_extract(doc, '$.meta') AS meta_json FROM contents"
    )
    params: tuple[Any, ...] = ()
    if conversation_id:
        query += " WHERE conversation_id=?"
        params = (conversation_id,)
    query += " ORDER BY updated_at DESC"
    with connect() as conn:
        rows = conn.execute(query, params).fetchall()
    items = []
    for row in rows:
        item = dict(row)
        raw_meta = item.pop("meta_json", None)
        item["meta"] = json.loads(raw_meta) if raw_meta else {}
        items.append(item)
    return items


def rename_conversation(conversation_id: str, title: str) -> None:
    with _LOCK, connect() as conn:
        conn.execute(
            "UPDATE conversations SET title=?, updated_at=? WHERE id=?",
            (title, now(), conversation_id),
        )


def list_conversations() -> list[dict[str, Any]]:
    with connect() as conn:
        rows = conn.execute(
            """
            SELECT c.id, c.title, c.updated_at,
                   (SELECT COUNT(*) FROM contents x WHERE x.conversation_id=c.id) AS content_count
            FROM conversations c ORDER BY c.updated_at DESC
            """
        ).fetchall()
    return [dict(r) for r in rows]


def patch_content(content_id: str, changes: dict[str, Any]) -> dict[str, Any] | None:
    doc = get_content(content_id)
    if doc is None:
        return None
    if changes.get("blocks") is not None:
        doc["blocks"] = changes["blocks"]
    if changes.get("append_blocks"):
        doc["blocks"] = list(doc.get("blocks", [])) + list(changes["append_blocks"])
    for key in ("title", "subtitle", "status", "sources", "images"):
        if changes.get(key) is not None:
            doc[key] = changes[key]
    if changes.get("meta") is not None:
        doc["meta"] = {**doc.get("meta", {}), **changes["meta"]}
    return upsert_content(doc)


def delete_content(content_id: str) -> bool:
    with _LOCK, connect() as conn:
        cur = conn.execute("DELETE FROM contents WHERE id=?", (content_id,))
        conn.execute("DELETE FROM content_versions WHERE content_id=?", (content_id,))
        conn.execute("DELETE FROM notes WHERE content_id=?", (content_id,))
    return cur.rowcount > 0


def add_note(content_id: str, text: str, anchor: str | None = None) -> dict[str, Any]:
    ts = now()
    with _LOCK, connect() as conn:
        cur = conn.execute(
            "INSERT INTO notes(content_id, anchor, text, created_at, updated_at) VALUES(?,?,?,?,?)",
            (content_id, anchor, text, ts, ts),
        )
        note_id = cur.lastrowid
    return {"id": note_id, "content_id": content_id, "anchor": anchor, "text": text, "created_at": ts}


def list_notes(content_id: str) -> list[dict[str, Any]]:
    with connect() as conn:
        rows = conn.execute(
            "SELECT id, anchor, text, created_at, updated_at FROM notes WHERE content_id=? ORDER BY id",
            (content_id,),
        ).fetchall()
    return [dict(r) for r in rows]


def delete_note(note_id: int) -> bool:
    with _LOCK, connect() as conn:
        cur = conn.execute("DELETE FROM notes WHERE id=?", (note_id,))
    return cur.rowcount > 0


def export_state() -> dict[str, Any]:
    """Return a JSON-serializable snapshot of all panel data."""
    with connect() as conn:
        conversations = [dict(row) for row in conn.execute(
            "SELECT id, title, created_at, updated_at FROM conversations ORDER BY id"
        )]
        contents = [json.loads(row["doc"]) for row in conn.execute(
            "SELECT doc FROM contents ORDER BY id"
        )]
        versions = [
            {
                "content_id": row["content_id"],
                "version": row["version"],
                "created_at": row["created_at"],
                "doc": json.loads(row["doc"]),
            }
            for row in conn.execute(
                "SELECT content_id, version, created_at, doc FROM content_versions ORDER BY content_id, version"
            )
        ]
        notes = [dict(row) for row in conn.execute(
            "SELECT content_id, anchor, text, created_at, updated_at FROM notes ORDER BY content_id, id"
        )]
    return {
        "format": "panel-state/v1",
        "exported_at": now(),
        "conversations": conversations,
        "contents": contents,
        "versions": versions,
        "notes": notes,
    }


def restore_state(state: dict[str, Any], only_missing: bool = True) -> dict[str, int]:
    """Restore a snapshot without bumping versions or duplicating notes."""
    counts = {"conversations": 0, "contents": 0, "versions": 0, "notes": 0}
    with _LOCK, connect() as conn:
        for conversation in state.get("conversations", []):
            if not conversation.get("id"):
                continue
            cur = conn.execute(
                "INSERT OR IGNORE INTO conversations(id, title, created_at, updated_at) VALUES(?,?,?,?)",
                (
                    conversation["id"],
                    conversation.get("title", ""),
                    conversation.get("created_at") or now(),
                    conversation.get("updated_at") or now(),
                ),
            )
            counts["conversations"] += cur.rowcount

        for raw in state.get("contents", []):
            doc = normalize_doc(dict(raw))
            content_id = doc.get("id")
            if not content_id or not doc.get("conversation_id") or not doc.get("kind"):
                continue
            exists = conn.execute("SELECT 1 FROM contents WHERE id=?", (content_id,)).fetchone()
            if exists and only_missing:
                continue
            version = int(doc.get("version") or 1)
            created_at = doc.get("created_at") or now()
            updated_at = doc.get("updated_at") or created_at
            doc["version"] = version
            doc["created_at"] = created_at
            doc["updated_at"] = updated_at
            conn.execute(
                """
                INSERT INTO contents(id, conversation_id, kind, title, subtitle, lang, status, doc, version, created_at, updated_at)
                VALUES(?,?,?,?,?,?,?,?,?,?,?)
                ON CONFLICT(id) DO UPDATE SET
                    conversation_id=excluded.conversation_id, kind=excluded.kind, title=excluded.title,
                    subtitle=excluded.subtitle, lang=excluded.lang, status=excluded.status,
                    doc=excluded.doc, version=excluded.version, updated_at=excluded.updated_at
                """,
                (
                    content_id,
                    doc["conversation_id"],
                    doc["kind"],
                    doc["title"],
                    doc.get("subtitle"),
                    doc.get("lang", "fa"),
                    doc.get("status", "complete"),
                    json.dumps(doc, ensure_ascii=False),
                    version,
                    created_at,
                    updated_at,
                ),
            )
            conn.execute(
                "INSERT OR REPLACE INTO content_versions(content_id, version, doc, created_at) VALUES(?,?,?,?)",
                (content_id, version, json.dumps(doc, ensure_ascii=False), updated_at),
            )
            counts["contents"] += 1

        for item in state.get("versions", []):
            content_id = item.get("content_id")
            if not content_id or not item.get("doc"):
                continue
            if not conn.execute("SELECT 1 FROM contents WHERE id=?", (content_id,)).fetchone():
                continue
            cur = conn.execute(
                "INSERT OR IGNORE INTO content_versions(content_id, version, doc, created_at) VALUES(?,?,?,?)",
                (
                    content_id,
                    int(item.get("version") or 1),
                    json.dumps(item["doc"], ensure_ascii=False),
                    item.get("created_at") or now(),
                ),
            )
            counts["versions"] += cur.rowcount

        for note in state.get("notes", []):
            content_id = note.get("content_id")
            text = (note.get("text") or "").strip()
            if not content_id or not text:
                continue
            if not conn.execute("SELECT 1 FROM contents WHERE id=?", (content_id,)).fetchone():
                continue
            if only_missing and conn.execute(
                "SELECT 1 FROM notes WHERE content_id=? AND text=?", (content_id, text)
            ).fetchone():
                continue
            conn.execute(
                "INSERT INTO notes(content_id, anchor, text, created_at, updated_at) VALUES(?,?,?,?,?)",
                (
                    content_id,
                    note.get("anchor"),
                    text,
                    note.get("created_at") or now(),
                    note.get("updated_at") or now(),
                ),
            )
            counts["notes"] += 1
    return counts
