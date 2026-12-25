#!/usr/bin/env bash
# Pruebas funcionales en Android/Termux del bridge JNI y de los .so del APK.
# Uso: bash scripts/run_bridge_tests.sh [ruta_al_APK]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TMP="${TMPDIR:-/data/data/com.termux/files/usr/tmp/opencode/prettads_work}/prettads_tests"
APK="${1:-$ROOT/PrettaDS-Android.apk}"
NDK_LIB="$PREFIX/opt/ndk-multilib/aarch64-linux-android/lib"
mkdir -p "$TMP/libs"
TARGET="aarch64-linux-android24"

echo "== 1) Pruebas funcionales del bridge (37 aserciones) =="
clang -target "$TARGET" -std=c++17 -O1 -g \
  -I "$ROOT/android/app/src/main/cpp" -I "$ROOT/scripts" \
  -L "$NDK_LIB" -L "$PREFIX/lib" \
  -llog -landroid -lOpenSLES -lGLESv3 -lEGL -ldl -lm -lc++_shared \
  -o "$TMP/test_bridge" "$ROOT/scripts/test_bridge.cpp"
"$TMP/test_bridge"

echo "== 2) Carga real de libprettads_core.so y cores del APK (56 aserciones) =="
unzip -o -q "$APK" 'lib/arm64-v8a/*' -d "$TMP/libs"
clang -target "$TARGET" -std=c++17 -O1 \
  -L "$PREFIX/lib" -lc++_shared -ldl -o "$TMP/test_so_runtime" "$ROOT/scripts/test_so_runtime.cpp"
LD_LIBRARY_PATH="$TMP/libs/lib/arm64-v8a" "$TMP/test_so_runtime" "$TMP/libs/lib/arm64-v8a"

echo "== 3) Init/deinit de los 3 cores libretro con RETRO_ENVIRONMENT =="
clang -target "$TARGET" -std=c++17 -O1 \
  -L "$PREFIX/lib" -lc++_shared -ldl -o "$TMP/test_core_smoke" "$ROOT/scripts/test_core_smoke.cpp"
for core in libmelondsds_libretro_android.so libmgba_libretro_android.so libcitra_libretro_android.so; do
  LD_LIBRARY_PATH="$TMP/libs/lib/arm64-v8a" "$TMP/test_core_smoke" "$TMP/libs/lib/arm64-v8a/$core" 2>&1 | grep -E 'INFO:|RESULT:|FAIL'
done

echo "== 4) Interposicion NFC del shim contra el core Citra (12 aserciones) =="
clang -target "$TARGET" -std=c++17 -O1 \
  -L "$PREFIX/lib" -lc++_shared -ldl -o "$TMP/test_nfc_shim" "$ROOT/scripts/test_nfc_shim.cpp"
LD_LIBRARY_PATH="$TMP/libs/lib/arm64-v8a" \
  "$TMP/test_nfc_shim" "$TMP/libs/lib/arm64-v8a/libpretta_shim.so" \
  "$TMP/libs/lib/arm64-v8a/libcitra_libretro_android.so"
echo "TODAS LAS PRUEBAS PASARON"
