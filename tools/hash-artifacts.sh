#!/usr/bin/env bash
# Copies build outputs into dist/ and prints a markdown hash table.
set -euo pipefail
cd "$(dirname "$0")/.."

VER=$(grep -oP 'versionName = "\K[^"]+' app/build.gradle.kts)
mkdir -p dist

cp -f app/build/outputs/apk/release/app-release.apk "dist/PrivateMediaBrowser-$VER-release.apk"
cp -f app/build/outputs/bundle/release/app-release.aab "dist/PrivateMediaBrowser-$VER-release.aab"
cp -f app/build/outputs/apk/debug/app-debug.apk "dist/PrivateMediaBrowser-$VER-debug.apk"

(cd dist && sha256sum "PrivateMediaBrowser-$VER-release.apk" \
    "PrivateMediaBrowser-$VER-release.aab" \
    "PrivateMediaBrowser-$VER-debug.apk" > "SHA256SUMS-$VER.txt")

echo "| فایل | بایت | SHA-256 |"
echo "|---|---|---|"
for f in "dist/PrivateMediaBrowser-$VER-release.apk" \
         "dist/PrivateMediaBrowser-$VER-release.aab" \
         "dist/PrivateMediaBrowser-$VER-debug.apk"; do
  printf '| `%s` | %s | `%s` |\n' "$(basename "$f")" "$(stat -c%s "$f")" "$(sha256sum "$f" | cut -d' ' -f1)"
done
