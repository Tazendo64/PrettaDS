#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

KS_PATH="${KS_PATH:-$HOME/PrettaDS-release.jks}"
KS_ALIAS="${KS_ALIAS:-prettads}"
KS_PASS="${KS_PASS:-prettads2026}"

if [ ! -s "$KS_PATH" ]; then
  if [ -n "${PRETTADS_KEYSTORE_B64:-}" ]; then
    echo "$PRETTADS_KEYSTORE_B64" | base64 -d > "$KS_PATH"
  else
    keytool -genkeypair -v -keystore "$KS_PATH" -alias "$KS_ALIAS" \
      -keyalg RSA -keysize 2048 -validity 10000 \
      -storepass "$KS_PASS" -keypass "$KS_PASS" \
      -dname "CN=PrettaDS, OU=Emu, O=Tazendo64, L=Heredia, ST=Heredia, C=CR"
  fi
fi

export BUILD_VERSION_CODE="${BUILD_VERSION_CODE:-$((200 + ${GITHUB_RUN_NUMBER:-1}))}"
echo "==> Compilando PrettaDS (versionCode=$BUILD_VERSION_CODE)..."

cd android
chmod +x ./gradlew
./gradlew assembleRelease --no-daemon

RAW_APK=$(find app/build/outputs/apk/release -name "*.apk" | head -n 1)
test -s "$RAW_APK" || { echo "ERROR: No se encontro APK de salida"; exit 1; }

BUILD_TOOLS=$(ls -d "${ANDROID_HOME:-$ANDROID_SDK_ROOT}/build-tools"/* 2>/dev/null | sort -V | tail -n 1)
ZIPALIGN="${BUILD_TOOLS}/zipalign"
APKSIGNER="${BUILD_TOOLS}/apksigner"

ALIGNED_APK="$ROOT_DIR/PrettaDS-aligned.apk"
FINAL_APK="$ROOT_DIR/PrettaDS-Android.apk"

echo "==> Alineando APK con zipalign..."
"$ZIPALIGN" -f -p 4 "$RAW_APK" "$ALIGNED_APK"

echo "==> Firmando APK permanentemente con apksigner..."
"$APKSIGNER" sign \
  --ks "$KS_PATH" \
  --ks-key-alias "$KS_ALIAS" \
  --ks-pass "pass:$KS_PASS" \
  --key-pass "pass:$KS_PASS" \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$FINAL_APK" \
  "$ALIGNED_APK"

rm -f "$ALIGNED_APK"
"$APKSIGNER" verify --verbose "$FINAL_APK"
ls -lh "$FINAL_APK"
