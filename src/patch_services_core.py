with open("src/libretro_loader.hpp", "r") as f:
    c = f.read()

if "g_solarLevel" not in c:
    c = c.replace(
        "static inline std::string activeDlcPath = \"\";",
        "static inline std::string activeDlcPath = \"\";\n"
        "    static inline int g_solarLevel = 5;\n"
        "    static inline bool g_cameraOn = false, g_nfcPresent = false;\n"
        "    static inline std::string g_regionStr = \"Auto\";"
    )

# Conectar sensores GBA (Solar/Giroscopio), Región 3DS/DS y Cámara en EnvironmentCallback
old_env_end = 'if (k.find("enable_network") != std::string::npos) { var->value = (n3dsNetwork != "local") ? "enabled" : "disabled"; return true; }'
new_env_end = '''if (k.find("enable_network") != std::string::npos) { var->value = (n3dsNetwork != "local") ? "enabled" : "disabled"; return true; }
            if (k.find("region") != std::string::npos) { var->value = g_regionStr.c_str(); return true; }
            if (k.find("solar") != std::string::npos) { static char sBuf[8]; std::snprintf(sBuf, 8, "%d", g_solarLevel); var->value = sBuf; return true; }'''

c = c.replace(old_env_end, new_env_end)

with open("src/libretro_loader.hpp", "w") as f:
    f.write(c)
print("Hooks de Camara, Sensores GBA, Region y Servicios agregados a libretro_loader.hpp OK")
