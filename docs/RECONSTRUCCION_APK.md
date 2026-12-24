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
   Las 4 funciones sin implementación (`nativeLoadAmiibo`, `nativeSetWfcDns`,
   `nativeSetPadMask`, `nativeTouch`) se convirtieron en stubs seguros en `smali` y en Kotlin
   (commit `ab41cd4`) para evitar `UnsatisfiedLinkError`.

3. **Reensamblar `classes.dex`**
   ```bash
   java -cp "smali.jar:deps/*:apktool.jar" com.android.tools.smali.smali.Main \
        assemble -a 24 -j 4 -o classes_fixed.dex decoded/smali
   ```

4. **Reempaquetar alineado a 4 bytes**
   ```bash
   python3 scripts/repack_apk.py PrettaDS-Android.apk classes_fixed.dex aligned.apk
   ```
   Conserva entradas, orden, compresión y metadatos originales; reemplaza `classes.dex` y
   elimina la firma anterior. Alinea las entradas `STORED` a 4 bytes (equivalente a `zipalign -p 4`).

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

## Nota sobre la firma
El workflow de CI genera una clave nueva en cada build cuando no existe el secreto
`KEYSTORE_B64`. Actualmente el repositorio tiene configurados los secretos
`KEYSTORE_B64`, `KEY_ALIAS=prettads` y `KEY_PASSWORD` con el keystore persistente
`~/PrettaDS-release.jks` (certificado SHA‑256
`ab209cd90e345514e2ee12a7174b68a0225696bc3e80b0d152b93b9fbd4c2b82`), verificado con un
build de `workflow_dispatch` (run `51497279871`). Así los builds futuros y el APK
reconstruido comparten certificado y permiten actualizar sin desinstalar.
La clave privada **no** se commitea al repositorio público.
