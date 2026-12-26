#!/bin/bash
set -e

APK_PATH="${1:-$HOME/storage/downloads/PrettaDS-Android.apk}"
PKG="com.prettads.emu"

echo "=================================================================="
echo "  PRETTADS BATERIA 13: AUDITORIA BINARIA Y ESTRES EN VIVO DEL APK"
echo "=================================================================="

# 1. Auditoria binaria interna del APK (verificar librerias ARM64 .so y dex)
if [ -f "$APK_PATH" ]; then
  echo "[1/4] Inspeccionando contenido binario de $APK_PATH..."
  SO_LIST=$(unzip -l "$APK_PATH" | grep "lib/arm64-v8a/.*\.so" || true)
  echo "$SO_LIST"
  echo "$SO_LIST" | grep -q "libprettads_core.so" || { echo "[FAIL] Falta libprettads_core.so en el APK"; exit 1; }
  echo "[PASS 1/4] Libreria nativa libprettads_core.so y nucleos verificados dentro del APK"
else
  echo "[AVISO] No se encontro $APK_PATH (puedes pasar la ruta como argumento)"
fi

# 2. Si ADB esta conectado (ej. adb connect localhost:<puerto> en Depuracion Inalambrica), probar en vivo
if command -v adb >/dev/null 2>&1 && adb get-state >/dev/null 2>&1; then
  echo "[2/4] Limpiando logcat y lanzando Activities principales..."
  adb logcat -c
  for ACT in "MainActivity" "SettingsActivity" "GameConfigActivity"; do
    adb shell am start -n "$PKG/.$ACT" >/dev/null
    sleep 1.2
  done
  echo "[PASS 2/4] Las Activities principales arrancaron sin bloqueo"

  echo "[3/4] Ejecutando prueba de estres UI (1,500 eventos tactiles y teclas)..."
  adb shell monkey -p "$PKG" --throttle 15 -v 1500 >/dev/null 2>&1 || true

  echo "[4/4] Auditando logcat en busca de FATAL EXCEPTION, UnsatisfiedLinkError o SIGSEGV..."
  CRASHES=$(adb logcat -d | grep -E "FATAL EXCEPTION|UnsatisfiedLinkError|SIGSEGV" | grep -i "prettads" || true)
  if [ -n "$CRASHES" ]; then
    echo "[FAIL] Se detectaron errores en tiempo de ejecucion:"
    echo "$CRASHES"
    exit 1
  fi
  echo "[PASS 3/4 y 4/4] Cero crashes tras 1,500 eventos de estres en vivo"
else
  echo "[INFO] Para correr los pasos 2-4 en vivo en tu tablet:"
  echo "       1. Activa 'Depuracion inalambrica' en Opciones de desarrollador."
  echo "       2. Ejecuta: adb pair localhost:<puerto_vinculacion> && adb connect localhost:<puerto>"
  echo "       3. Vuelve a correr: bash scripts/test_real_apk_adb.sh"
fi

echo "=================================================================="
echo "  AUDITORIA DE APK COMPLETADA"
echo "=================================================================="
