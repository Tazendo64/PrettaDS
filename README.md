[![Build APK](https://github.combuild.yml)](https://github.combuild.yml)
![Platform](https://shields.io)
![Architecture](https://shields.io)
![C++](https://shields.io)

<div align="center">
  <img src="android/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="PrettaDS Logo" width="140" />
  <h1>PrettaDS</h1>
  <p><strong>Emulador híbrido multi-sistema para Nintendo DS, Nintendo DSi, Nintendo 3DS y Game Boy Advance</strong></p>
</div>

---

## Acerca del Proyecto

**PrettaDS** es una plataforma de emulación híbrida desarrollada para reunir en una sola interfaz fluida a toda la familia portátil de doble pantalla y su predecesora directa (**Nintendo DS**, **Nintendo DSi**, **Nintendo 3DS** y **Game Boy Advance**), permitiendo tanto el juego directo como la interacción auténtica entre consolas y firmwares oficiales.

---

## Funciones Reales e Híbridas

### 1. Arquitectura Híbrida Multi-Consola
* **Soporte unificado:** Ejecuta títulos de **Nintendo DS (`.nds`)**, **Nintendo DSi (`.dsi` / DSiWare)**, **Nintendo 3DS (`.3ds`, `.cci`, `.cxi`)** y **Game Boy Advance (`.gba`)** desde una misma biblioteca con detección automática de consola.
* **Cartucho GBA en 2.ª Ranura (Slot-2) Híbrido:** Permite acoplar un cartucho `.gba` simultáneamente en la ranura inferior de **Nintendo DS** (ideal para transferencia de Pokémon en *Pal Park*, desbloqueo de contenido dual-slot y arranque desde el Menú Nativo de DS).
* **Arranque con BIOS y Firmwares Oficiales:** Soporte nativo para ejecutar las secuencias y menús del sistema utilizando dumps reales (`bios7.bin`, `bios9.bin`, `firmware.bin`, `dsi_bios7/9/firmware/nand.bin`, `boot9.bin`, `boot11.bin`, `3ds_homemenu.cxi` y `gba_bios.bin`) o arranque directo sin BIOS.

### 2. Interfaz y Configuración por Juego
* **Ajustes individuales por ROM:** Personalización independiente para cada título (modo de arranque con o sin BIOS, acoplamiento de cartucho GBA Slot-2, fuente de micrófono y disposición de pantallas).
* **Disposición flexible de pantallas:** Modos vertical (arriba/abajo), horizontal (lado a lado), pantalla única y controles táctiles responsivos.
* **Gestor inteligente de archivos de sistema:** Identificación y organización automática de BIOS, firmwares y archivos de NAND en sus directorios correspondientes.

### 3. Audio, Rendimiento e Integraciones
* **Motor de audio OpenSL ES remuestreado a 48 kHz:** Mezcla y remuestreo lineal en tiempo real para mantener sonido nítido y sin cortes al alternar entre consolas con distintas frecuencias nativas (`32.7 kHz` / `48 kHz`).
* **Estados de guardado y rebobinado:** Guardado rápido en memoria y soporte de retroceso en tiempo real.
* **RetroAchievements:** Integración de perfil para seguimiento de logros en títulos compatibles.

---

## Agradecimientos e Inspiración

**PrettaDS** existe gracias al trabajo abierto, la investigación técnica y la dedicación de las comunidades que hicieron posible la preservación de estas consolas:

* **Equipo de melonDS (Arisotura y colaboradores) & melonDS DS (JesseTG):** Por su extraordinaria precisión en la emulación de Nintendo DS, Nintendo DSi y la conectividad de doble ranura (Slot-1 + Slot-2).
* **Equipo de Citra y comunidad de preservación 3DS:** Por sentar las bases de la emulación de Nintendo 3DS, el descifrado de títulos y la arquitectura gráfica portátil moderna.
* **Equipo de mGBA (endrift y colaboradores):** Por el estándar de oro en precisión y rendimiento para Game Boy Advance.
* **Libretro / RetroArch:** Por la interfaz estándar de núcleos multiplataforma que permite integrar estos motores de forma modular en Android.

---

<div align="center">
  <img src="docs/assets/thanks.gif" alt="Gracias por descargar PrettaDS" width="180" />
  <h3>¡GRACIAS POR DESCARGAR PRETTADS!</h3>
</div>


## Compatibilidad de BIOS, Firmwares y NAND (Auto-Detector Universal)

PrettaDS identifica automáticamente cualquier archivo binario o paquete `.zip` por su firma y tamaño exacto:

| Consola | Archivo(s) Requeridos | Tamaño Exacto | Funciones Desbloqueadas |
| :--- | :--- | :--- | :--- |
| **Game Boy Advance** | `gba_bios.bin` | `16 KB` | Logo oficial de arranque y llamadas SWI nativas |
| **Nintendo DS** | `bios7.bin`, `bios9.bin`, `firmware.bin` | `16 KB` / `4 KB` / `256 KB` | Menú nativo DS, PictoChat, Descarga DS y perfil de usuario |
| **Nintendo DSi** | `dsi_bios7.bin`, `dsi_bios9.bin`, `dsi_firmware.bin`, `dsi_nand.bin` | `64 KB` / `64 KB` / `128 KB` / `~240 MB` | Menú DSi completo, DSiWare, Cámara DSi y DSi Sound |
| **Nintendo 3DS** | `boot9.bin`, `boot11.bin`, `aes_keys.txt` | `64 KB` / `64 KB` / Variable | Descifrado de títulos, Mii Maker, Plaza Mii y Amiibo NFC |
