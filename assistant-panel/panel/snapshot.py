"""Git-backed snapshot of panel content.

The SQLite database stays local and ignored. A JSON snapshot under
``content/state.json`` is the reviewed copy: every content document, its
version history, conversations and notes can be restored into an empty DB.
"""

from __future__ import annotations

import json
from pathlib import Path
from typing import Any

from . import store
from .config import BASE_DIR

STATE_PATH = BASE_DIR / "content" / "state.json"


def read_state(path: Path = STATE_PATH) -> dict[str, Any] | None:
    if not path.exists():
        return None
    return json.loads(path.read_text(encoding="utf-8"))


def restore_missing(path: Path = STATE_PATH) -> dict[str, int]:
    state = read_state(path)
    if not state:
        return {"conversations": 0, "contents": 0, "versions": 0, "notes": 0}
    return store.restore_state(state, only_missing=True)


def write_state(path: Path = STATE_PATH) -> dict[str, Any]:
    path.parent.mkdir(parents=True, exist_ok=True)
    state = store.export_state()
    path.write_text(json.dumps(state, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return state
