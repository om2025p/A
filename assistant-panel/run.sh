#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
PORT="${PORT:-12000}"
if [ ! -f data/panel.db ]; then
  echo "ساخت محتوای نمونه با داده واقعی…"
  python3 -m panel.seed
fi
exec python3 -m uvicorn panel.app:app --host 0.0.0.0 --port "$PORT"
