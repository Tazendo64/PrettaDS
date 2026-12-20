with open("src/libretro_loader.hpp", "r") as f:
    c = f.read()

# 1. Añadir soporte de variables de núcleo (Wi-Fi DNS, modo DSi, Boot BIOS) y puerto 2 (Multijugador)
if "struct retro_variable" not in c:
    c = c.replace(
        "struct retro_game_info {",
        "struct retro_variable { const char* key; const char* value; };\nstruct retro_game_info {"
    )

if "bootBios" not in c:
    c = c.replace(
        "static inline std::string customDns = \"127.0.0.1\";",
        "static inline std::string customDns = \"167.86.108.126\";\n"
        "    static inline bool useDsiMode = false;\n"
        "    static inline bool bootToBios = false;\n"
        "    static inline bool wifiEnabled = true;\n"
        "    static inline uint16_t remotePadMask = 0;"
    )

# 2. Responder a RETRO_ENVIRONMENT_GET_VARIABLE (cmd == 15) para pasar DNS, Wi-Fi y modo DSi a melonDS/mGBA
old_env = """    static bool EnvironmentCallback(unsigned cmd, void* data) {
        if (cmd == 10) { pixelFormat = *(unsigned*)data; return true; }
        if (cmd == 9)  { *(const char**)data = sysDir.c_str(); return true; }
        if (cmd == 31) { *(const char**)data = saveDir.c_str(); return true; }
        if (cmd == 3)  { *(bool*)data = true; return true; }
        return false;
    }"""

new_env = """    static bool EnvironmentCallback(unsigned cmd, void* data) {
        if (cmd == 10) { pixelFormat = *(unsigned*)data; return true; }
        if (cmd == 9)  { *(const char**)data = sysDir.c_str(); return true; }
        if (cmd == 31) { *(const char**)data = saveDir.c_str(); return true; }
        if (cmd == 3)  { *(bool*)data = true; return true; }
        if (cmd == 15 && data) { // RETRO_ENVIRONMENT_GET_VARIABLE
            auto* var = (retro_variable*)data;
            if (!var->key) return false;
            std::string k(var->key);
            if (k.find("dns") != std::string::npos) { var->value = customDns.c_str(); return true; }
            if (k.find("console_mode") != std::string::npos) { var->value = useDsiMode ? "dsi" : "ds"; return true; }
            if (k.find("boot_directly") != std::string::npos) { var->value = bootToBios ? "disabled" : "enabled"; return true; }
            if (k.find("wifi") != std::string::npos) { var->value = wifiEnabled ? "enabled" : "disabled"; return true; }
            if (k.find("use_bios") != std::string::npos) { var->value = bootToBios ? "ON" : "OFF"; return true; }
        }
        return false;
    }"""
c = c.replace(old_env, new_env)

# 3. Permitir entrada del Jugador 2 (port == 1) desde red LAN
c = c.replace(
    "if (port != 0) return 0;",
    "if (port == 1 && device == 1 && id < 16) return (remotePadMask & (1 << id)) ? 1 : 0;\n        if (port != 0) return 0;"
)

# 4. Permitir arrancar solo la BIOS (romPath vacío)
old_open = """        std::ifstream f(romPath, std::ios::binary | std::ios::ate);
        if (!f) { err = "No se abrio ROM"; return false; }
        size_t sz = f.tellg(); f.seekg(0); std::vector<char> d(sz); f.read(d.data(), sz);
        retro_game_info info{romPath.c_str(), d.data(), sz, nullptr};
        if (!retro_load_game(&info)) { err = "Nucleo rechazo ROM"; return false; }"""

new_open = """        if (romPath.empty()) {
            currentRomStem = "BIOS_SYSTEM";
            if (!retro_load_game(nullptr)) { err = "Este nucleo requiere ROM o BIOS valida"; return false; }
        } else {
            std::ifstream f(romPath, std::ios::binary | std::ios::ate);
            if (!f) { err = "No se abrio ROM"; return false; }
            size_t sz = f.tellg(); f.seekg(0); std::vector<char> d(sz); f.read(d.data(), sz);
            retro_game_info info{romPath.c_str(), d.data(), sz, nullptr};
            if (!retro_load_game(&info)) { err = "Nucleo rechazo ROM"; return false; }
        }"""
c = c.replace(old_open, new_open)

with open("src/libretro_loader.hpp", "w") as f:
    f.write(c)
print("Wi-Fi, DNS, BIOS y Multijugador LAN agregados a libretro_loader.hpp OK")
