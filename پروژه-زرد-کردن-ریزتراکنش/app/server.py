"""Local panel for yellow-highlighting bank statement days and exporting images.

Run:  python3 app/server.py            (defaults to port 12000)
"""
import hashlib
import json
import os
import re
import secrets
import shutil
import threading
import time
import traceback
import uuid
import zipfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs, unquote

import pymupdf

import pdf_highlight as H

BASE = os.path.dirname(os.path.abspath(__file__))
STATIC_DIR = os.path.join(BASE, "static")
WORK = os.environ.get("PANEL_WORK", "/workspace/work")
UPLOAD_DIR = "/workspace/uploads"
PROJECT_DIR = os.path.dirname(BASE)          # پوشه‌ی فارسی پروژه
REPO_DIR = os.path.dirname(PROJECT_DIR)      # ریشه‌ی مخزن
SOURCE_DIRS = [UPLOAD_DIR, os.path.join(WORK, "src"), REPO_DIR, PROJECT_DIR]
JOBS_DIR = os.path.join(WORK, "jobs")
CACHE_DIR = os.path.join(WORK, "cache")
PORT = int(os.environ.get("PORT", "12000"))
MAX_BYTES = 120 * 1024 * 1024
KEY_FILE = os.path.join(os.environ.get("PANEL_KEY_FILE", "/workspace/tools/.upload_key"))
MIME = {".html": "text/html; charset=utf-8", ".css": "text/css; charset=utf-8",
        ".js": "application/javascript; charset=utf-8", ".png": "image/png",
        ".svg": "image/svg+xml", ".ico": "image/x-icon"}

for directory in (UPLOAD_DIR, JOBS_DIR, CACHE_DIR):
    os.makedirs(directory, exist_ok=True)


def load_key():
    if os.path.exists(KEY_FILE):
        with open(KEY_FILE) as f:
            key = f.read().strip()
        if key:
            return key
    key = secrets.token_urlsafe(12)
    os.makedirs(os.path.dirname(KEY_FILE), exist_ok=True)
    with open(KEY_FILE, "w") as f:
        f.write(key)
    os.chmod(KEY_FILE, 0o600)
    return key


KEY = load_key()
EXPORT_LOCK = threading.Lock()
PREVIEW_CACHE = {}
PREVIEW_CACHE_MAX = 60
JOBS = {}


def file_id(path):
    return hashlib.sha1(os.path.realpath(path).encode()).hexdigest()[:16]


def list_pdfs():
    items, seen = [], set()
    for directory in SOURCE_DIRS:
        if not os.path.isdir(directory):
            continue
        for name in sorted(os.listdir(directory)):
            if not name.lower().endswith(".pdf"):
                continue
            path = os.path.join(directory, name)
            real = os.path.realpath(path)
            if real in seen or not os.path.isfile(real):
                continue
            seen.add(real)
            st = os.stat(real)
            try:
                pages = pymupdf.open(real).page_count
            except Exception:
                pages = 0
            items.append({
                "id": file_id(real),
                "name": name,
                "dir": os.path.basename(directory),
                "pages": pages,
                "size": st.st_size,
                "mtime": int(st.st_mtime),
            })
    return items


def resolve(fid):
    for item in list_pdfs():
        if item["id"] == fid:
            for directory in SOURCE_DIRS:
                candidate = os.path.join(directory, item["name"])
                if os.path.isfile(candidate) and file_id(candidate) == fid:
                    return os.path.realpath(candidate)
    return None


def scan_cached(path):
    st = os.stat(path)
    key = f"{file_id(path)}_{st.st_size}_{int(st.st_mtime)}"
    cache_path = os.path.join(CACHE_DIR, f"scan3_{key}.json")
    if os.path.exists(cache_path):
        try:
            with open(cache_path) as f:
                return json.load(f)
        except Exception:
            pass
    info = H.scan(path)
    with open(cache_path, "w") as f:
        json.dump(info, f, ensure_ascii=False)
    return info


def preview_png(path, page_no, targets, dpi, keys=()):
    key = (path, page_no, tuple(sorted(targets)), tuple(sorted(keys)), dpi)
    if key in PREVIEW_CACHE:
        return PREVIEW_CACHE[key]
    doc = pymupdf.open(path)
    page = doc[page_no - 1]
    rects, _ = H.row_rects(page, set(targets), keys)
    data = H.render(page, rects, dpi).tobytes("png")
    doc.close()
    if len(PREVIEW_CACHE) > PREVIEW_CACHE_MAX:
        PREVIEW_CACHE.clear()
    PREVIEW_CACHE[key] = data
    return data


def prune_jobs(max_age=7200):
    now = time.time()
    for name in os.listdir(JOBS_DIR):
        path = os.path.join(JOBS_DIR, name)
        if os.path.isdir(path) and now - os.stat(path).st_mtime > max_age:
            shutil.rmtree(path, ignore_errors=True)


def run_export(job_id, path, targets, dpi, only_marked, make_pdf, keys=()):
    out_dir = os.path.join(JOBS_DIR, job_id)
    job = JOBS[job_id]

    def progress(done, total):
        job["done"], job["total"] = done, total

    try:
        result = H.export(path, set(targets), out_dir, dpi=dpi, only_marked=only_marked,
                          make_pdf=make_pdf, progress=progress, keys=tuple(keys))
        job.update({
            "status": "done",
            "pages": result["pages"],
            "marked_pages": result["marked_pages"],
            "zip_bytes": result["zip_bytes"],
            "pdf_bytes": result["pdf_bytes"],
            "has_pdf": bool(result["pdf"]),
        })
    except Exception as exc:
        job.update({"status": "error", "error": str(exc)})
        traceback.print_exc()
    finally:
        EXPORT_LOCK.release()


def safe_upload_name(raw):
    name = unquote(raw or "").replace("\\", "/").split("/")[-1]
    name = re.sub(r"[\x00-\x1f<>:\"|?*]", "", name).strip().strip(".")
    name = re.sub(r"\s+", " ", name)
    if not name:
        return ""
    return name[:120] if os.path.splitext(name)[1].lower() in (".pdf", ".zip") else ""


def unique_path(name):
    target = os.path.join(UPLOAD_DIR, name)
    stem, ext = os.path.splitext(name)
    i = 2
    while os.path.exists(target):
        target = os.path.join(UPLOAD_DIR, f"{stem} ({i}){ext}")
        i += 1
    return target


def extract_pdfs_from_zip(zip_path):
    added = []
    with zipfile.ZipFile(zip_path) as zf:
        for info in zf.infolist():
            if info.is_dir():
                continue
            name = info.filename.replace("\\", "/").split("/")[-1]
            raw = info.filename
            if not (info.flag_bits & 0x800):
                try:
                    name = raw.encode("cp437").decode("utf-8")
                except Exception:
                    name = raw.replace("\\", "/").split("/")[-1]
            if not name.lower().endswith(".pdf"):
                continue
            target = unique_path(os.path.basename(name)[:120])
            with zf.open(info) as src, open(target, "wb") as dst:
                dst.write(src.read())
            added.append(os.path.basename(target))
    os.remove(zip_path)
    return added


class Handler(BaseHTTPRequestHandler):
    server_version = "StatementPanel/1.0"
    protocol_version = "HTTP/1.1"
    disable_nagle_algorithm = True

    def log_message(self, fmt, *args):
        pass

    def key_ok(self, query=""):
        given = (parse_qs(query).get("k") or [""])[0] or self.headers.get("X-KEY", "")
        return secrets.compare_digest(given.strip(), KEY)

    def send_bytes(self, code, body, ctype, extra=None):
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        for name, value in (extra or {}).items():
            self.send_header(name, value)
        self.end_headers()
        self.wfile.write(body)

    def send_json(self, code, payload):
        self.send_bytes(code, json.dumps(payload, ensure_ascii=False).encode(),
                        "application/json; charset=utf-8")

    def read_body(self):
        try:
            length = int(self.headers.get("Content-Length", "0"))
        except ValueError:
            return b""
        if length <= 0 or length > MAX_BYTES:
            return b""
        return self.rfile.read(length)

    def do_GET(self):
        parsed = urlparse(self.path)
        path, query = parsed.path, parsed.query
        if path in ("/", "/index.html"):
            if not self.key_ok(query):
                body = ("<!doctype html><html lang='fa' dir='rtl'><meta charset='utf-8'>"
                        "<body style='font-family:Tahoma;background:#0f1526;color:#e8eefc;"
                        "display:grid;place-items:center;height:100vh;margin:0'>"
                        "<div style='text-align:center'><h2>دسترسی لازم است</h2>"
                        "<p style='color:#93a1c0'>لینک کامل پنل (همراه با کلید) را باز کن.</p>"
                        "</div></body></html>").encode()
                self.send_bytes(401, body, MIME[".html"])
                return
            with open(os.path.join(STATIC_DIR, "index.html"), "rb") as f:
                self.send_bytes(200, f.read(), MIME[".html"])
            return
        if path.startswith("/static/"):
            name = os.path.basename(unquote(path[len("/static/"):]))
            full = os.path.join(STATIC_DIR, name)
            if os.path.isfile(full):
                with open(full, "rb") as f:
                    self.send_bytes(200, f.read(), MIME.get(os.path.splitext(name)[1], "application/octet-stream"))
            else:
                self.send_json(404, {"error": "not found"})
            return
        if path == "/healthz":
            self.send_json(200, {"ok": True})
            return
        if not self.key_ok(query):
            self.send_json(401, {"error": "کلید نامعتبر"})
            return
        if path == "/api/files":
            self.send_json(200, {"files": list_pdfs()})
            return
        if path == "/api/scan":
            fid = (parse_qs(query).get("id") or [""])[0]
            target = resolve(fid)
            if not target:
                self.send_json(404, {"error": "فایل پیدا نشد"})
                return
            try:
                self.send_json(200, scan_cached(target))
            except Exception as exc:
                self.send_json(500, {"error": f"تحلیل فایل ناموفق بود: {exc}"})
            return
        if path == "/api/download":
            params = parse_qs(query)
            job_id = (params.get("job") or [""])[0]
            kind = (params.get("kind") or ["zip"])[0]
            job_dir = os.path.join(JOBS_DIR, os.path.basename(job_id))
            name = {"zip": "highlighted_images.zip", "pdf": "highlighted.pdf"}.get(kind)
            if not name or not os.path.isfile(os.path.join(job_dir, name)):
                self.send_json(404, {"error": "خروجی پیدا نشد"})
                return
            with open(os.path.join(job_dir, name), "rb") as f:
                body = f.read()
            self.send_bytes(200, body, "application/zip" if kind == "zip" else "application/pdf",
                            {"Content-Disposition": f'attachment; filename="{name}"'})
            return
        if path.startswith("/api/job/"):
            job_id = os.path.basename(path[len("/api/job/"):])
            job = JOBS.get(job_id)
            self.send_json(200 if job else 404, job or {"error": "کار پیدا نشد"})
            return
        self.send_json(404, {"error": "not found"})

    def do_POST(self):
        parsed = urlparse(self.path)
        path, query = parsed.path, parsed.query
        if not self.key_ok(query):
            self.send_json(401, {"error": "کلید نامعتبر"})
            return

        if path == "/api/upload":
            name = safe_upload_name((parse_qs(query).get("name") or [""])[0])
            if not name:
                self.send_json(400, {"error": "فقط فایل PDF یا ZIP مجاز است"})
                return
            try:
                length = int(self.headers.get("Content-Length", "0"))
            except ValueError:
                length = 0
            if length <= 0:
                self.send_json(400, {"error": "فایل خالی است"})
                return
            if length > MAX_BYTES:
                self.send_json(413, {"error": "فایل بیش از حد بزرگ است"})
                return
            target = unique_path(name)
            remaining = length
            with open(target, "wb") as out:
                while remaining > 0:
                    chunk = self.rfile.read(min(remaining, 1 << 20))
                    if not chunk:
                        break
                    out.write(chunk)
                    remaining -= len(chunk)
            if remaining > 0:
                os.remove(target)
                self.send_json(400, {"error": "آپلود ناقص بود"})
                return
            added = [os.path.basename(target)]
            if name.lower().endswith(".zip"):
                try:
                    added = extract_pdfs_from_zip(target)
                except Exception as exc:
                    self.send_json(400, {"error": f"باز کردن ZIP ناموفق بود: {exc}"})
                    return
            self.send_json(200, {"ok": True, "added": added, "files": list_pdfs()})
            return

        if path == "/api/preview":
            body = self.read_body()
            try:
                data = json.loads(body or b"{}")
            except Exception:
                self.send_json(400, {"error": "درخواست نامعتبر"})
                return
            target = resolve(data.get("id", ""))
            if not target:
                self.send_json(404, {"error": "فایل پیدا نشد"})
                return
            page_no = int(data.get("page", 1))
            dpi = int(data.get("dpi", 120))
            targets = data.get("dates") or []
            try:
                png = preview_png(target, page_no, targets, dpi, tuple(data.get("rows") or ()))
            except Exception as exc:
                self.send_json(500, {"error": f"رندر ناموفق بود: {exc}"})
                return
            self.send_bytes(200, png, "image/png")
            return

        if path == "/api/export":
            body = self.read_body()
            try:
                data = json.loads(body or b"{}")
            except Exception:
                self.send_json(400, {"error": "درخواست نامعتبر"})
                return
            target = resolve(data.get("id", ""))
            dates = data.get("dates") or []
            keys = data.get("rows") or []
            if not target or (not dates and not keys):
                self.send_json(400, {"error": "فایل یا روزی انتخاب نشده است"})
                return
            if not EXPORT_LOCK.acquire(blocking=False):
                self.send_json(409, {"error": "یک خروجی دیگر در حال ساخت است؛ چند لحظه صبر کن"})
                return
            prune_jobs()
            job_id = uuid.uuid4().hex[:12]
            JOBS[job_id] = {"id": job_id, "status": "running", "done": 0, "total": 0,
                            "started": int(time.time())}
            threading.Thread(target=run_export, args=(
                job_id, target, dates, int(data.get("dpi", 300)),
                bool(data.get("only_marked")), bool(data.get("pdf", True)), keys), daemon=True).start()
            self.send_json(200, {"job": job_id})
            return

        if path == "/api/delete":
            body = self.read_body()
            try:
                data = json.loads(body or b"{}")
            except Exception:
                self.send_json(400, {"error": "درخواست نامعتبر"})
                return
            target = resolve(data.get("id", ""))
            if not target or os.path.dirname(target) != os.path.realpath(UPLOAD_DIR):
                self.send_json(403, {"error": "فقط فایل‌های آپلودی قابل حذف هستند"})
                return
            os.remove(target)
            self.send_json(200, {"ok": True, "files": list_pdfs()})
            return

        self.send_json(404, {"error": "not found"})


def main():
    ThreadingHTTPServer.daemon_threads = True
    ThreadingHTTPServer.allow_reuse_address = True
    server = ThreadingHTTPServer(("0.0.0.0", PORT), Handler)
    print(f"statement panel on :{PORT} | sources={SOURCE_DIRS} | key={KEY}", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
