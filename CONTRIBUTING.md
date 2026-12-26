# Guía de Contribución a PrettaDS

¡Gracias por tu interés en mejorar **PrettaDS**!

## Estructura del Proyecto
- `android/app/src/main/cpp/`: Motor nativo C++20, puente JNI, renderizado OpenGL ES 3.0 y shaders GLSL.
- `android/app/src/main/java/com/prettads/emu/`: Interfaz Android, gestor universal de BIOS, sensores, controles y red.
- `server/`: Servidor maestro universal en Python + SQLite y Relay UDP para partidas multijugador.

## Reglas para Pull Requests
1. No incluyas archivos propietarios de Nintendo (ROMs, BIOS, firmwares o volcados de NAND).
2. Verifica que la compilación de CMake y Gradle pase sin advertencias críticas antes de enviar cambios.
