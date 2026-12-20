<div align="center">
  <img src="assets/mascot.png" alt="PrettaDS Logo" width="160" />
  <h1>PrettaDS — Multi-Console Emulator & Cloud Suite</h1>
  <p><b>Emulador nativo de alto rendimiento para Game Boy Advance, Nintendo DS, Nintendo DSi y Nintendo 3DS</b></p>

  ![Creator](https://shields.io)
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

## 📦 Descargas (Windows `.exe`, Android y Linux `.zip`)

Ve a la sección **[Releases](../../releases)** (o a **[Actions](../../actions)**) de este repositorio para descargar los paquetes compilados automáticamente:
* **`PrettaDS.exe`** y **`PrettaDS-Windows-x64.zip`** (ejecutable directo y paquete portable para Windows).
* **`PrettaDS-Linux-x64.zip`** (binario nativo para Linux).
* **`PrettaDS-Android-Kit.zip`** (proyecto listo para compilar e instalar en Android).

---

## 🚀 Inicio Rápido del Servidor Maestro (`PrettaDS Master Server`)

```bash
cd server
python3 nexus_master_server.py
```
* **Panel Web de Monitoreo:** `http://127.0.0.1:8080`
* **Puertos:** `8080` (HTTP/eShop/API), `55435` (UDP Relay), `55436` (Universal AP Radar), `5353` (DNS WFC/Pretendo).

---

## 🕹️ Conexión con Consolas Físicas Originales (DS, DSi y 3DS)

**PrettaDS** puede enlazarse con consolas portátiles originales a través de Wi-Fi y las redes comunitarias:

### 1. En Nintendo DS / DS Lite / DSi Original
1. Enciende el servidor de **PrettaDS** y consulta la IP Wi-Fi local del dispositivo anfitrión (ej. `192.168.100.9`).
2. En tu **Nintendo DS o DSi**, ve a **Configuración de la consola → Internet → Ajustes de conexión** y edita tu red Wi-Fi *(en DS clásica usa una red abierta o WEP; en DSi funciona con WPA/WPA2 en juegos compatibles con DSi)*.
3. Cambia **Obtener DNS automáticamente** a **No** y configura:
   * **DNS Primario:** La IP de tu servidor **PrettaDS** (ej. `192.168.100.9`) o directamente **`95.217.77.181`** (*Wiimmfi*) / **`178.62.43.212`** (*Kaeru WFC*).
   * **DNS Secundario:** **`1.1.1.1`** o **`8.8.8.8`**.
4. Guarda los cambios, ejecuta la **Prueba de conexión** y entra al modo **Wi-Fi (WFC)** del juego para jugar e intercambiar con **PrettaDS**.

### 2. En Nintendo 3DS / 2DS Original
1. Asegúrate de contar con **Luma3DS** (*Enable loading external FIRMs and modules* y *Enable game patching* activados), **Nimbus** (selector de Pretendo Network) y **NetPass**.
2. Abre **Nimbus**, selecciona **Pretendo** y dentro de **PrettaDS** activa **`3DS: Comunidad Pretendo & NetPass`**.
3. Ambas consolas compartirán salas multijugador, lista de amigos, **Miiverse (Juxtaposition)** y **StreetPass Relay**.

---

## 👑 Creador y Propietario (Owner)

* **Tazendo64** — *Creador, Arquitecto y Owner oficial de **PrettaDS** y **PrettaDS Master Server**.*

---

## ❤️ Créditos e Inspiración

Este proyecto nace desde el cariño y el respeto hacia los desarrolladores que marcaron mi infancia y demostraron lo que es posible lograr en la preservación y emulación de consolas portátiles:

* **Equipo de Citra:** Por revolucionar la emulación de Nintendo 3DS y sentar las bases modernas del renderizado 3D portátil.
* **Arisotura (creadora de melonDS):** Por su increíble trabajo de ingeniería, precisión y conectividad Wi-Fi/Local en Nintendo DS y DSi.
* **Desarrolladores de My Boy!:** Por inspirar la comodidad, rapidez y experiencia táctil en Game Boy Advance que acompañó tantos momentos de mi infancia.
* **Comunidades de Preservación:** A quienes mantienen vivos los servidores y servicios en línea clásicos (**Wiimmfi**, **Kaeru WFC**, **Sudomemo**, **Pretendo Network**, **NetPass**, **mGBA** y **Libretro**).
