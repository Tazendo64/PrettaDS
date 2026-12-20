with open("src/libretro_loader.hpp", "r") as f:
    c = f.read()

if "retro_cheat_set" not in c:
    # 1. Punteros de funcion libretro para Trucos (Cheats)
    c = c.replace(
        "size_t (*retro_get_memory_size)(unsigned) = nullptr;",
        "size_t (*retro_get_memory_size)(unsigned) = nullptr;\n"
        "    void (*retro_cheat_reset)(void) = nullptr;\n"
        "    void (*retro_cheat_set)(unsigned, bool, const char*) = nullptr;"
    )
    c = c.replace(
        "SYM(retro_get_memory_size);",
        "SYM(retro_get_memory_size); SYM(retro_cheat_reset); SYM(retro_cheat_set);"
    )

    # 2. Variables estaticas para Palancas 3DS, Microfono Virtual y Escalado HD
    c = c.replace(
        "static inline bool jitEnabled = true;",
        "static inline bool jitEnabled = true, micBlowActive = false;\n"
        "    static inline int16_t analogAxes[4] = {0, 0, 0, 0};\n"
        "    static inline int hdScaleFactor = 2;"
    )

    # 3. Responder a RETRO_DEVICE_ANALOG (device == 5) para Circle Pad y C-Stick de 3DS
    old_dev6 = "if (device == 6) return id == 0 ? touchX : (id == 1 ? touchY : (id == 2 && touchPressed ? 1 : 0));"
    new_dev6 = '''if (device == 6) return id == 0 ? touchX : (id == 1 ? touchY : (id == 2 && touchPressed ? 1 : 0));
        if (device == 5) { // RETRO_DEVICE_ANALOG (Palancas 3DS)
            if (index == 0 && id == 0) return analogAxes[0];
            if (index == 0 && id == 1) return analogAxes[1];
            if (index == 1 && id == 0) return analogAxes[2];
            if (index == 1 && id == 1) return analogAxes[3];
            return 0;
        }'''
    c = c.replace(old_dev6, new_dev6)

    # 4. Pasar escala interna HD (2x/3x/4x) y microfono virtual a melonDS y Citra
    old_var = 'if (k.find("jit") != std::string::npos || k.find("dynarec") != std::string::npos) { var->value = jitEnabled ? "enabled" : "disabled"; return true; }'
    new_var = '''if (k.find("jit") != std::string::npos || k.find("dynarec") != std::string::npos) { var->value = jitEnabled ? "enabled" : "disabled"; return true; }
            if (k.find("resolution_factor") != std::string::npos || k.find("internal_resolution") != std::string::npos) {
                static char resBuf[8]; std::snprintf(resBuf, 8, "%d", hdScaleFactor); var->value = resBuf; return true;
            }
            if (k.find("mic_input") != std::string::npos) { var->value = micBlowActive ? "blow" : "silence"; return true; }'''
    c = c.replace(old_var, new_var)

    # 5. Metodos de ayuda para aplicar trucos y rebobinado
    cheat_helpers = '''    void ApplyCheat(unsigned idx, bool enabled, const char* code) {
        if (gameRunning && retro_cheat_set) retro_cheat_set(idx, enabled, code);
    }
    void ClearCheats() {
        if (gameRunning && retro_cheat_reset) retro_cheat_reset();
    }
    bool CaptureRawState(std::vector<uint8_t>& outBuf) {
        if (!gameRunning || !retro_serialize_size || !retro_serialize) return false;
        size_t sz = retro_serialize_size(); if (!sz) return false;
        outBuf.resize(sz);
        return retro_serialize(outBuf.data(), sz);
    }
    bool RestoreRawState(const std::vector<uint8_t>& inBuf) {
        if (!gameRunning || !retro_unserialize || inBuf.empty()) return false;
        return retro_unserialize(inBuf.data(), inBuf.size());
    }
    bool SaveState(int slot) {'''
    c = c.replace("    bool SaveState(int slot) {", cheat_helpers)

    with open("src/libretro_loader.hpp", "w") as f:
        f.write(c)

print("Palancas 3DS, Trucos, Microfono, Rewind y Escalado HD integrados en libretro_loader.hpp OK")
