# PrettaDS (`v3.0.1`)

Emulador multiplataforma de código abierto para **Nintendo DS, Nintendo DSi, Nintendo 3DS y Game Boy Advance (GBA)** disponible para **Android, Windows y Linux**, diseñado con estética pixel-art **Carbón & Miel**.

- **Portal Web Oficial:** [https://prettads.is-a.dev](https://prettads.is-a.dev)
- **Descargas (APK / Windows / Linux):** [GitHub Releases](https://github.com/Tazendo64/PrettaDS/releases)

---

## Características Principales

### Núcleos y Rendimiento
- **Consolas soportadas:** Nintendo DS (`melonDS`), Nintendo DSi (`melonDS`), Nintendo 3DS (`Citra` / `Azahar`) y Game Boy Advance (`mGBA`).
- **Gráficos y Audio:** Renderizado acelerado por hardware con shaders **OpenGL ES 3.0 / OpenGL** y audio de baja latencia (**OpenSL ES** en Android / **SDL2** en escritorio).
- **Gestión de BIOS y Núcleos:** Importador integrado de archivos BIOS/firmware (`bios7.bin`, `bios9.bin`, `firmware.bin`, `aes_keys.txt`) y soporte para núcleos `.so` externos.

### Portal Web Integrado y Biblioteca Local
- **Portal Web (`CATALOGO WEB`):** Navegador **Carbón & Miel** integrado dentro de la app conectado a **`https://prettads.is-a.dev`** con descarga e importación automática en un toque.
- **ROMs Locales (`+ AGREGAR ROMS`):** Importación de archivos sueltos o carpetas completas (`.nds`, `.dsi`, `.3ds`, `.cci`, `.cia`, `.gba`) con descompresión automática de `.zip`.
- **Parcheador de ROM Hacks:** Soporte nativo para parches **IPS, UPS y BPS**.
- **Guardado y Herramientas:** 5 ranuras de *Save States* con miniaturas, rebobinado (*Rewind*), base de datos de trucos (`.cht`), carátulas 2D/3D y contador de tiempo de juego.
- **Controles:** Soporte para mandos Bluetooth/USB (incluyendo sticks analógicos de 3DS), vibración háptica y editor táctil arrastrable en pantalla.

### Conectividad, Respaldos y Actualizaciones
- **Servidor Host Wi-Fi y Multijugador:** Servidor local integrado (puerto `8080`) con servicio en primer plano y soporte para multijugador LAN / Cable Link.
- **Sincronización y Respaldo:** Sincronización con Google Drive, respaldo/restauración completa en `.zip` y actualizador **OTA** integrado.

---

## Instalación Rápida

1. Descarga el instalador para tu sistema desde **[Tazendo64/PrettaDS Releases](https://github.com/Tazendo64/PrettaDS/releases)**:
   - **Android:** `PrettaDS-v3.0.1-Android.apk`
   - **Windows:** `PrettaDS-v3.0.1-Windows-x64.zip`
   - **Linux:** `PrettaDS-v3.0.1-Linux-x64.zip`
2. Abre la app y añade tus juegos locales con **`+ AGREGAR ROMS`** o explora el portal desde **`CATALOGO WEB`**.
