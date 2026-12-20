# PrettaDS — Emulador Multiplataforma (DS, DSi, 3DS & GBA)

**PrettaDS** es un emulador moderno y multiplataforma desarrollado para **Android**, **Windows** y **Linux**, diseñado para ejecutar juegos de **Nintendo DS, Nintendo DSi, Nintendo 3DS y Game Boy Advance** con aceleración por GPU, audio de baja latencia, multijugador en red y herramientas avanzadas para fans y creadores de ROM hacks.

---

## Tabla de Compatibilidad por Consola

| Consola | Motor / Núcleo | Formatos Soportados | Funciones Destacadas |
| :--- | :--- | :--- | :--- |
| **Nintendo DS** | `melonDS` | `.nds`, `.ids` | Dual-Slot (cartucho GBA en Slot-2), Wiimmfi / Kaeru WFC, micrófono, cierre de tapa, intercambio de pantallas (`SWAP`) y arranque de BIOS/Firmware. |
| **Nintendo DSi** | `melonDS` | `.dsi`, `.app`, `dsi_nand.bin` | Arranque completo de Menú DSi NAND, DSiWare, Flipnote Studio (Sudomemo) y micrófono. |
| **Nintendo 3DS** | `Citra` | `.3ds`, `.cci`, `.cxi`, `.3dsx`, `.cia` | Stick analógico virtual (*Circle Pad*), texturas personalizadas HD, salas multijugador LAN / Pretendo y cierre de tapa. |
| **Game Boy Advance** | `mGBA` | `.gba`, `.agb` | 60 FPS nativos, sensor solar (*Boktai*), vibración háptica (*Rumble Pak*), enlace Cable Link local y vínculo Dual-Slot con DS. |

---

## Características Principales

* **Motor Gráfico GPU OpenGL ES 3.0 + Shaders GLSL:** Filtros en vivo (*Nítido HD*, *Matriz LCD Portátil*, *Scanlines CRT* y *Bilineal*), marcos decorativos (*Bezels*) y cambio rápido de disposición de pantallas (`⇄ SWAP`).
* **Audio Nativo OpenSL ES + Respuesta Háptica:** Sonido estéreo de baja latencia sincronizado con vibración física (*Rumble Pak*) y gestos laterales táctiles para brillo y volumen.
* **Controles Versátiles:** Controles táctiles personalizables con editor visual arrastrable, perfiles individuales por juego y soporte nativo para mandos físicos Bluetooth/USB (Xbox, PlayStation, Gamesir, 8BitDo).
* **Guardado Inteligente y Rebobinado:** 5 ranuras independientes con miniatura PNG + Auto-Save al salir, rebobinado rápido (`Rewind`), capturas de pantalla HD en galería y sincronización con **Google Drive**.
* **Herramientas Avanzadas:**
  * **Parcheador Nativo de ROM Hacks:** Aplica parches `.ips`, `.ups` y `.bps` directamente sobre tus ROMs limpias desde la app.
  * **Base de Datos de Trucos (`.cht`):** Activa y desactiva códigos *Action Replay* / *GameShark* mediante casillas de verificación.
  * **Transferencia Wi-Fi Local (Tablet ↔ PC):** Servidor HTTP integrado en puerto `8080` para descargar partidas `.sav` y estados desde el navegador sin cables.
  * **Backup Total `.zip` y Accesos Directos:** Exporta/restaura toda tu configuración en un archivo `.zip` y crea accesos directos con portada en el escritorio de Android.

---

## Descargas Oficiales

Descarga la última versión compilada automáticamente para tu dispositivo desde la sección de **[Releases](https://github.com)**:
* **Android (ARM64):** `PrettaDS-vX.X.X-Android.apk`
* **Windows (x64):** `PrettaDS-vX.X.X-Windows-x64.zip`
* **Linux (x64):** `PrettaDS-vX.X.X-Linux-x64.zip`
