<div align="center">
  <img src="assets/mascot.png" alt="PrettaDS Logo" width="160" />
  <h1>PrettaDS — Multi-Console Emulator & Cloud Suite</h1>
  <p><b>Emulador nativo de alto rendimiento para Game Boy Advance, Nintendo DS, Nintendo DSi y Nintendo 3DS</b></p>

  ![Platforms](https://shields.io)
  ![C++20](https://shields.io)
  ![Consoles](https://shields.io)
</div>

---

## ✨ Características Principales

| Categoría | Funciones Incluidas |
| :--- | :--- |
| **🎮 4 Consolas en 1** | Núcleos nativos Libretro ARM64/x64 para **GBA (mGBA)**, **DS / DSi (melonDS)** y **3DS (Citra)** con **JIT Dinámico** y escalado interno **1x a 4x HD**. |
| **📱 Interfaz Adaptativa** | Diseño moderno redondeado (*Pretta Mascot Edition*) que se adapta automáticamente a **Celular Vertical, Tablet, PC y TV**, además de ajustarse a **Gama Baja, Media o Alta**. |
| **🌐 Host Universal AP & Red** | Punto de acceso local estilo *melonDS AP* para las 4 consolas con **Soporte Anti-Caída (Failover)**, **Cross-Play (DS ↔ DSi ↔ 3DS)** y **Multijugador Local / LAN / Online**. |
| **🛒 Servicios & Bypass** | **eShop**, **SpotPass**, **Bypass de Apagón WFC / Nintendo Network**, **Amiibo NFC** (generador + importador `.bin`), **Perfil Mii** y **RetroAchievements**. |
| **🛡️ Seguridad & Rendimiento** | **Leyes de Tráfico (QoS)**, **Detector Anti-Cheat** en partidas online, **Rebobinado (Rewind)**, **Save States**, **Shaders OpenGL** y **Texturas HD**. |

---

## 📦 Descargas (Windows `.exe`, Android `.apk` y `.zip`)

Ve a la pestaña **[Actions](../../actions)** (o **[Releases](../../releases)**) de este repositorio para descargar los paquetes compilados automáticamente:
* **`PrettaDS-Windows-x64.zip`** (contiene **`PrettaDS.exe`**, `assets/` y el servidor maestro).
* **`PrettaDS-Android.apk`** (instalador directo para teléfonos y tablets Android).
* **`PrettaDS-Linux-x64.zip`** (binario nativo para Linux).

---

## 🚀 Inicio Rápido del Servidor Maestro (`PrettaDS Master Server`)

```bash
cd server
python3 nexus_master_server.py
```
* **Panel Web de Monitoreo:** `http://127.0.0.1:8080`
* **Puertos:** `8080` (HTTP/eShop/API), `55435` (UDP Relay), `55436` (Universal AP Radar), `5353` (DNS WFC/Pretendo).
