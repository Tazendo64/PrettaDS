with open("src/libretro_loader.hpp", "r") as f:
    c = f.read()

if "dualSlotMultiplayer" not in c:
    c = c.replace(
        "static inline bool crossConsoleBridge = true;",
        "static inline bool crossConsoleBridge = true;\n"
        "    static inline bool dualSlotMultiplayer = true;"
    )

    # Mantener activos los buses Wi-Fi, NiFi, GBA Wireless y 3DS Network cuando hay cartucho GBA dentro de DS/DSi/3DS
    old_gba_bridge = 'if (!slot2GbaPath.empty() && fs::exists(slot2GbaPath)) {'
    new_gba_bridge = '''if (!slot2GbaPath.empty() && fs::exists(slot2GbaPath)) {
            if (dualSlotMultiplayer) {
                wifiEnabled = true;
                gbaProtocol = "wireless";
                dsProtocol = "nifi";
                n3dsNetwork = "local";
            }'''
    c = c.replace(old_gba_bridge, new_gba_bridge)

    # Permitir entrada de jugadores remotos (port 1..3) incluso en modo subsistema Slot-2 / Dual-Slot
    old_p = "if (port >= 1 && port < 4 && device == 1 && id < 16) return (multiPadMasks[port] & (1 << id)) ? 1 : 0;"
    new_p = "if (port >= 1 && port < 4 && (device == 1 || device == 5) && id < 16) return (multiPadMasks[port] & (1 << id)) ? 1 : 0;"
    c = c.replace(old_p, new_p)

    with open("src/libretro_loader.hpp", "w") as f:
        f.write(c)

with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "dualSlotMp" not in m:
    m = m.replace(
        "bool crossDs3ds = true;",
        "bool crossDs3ds = true, dualSlotMp = true;"
    )

    target_combo = f'if (ImGui::BeginCombo("Cartucho GBA", gbaList[{var_name}.slot2Idx].c_str()))'
    mp_chk = f'''if (ImGui::Checkbox("Forzar Multiplayer con GBA dentro de DS/DSi/3DS", &{var_name}.dualSlotMp)) {{
                    LibretroCore::dualSlotMultiplayer = {var_name}.dualSlotMp;
                }}
                ''' + target_combo
    m = m.replace(target_combo, mp_chk)

    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Multiplayer Dual-Slot (GBA dentro de DS / DSi / 3DS) integrado OK")
