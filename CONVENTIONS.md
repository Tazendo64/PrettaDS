# Arquitectura y Reglas de PrettaDS
- Proyecto: Emulador multiplataforma (DS, DSi, 3DS, GBA) para Android, Windows y Linux.
- Stack: C++20, SDL2, OpenGL / OpenGL ES 3.0, OpenSL ES, Dear ImGui, Kotlin (UI Android), Libretro cores (melonDS, Citra, mGBA).
- Reglas estrictas:
  1. Mantener compatibilidad con NDK 26 / ARM64 y compilación cruzada en GitHub Actions.
  2. No modificar rutas de sysdata/BIOS ni romper el audio OpenSL ES 48 kHz sin pedirlo.
  3. Hacer cambios mínimos y limpios sin borrar funciones existentes.
