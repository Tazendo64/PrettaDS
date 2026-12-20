with open("src/libretro_loader.hpp", "r") as f:
    c = f.read()

if "slot2GbaPath" not in c:
    c = c.replace(
        'static inline std::string activeDlcPath = "";',
        'static inline std::string activeDlcPath = "";\n'
        '    static inline std::string slot2GbaPath = "";\n'
        '    static inline std::string slot2SavPath = "";'
    )

    old_load = '''        retro_game_info info{romPath.c_str(), d.data(), sz, nullptr};
        if (!retro_load_game(&info)) { err = "Nucleo rechazo ROM"; return false; }'''

    new_load = '''        retro_game_info info{romPath.c_str(), d.data(), sz, nullptr};
        bool loadedOk = false;
        if (!slot2GbaPath.empty() && fs::exists(slot2GbaPath) && retro_load_game_special) {
            std::ifstream fg(slot2GbaPath, std::ios::binary | std::ios::ate);
            if (fg) {
                size_t gsz = fg.tellg(); fg.seekg(0);
                std::vector<char> gd(gsz); fg.read(gd.data(), gsz);
                retro_game_info sub[2] = { info, {slot2GbaPath.c_str(), gd.data(), gsz, nullptr} };
                loadedOk = retro_load_game_special(0x101, sub, 2); // Slot-1 NDS + Slot-2 GBA
            }
        }
        if (!loadedOk && !retro_load_game(&info)) { err = "Nucleo rechazo ROM"; return false; }'''

    c = c.replace(old_load, new_load)
    with open("src/libretro_loader.hpp", "w") as f:
        f.write(c)
print("Soporte Slot-2 GBA (Doble Ranura DS) integrado en libretro_loader.hpp OK")
