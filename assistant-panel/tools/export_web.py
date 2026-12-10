"""Build a static web edition of the panel.

The output is a plain folder with index.html, v/<id>.html, shared CSS/fonts,
and local media. It can be served by any static host or opened from disk.
"""

from __future__ import annotations

import argparse
import shutil
import sys
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from panel import export, store


def main() -> None:
    parser = argparse.ArgumentParser(description="ساخت نسخهٔ تحت وب پنل دانش")
    parser.add_argument("--out", default="exports/site", help="پوشهٔ خروجی سایت")
    parser.add_argument("--zip", default="exports/panel-web.zip", help="مسیر فایل ZIP")
    parser.add_argument("--id", help="فقط یک محتوا را به‌صورت بستهٔ مستقل خروجی بگیر")
    args = parser.parse_args()

    store.init_db()
    out = Path(args.out)
    zip_path = Path(args.zip)

    if args.id:
        doc = store.get_content(args.id)
        if not doc:
            raise SystemExit(f"محتوا پیدا نشد: {args.id}")
        zip_path.parent.mkdir(parents=True, exist_ok=True)
        zip_path.write_bytes(export.build_article_zip(doc))
        print(f"wrote {zip_path} ({zip_path.stat().st_size // 1024} KB)")
        return

    contents = store.list_contents()
    if out.exists():
        shutil.rmtree(out)
    export.build_site(contents, out)

    zip_path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as archive:
        for path in sorted(out.rglob("*")):
            if path.is_file():
                archive.write(path, path.relative_to(out).as_posix())

    print(f"wrote {out} ({len(contents)} contents)")
    print(f"wrote {zip_path} ({zip_path.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    main()
