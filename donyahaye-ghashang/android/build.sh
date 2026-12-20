#!/bin/sh
# Builds WorldExplorer.apk without Gradle: aapt2 + javac + d8 + zipalign + apksigner.
# Requires JDK 17 and Android build-tools/platform (set SDK* below or via env).
set -e
HERE=$(cd "$(dirname "$0")" && pwd)
JAVA_HOME=${JAVA_HOME:-/workspace/tools/jdk}
BT=${BT:-/workspace/tools/android-14}
PLATFORM_JAR=${PLATFORM_JAR:-/workspace/tools/android-34/android.jar}
PATH="$JAVA_HOME/bin:$PATH"; export PATH JAVA_HOME

# the game lives once, in ../web, and is copied into assets for every build
if [ -f "$HERE/../web/WorldExplorer.html" ]; then
  mkdir -p "$HERE/assets/game"
  cp "$HERE/../web/"*.html "$HERE/assets/game/"
fi

OUT="$HERE/build"
rm -rf "$OUT"; mkdir -p "$OUT/gen" "$OUT/obj" "$OUT/dex"

mkdir -p "$OUT/res"
"$BT/aapt2" compile --dir "$HERE/res" -o "$OUT/res"
"$BT/aapt2" link -o "$OUT/base.apk" -I "$PLATFORM_JAR" \
  --manifest "$HERE/AndroidManifest.xml" \
  --java "$OUT/gen" -A "$HERE/assets" \
  --min-sdk-version 23 --target-sdk-version 34 \
  "$OUT"/res/*.flat

javac -source 8 -target 8 -nowarn -bootclasspath "$PLATFORM_JAR" -cp "$PLATFORM_JAR" \
  -d "$OUT/obj" $(find "$HERE/java" "$OUT/gen" -name '*.java')

"$BT/d8" --lib "$PLATFORM_JAR" --min-api 23 --output "$OUT/dex" $(find "$OUT/obj" -name '*.class')

python3 - "$OUT/base.apk" "$OUT/dex/classes.dex" <<'PY'
import sys, zipfile, shutil
apk, dex = sys.argv[1], sys.argv[2]
tmp = apk + '.tmp'
with zipfile.ZipFile(apk) as src, zipfile.ZipFile(tmp, 'w', zipfile.ZIP_DEFLATED, compresslevel=6) as dst:
    for it in src.infolist():
        data = src.read(it.filename)
        dst.writestr(it, data, compress_type=zipfile.ZIP_DEFLATED)
    dst.write(dex, 'classes.dex', compress_type=zipfile.ZIP_DEFLATED)
shutil.move(tmp, apk)
print('classes.dex added')
PY

"$BT/zipalign" -f -p 4 "$OUT/base.apk" "$OUT/aligned.apk"

KS="$HERE/keystore.jks"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -alias worldexplorer -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass worldexplorer2026 -keypass worldexplorer2026 \
    -dname "CN=World Explorer, O=om2025, C=IR"
fi

"$BT/apksigner" sign --ks "$KS" --ks-pass pass:worldexplorer2026 --key-pass pass:worldexplorer2026 \
  --v1-signing-enabled true --v2-signing-enabled true \
  --out "$HERE/WorldExplorer.apk" "$OUT/aligned.apk"

"$BT/apksigner" verify --print-certs "$HERE/WorldExplorer.apk" | head -5
sha256sum "$HERE/WorldExplorer.apk"
ls -lh "$HERE/WorldExplorer.apk"
