import os
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent.parent
STATIC_DIR = BASE_DIR / "static"
DATA_DIR = Path(os.environ.get("PANEL_DATA_DIR", BASE_DIR / "data"))
DB_PATH = Path(os.environ.get("PANEL_DB", DATA_DIR / "panel.db"))

# Optional write protection. Empty means open (local, single-user default).
WRITE_TOKEN = os.environ.get("PANEL_WRITE_TOKEN", "").strip()

# Optional external providers. The panel never ships a key to the browser.
IMAGE_GEN_URL = os.environ.get("IMAGE_GEN_URL", "").strip()
IMAGE_GEN_KEY = os.environ.get("IMAGE_GEN_KEY", "").strip()
TRANSLATE_URL = os.environ.get("TRANSLATE_URL", "").strip()
TRANSLATE_KEY = os.environ.get("TRANSLATE_KEY", "").strip()

HTTP_TIMEOUT = float(os.environ.get("PANEL_HTTP_TIMEOUT", "25"))
USER_AGENT = "ImanaKnowledgePanel/1.0 (local educational research tool)"

DATA_DIR.mkdir(parents=True, exist_ok=True)
