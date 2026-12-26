#!/usr/bin/env bash
# Builds dist/TahaAddonInstaller.apk with the plain SDK tools (no Gradle).
# Requires: JDK 17, Android build-tools + platform (ANDROID_HOME), python3.

set -euo pipefail

ROOT=$(cd "$(dirname "$0")/.." && pwd)
APP="$ROOT/android-app"
SDK=${ANDROID_HOME:-$HOME/android-sdk}
JAVA_HOME=${JAVA_HOME:-$HOME/jdk17}
OUT="$APP/build"
KEYSTORE=${TAHA_KEYSTORE:-$HOME/.taha/keystore.jks}
STORE_PASS=${TAHA_STORE_PASS:-taha-sideload}

BT=$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -1)
PLATFORM=$(ls -d "$SDK"/platforms/android-* 2>/dev/null | sort -V | tail -1)
if [ -z "$BT" ] || [ -z "$PLATFORM" ]; then
    echo "Android SDK not found under $SDK (build-tools and platforms/android-* are required)" >&2
    exit 1
fi
JAR="$PLATFORM/android.jar"
export PATH="$JAVA_HOME/bin:$PATH"

echo "== resources =="
rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/test"
python3 "$APP/make_icon.py"
"$BT/aapt2" compile --dir "$APP/res" -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/app.ap_" -I "$JAR" \
    --manifest "$APP/AndroidManifest.xml" \
    --min-sdk-version 24 --target-sdk-version 33 \
    "$OUT/res.zip"

echo "== javac =="
javac -nowarn -source 8 -target 8 -bootclasspath "$JAR" -classpath "$JAR" \
    -d "$OUT/classes" $(find "$APP/src" -name '*.java')

echo "== desugar (d8) =="
"$BT/d8" --lib "$JAR" --min-api 24 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')

echo "== package =="
cp "$OUT/app.ap_" "$OUT/unsigned.apk"
python3 - "$OUT/unsigned.apk" "$OUT/dex/classes.dex" <<'PY'
import sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, "a", zipfile.ZIP_DEFLATED) as archive:
    archive.write(dex, "classes.dex")
PY
"$BT/zipalign" -p -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "== sign =="
mkdir -p "$(dirname "$KEYSTORE")"
if [ ! -f "$KEYSTORE" ]; then
    keytool -genkeypair -keystore "$KEYSTORE" -alias taha -keyalg RSA -keysize 2048 \
        -validity 10950 -storepass "$STORE_PASS" -keypass "$STORE_PASS" \
        -dname "CN=Taha Addon Installer, O=Taha, C=IR" >/dev/null 2>&1
fi
mkdir -p "$ROOT/dist"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass "pass:$STORE_PASS" --key-pass "pass:$STORE_PASS" \
    --min-sdk-version 24 --out "$ROOT/dist/TahaAddonInstaller.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --print-certs "$ROOT/dist/TahaAddonInstaller.apk" | head -3

echo "== pack reader test on real archives =="
SAMPLE_ADDON="$ROOT/dist/TahaWand.mcaddon"
SAMPLE_NESTED="$ROOT/dist/TahaWand-nested.mcaddon"
SAMPLE_SINGLE="$ROOT/dist/TahaWand-BP.mcpack"
if [ -f "$SAMPLE_ADDON" ] && [ -f "$SAMPLE_NESTED" ] && [ -f "$SAMPLE_SINGLE" ]; then
    javac -nowarn -d "$OUT/test" \
        "$APP/src/com/taha/installer/Json.java" \
        "$APP/src/com/taha/installer/PackReader.java" \
        "$APP/test/PackReaderTest.java"
    RUN_ARGS=("$SAMPLE_ADDON" "$SAMPLE_NESTED" "$SAMPLE_SINGLE")
    if [ -f "${ROPE_ADDON:-/tmp/ref/rope_1.0.mcaddon}" ]; then
        RUN_ARGS+=("${ROPE_ADDON:-/tmp/ref/rope_1.0.mcaddon}")
    fi
    java -cp "$OUT/test" PackReaderTest "${RUN_ARGS[@]}"
else
    echo "skipped: sample add-on archives not found (app-only checkout)"
fi

echo
ls -l "$ROOT/dist/TahaAddonInstaller.apk"
"$BT/aapt2" dump badging "$ROOT/dist/TahaAddonInstaller.apk" | grep -E "^package|^application-label|sdkVersion|targetSdkVersion"
