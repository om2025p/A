#!/usr/bin/env python3
"""Export the live SQLite panel state into the git-backed JSON snapshot."""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from panel import snapshot


def main() -> None:
    parser = argparse.ArgumentParser(description="ذخیرهٔ محتوای پنل در گیت")
    parser.add_argument("--path", type=Path, default=snapshot.STATE_PATH)
    args = parser.parse_args()
    state = snapshot.write_state(args.path)
    print(
        f"wrote {args.path}: {len(state['contents'])} contents, "
        f"{len(state['versions'])} versions, {len(state['notes'])} notes"
    )


if __name__ == "__main__":
    main()
