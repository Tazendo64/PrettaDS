# Reconstrucción del APK PrettaDS (deconstruir → arreglar → reconstruir)

Procedimiento usado para la reconstrucción publicada en el release
`rebuilt-7.2.0-jni-fix` (base `v7.2.0.1798079994`).

## Herramientas
- `openjdk-17`, `apktool` 3.0.3, `smali` 3.0.9 (+ dependencias), `aapt`/`aapt2`,
  `apksigner` de Android build-tools 34, Python 3.

## Pasos
1. **Deconstruir**
   ```bash
   apktool d -o decoded PrettaDS-Android.apk
   ```
   En Termux/aarch64, `apktool b` falla porque el `aapt2` embebido es x86-64 y además
   rechaza los nombres de recurso generados con prefijo `$` (drawables de `animated-vector`).
   Por eso se reconstruye el `classes.dex` por separado y se reempaquetan los recursos binarios
   originales sin recompilarlos.

2. **Corregir errores críticos**
   Verificar que cada `external fun` de `PrettaCoreBridge.kt` tenga símbolo exportado en
   `libprettads_core.so` (`readelf --dyn-syms -W`):
   ```bash
   comm -23 <(grep -oP 'external fun \K\w+' .../PrettaCoreBridge.kt | sort -u) \
            <(readelf --dyn-syms -W .../libprettads_core.so | grep -oP 'PrettaCoreBridge_\K\w+' | sort -u)
   ```
   Las 4 funciones ausentes (`nativeLoadAmiibo`, `nativeSetWfcDns`,
   `nativeSetPadMask`, `nativeTouch`) se **implementaron de verdad** en
   `android/app/src/main/cpp/pretta_jni_bridge.cpp` y se devolvieron a `external fun` en
   `PrettaCoreBridge.kt`, de modo que las 49 declaraciones JNI tienen símbolo exportado:
   - `nativeLoadAmiibo`: valida el volcado NTAG215 (≥540 B y cabecera `0x04`) y lo monta
     como `amiibo_active.bin` en `sdmc/amiibo` y `Citra/sdmc/amiibo`; si se llama antes
     de `nativeLoadGame` queda pendiente y se monta al arrancar el core.
   - `nativeSetWfcDns`: actualiza `g_dnsPrimary`, la variable `melonds_firmware_wfc_dns`,
     `PRETTADS_WFC_DNS` y marca `g_varsDirty` para que `RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE`
     aplique el cambio en caliente en melonDS DS (antes el bridge devolvía siempre `false`).
   - `nativeSetPadMask`: combina la máscara de botones físicos/Wi‑Fi con `g_joypadMask`
     en `cb_input_state` sin borrar los botones táctiles.
   - `nativeTouch`: convierte coordenadas normalizadas `[0..1]` al rango de
     `RETRO_DEVICE_POINTER` (`-32767..32767`) y actualiza `g_touchX/Y/Pressed`.

   Compilación del `.so` en Termux (clang target `aarch64-linux-android24`):
   ```bash
   clang -target aarch64-linux-android24 -std=c++17 -O3 -ffast-math -fPIC -shared \
     -L $PREFIX/opt/ndk-multilib/aarch64-linux-android/lib -L $PREFIX/lib \
     -llog -landroid -lOpenSLES -lGLESv3 -lEGL -ldl -lm -lc++_shared \
     -Wl,--no-undefined -o libprettads_core_new.so \
     android/app/src/main/cpp/pretta_jni_bridge.cpp
   ```

3. **Reensamblar `classes.dex`**
   ```bash
   java -cp "smali.jar:deps/*:apktool.jar" com.android.tools.smali.smali.Main \
        assemble -a 24 -j 4 -o classes_fixed.dex decoded/smali
   ```

4. **Reempaquetar alineado a 4 bytes**
   ```bash
   python3 scripts/repack_apk.py PrettaDS-Android.apk classes_fixed.dex aligned.apk \
     "lib/arm64-v8a/libprettads_core.so=libprettads_core_new.so"
   ```
   Conserva entradas, orden, compresión y metadatos originales; reemplaza `classes.dex` y
   `libprettads_core.so` (pares `nombre=ruta` opcionales) y elimina la firma anterior.
   Alinea las entradas `STORED` a 4 bytes (equivalente a `zipalign -p 4`).

5. **Firmar y verificar**
   ```bash
   apksigner sign --ks ~/PrettaDS-release.jks --ks-key-alias prettads \
     --ks-pass pass:prettads123 --key-pass pass:prettads123 \
     --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
     --out PrettaDS-Android.apk aligned.apk
   apksigner verify --verbose --print-certs PrettaDS-Android.apk
   aapt dump badging PrettaDS-Android.apk
   apktool d -o verify_decoded PrettaDS-Android.apk
   ```

## Pruebas funcionales en Android/Termux
```bash
bash scripts/run_bridge_tests.sh PrettaDS-Android.apk
```
Ejecuta binarios compilados con `clang -target aarch64-linux-android24` directamente en el dispositivo:
1. `scripts/test_bridge.cpp`: incluye el bridge real con `JNIEnv` simulado y verifica 37 casos
   (DNS whitespace/truncación/ variable update en caliente, pad mask combinada, touch
   normalizado con clamp y NaN/Inf, Amiibo válido/inválido/diferido, `jstring` nulo, etc.).
2. `scripts/test_so_runtime.cpp`: `dlopen` de `libprettads_core.so` + `dlsym` de los 49 símbolos
   JNI + `dlopen` de los 3 cores libretro y su API (56 aserciones).
3. `scripts/test_core_smoke.cpp`: `retro_init`/`retro_deinit` de melonDS DS, mGBA y Citra con
   `RETRO_ENVIRONMENT_GET_VARIABLE` / `GET_VARIABLE_UPDATE` (12 aserciones).
4. `scripts/test_nfc_shim.cpp`: interposición global de `Service::NFC::NfcDevice::NfcDevice`,
   enlace del handle real del core Citra vía `pretta_nfc_bind_core()` y seguridad sin
   dispositivo NFC (12 aserciones).

## NFC/Amiibo real sin recompilar Citra
`android/app/src/main/cpp/hash_shim.cpp` (compilado como `libpretta_shim.so`, cargado con
`RTLD_GLOBAL` antes del core) interpone los constructores `C1`/`C2` de
`Service::NFC::NfcDevice` para capturar la instancia viva y expone
`pretta_nfc_load_amiibo()`, que comprueba `GetCurrentState() == SearchingForTag (2)`
y llama al `LoadAmiibo` real exportado por `libcitra_libretro_android.so`, exigiendo
`TagFound (3)`. El bridge llama a `pretta_nfc_bind_core(g_coreHandle)` tras `dlopen`
y reintenta la inyección en un hilo diferido hasta que el servicio NFC esté inicializado.

## Estabilidad al cambiar BIOS/ROM y editor de controles
- `pretta_jni_bridge.cpp`: recuperación con `sigsetjmp`/`siglongjmp` en
  `nativeLoadGame` y `nativeStepFrame` (libera `g_coreMtx` y registra en `last_boot.log`
  en lugar de `_exit()`), `nativeUnload` bloquea el mutex y limpia todos los punteros
  `p_retro_*`, y se resetea el shim NFC al descargar.
- `scripts/patch_smali.py` + `PrettaStability.java`: handler de excepciones que encadena
  con el anterior, diálogo de error con "Reintentar"/"Volver" en vez de `finish()`
  automático, `nativeUnload` idempotente por Activity, importación de BIOS sin
  autocopias que truncaban archivos y preparación de ROM sin caché por nombre.
- `PrettaControlEditor.java`: diálogo modal de edición de controles (12 botones,
  captura de tecla/boton de mando físico, vista previa en vivo, detección de mandos
  USB/Bluetooth y teclado, receptores UDP de consola real 3DS :8889 / DS :9000 y
  restaurar mapeo), enganchado en `PrettaInputManager.showInputConfigDialog`.

## Nota sobre la firma
El workflow de CI genera una clave nueva en cada build cuando no existe el secreto
`KEYSTORE_B64`. Actualmente el repositorio tiene configurados los secretos
`KEYSTORE_B64`, `KEY_ALIAS=prettads` y `KEY_PASSWORD` con el keystore persistente
`~/PrettaDS-release.jks` (certificado SHA‑256
`ab209cd90e345514e2ee12a7174b68a0225696bc3e80b0d152b93b9fbd4c2b82`), verificado con un
build de `workflow_dispatch` (run `51497279871`). Así los builds futuros y el APK
reconstruido comparten certificado y permiten actualizar sin desinstalar.
La clave privada **no** se commitea al repositorio público.
