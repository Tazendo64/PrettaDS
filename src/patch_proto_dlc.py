with open("src/libretro_loader.hpp", "r") as f:
    c = f.read()

if "gbaProtocol" not in c:
    c = c.replace(
        "static inline uint16_t remotePadMask = 0;",
        "static inline std::array<uint16_t, 4> multiPadMasks = {0, 0, 0, 0};\n"
        "    static inline std::string gbaProtocol = \"cable\"; // cable, wireless, off\n"
        "    static inline std::string dsProtocol = \"wifi\";   // wifi, nifi, off\n"
        "    static inline std::string n3dsNetwork = \"pretendo\"; // pretendo, nintendo, local\n"
        "    static inline std::string activeDlcPath = \"\";"
    )

# 1. Soporte de puertos 1 a 4 (port 0..3) para GBA Link / Multijugador 4P
old_port = "if (port == 1 && device == 1 && id < 16) return (remotePadMask & (1 << id)) ? 1 : 0;"
new_port = "if (port >= 1 && port < 4 && device == 1 && id < 16) return (multiPadMasks[port] & (1 << id)) ? 1 : 0;"
c = c.replace(old_port, new_port)

# 2. Variables de protocolo de juego para mGBA, melonDS y Citra/Azahar
old_var = 'if (k.find("use_bios") != std::string::npos) { var->value = bootToBios ? "ON" : "OFF"; return true; }'
new_var = '''if (k.find("use_bios") != std::string::npos) { var->value = bootToBios ? "ON" : "OFF"; return true; }
            if (k.find("gba_link") != std::string::npos || k.find("sio") != std::string::npos) { var->value = gbaProtocol.c_str(); return true; }
            if (k.find("wireless") != std::string::npos) { var->value = (gbaProtocol == "wireless") ? "ON" : "OFF"; return true; }
            if (k.find("nifi") != std::string::npos) { var->value = (dsProtocol == "nifi") ? "enabled" : "disabled"; return true; }
            if (k.find("is_new_3ds") != std::string::npos) { var->value = "New 3DS"; return true; }
            if (k.find("enable_network") != std::string::npos) { var->value = (n3dsNetwork != "local") ? "enabled" : "disabled"; return true; }'''
c = c.replace(old_var, new_var)

# 3. Cargar DLC / Actualización / Parche si existe uno seleccionado (retro_load_game_special)
if "retro_load_game_special" not in c:
    c = c.replace("bool (*retro_load_game)(const struct retro_game_info*) = nullptr;",
                  "bool (*retro_load_game)(const struct retro_game_info*) = nullptr;\n"
                  "    bool (*retro_load_game_special)(unsigned, const struct retro_game_info*, size_t) = nullptr;")
    c = c.replace("SYM(retro_load_game);", "SYM(retro_load_game); SYM(retro_load_game_special);")

with open("src/libretro_loader.hpp", "w") as f:
    f.write(c)
print("Protocolos GBA/DS/3DS, 4P y DLCs listos en libretro_loader.hpp OK")
