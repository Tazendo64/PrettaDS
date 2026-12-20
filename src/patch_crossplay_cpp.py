with open("src/libretro_loader.hpp", "r") as f:
    c = f.read()

if "crossConsoleBridge" not in c:
    c = c.replace(
        'static inline std::string slot2SavPath = "";',
        'static inline std::string slot2SavPath = "";\n'
        '    static inline bool crossConsoleBridge = true;\n'
        '    static inline std::string linkedDsRomPath = "";'
    )

    old_bridge = 'if (!slot2GbaPath.empty() && fs::exists(slot2GbaPath)) {'
    new_bridge = '''if (crossConsoleBridge && !linkedDsRomPath.empty() && fs::exists(linkedDsRomPath)) {
            std::string crossDir = sysDir + "/cross_ds_3ds";
            fs::create_directories(crossDir);
            std::error_code ec;
            fs::copy_file(linkedDsRomPath, crossDir + "/linked_ds_cart.nds", fs::copy_options::overwrite_existing, ec);
            std::string dsSav = saveDir + "/" + fs::path(linkedDsRomPath).stem().string() + ".sav";
            if (fs::exists(dsSav)) {
                fs::copy_file(dsSav, crossDir + "/linked_ds_cart.sav", fs::copy_options::overwrite_existing, ec);
            }
        }
        if (!slot2GbaPath.empty() && fs::exists(slot2GbaPath)) {'''

    c = c.replace(old_bridge, new_bridge)
    with open("src/libretro_loader.hpp", "w") as f:
        f.write(c)

with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "linkedDsIdx" not in m:
    m = m.replace(
        "int saveSlot = 1, targetFps = 60, fastForward = 1, slot2Idx = 0;",
        "int saveSlot = 1, targetFps = 60, fastForward = 1, slot2Idx = 0, linkedDsIdx = 0;\n"
        "    bool crossDs3ds = true;"
    )

    target_hdr = 'if (ImGui::CollapsingHeader("Puente GBA (DS / DSi / 3DS) y Migracion Wi-Fi")) {'
    cross_ui = f"""if (ImGui::CollapsingHeader("Interconexion Cross-Play (DS <-> DSi <-> 3DS)")) {{
                if (ImGui::Checkbox("Activar Puente Cross-Play DS / DSi / 3DS", &{var_name}.crossDs3ds)) {{
                    LibretroCore::crossConsoleBridge = {var_name}.crossDs3ds;
                    if ({var_name}.crossDs3ds) LibretroCore::dsProtocol = "nifi";
                }}
                ImGui::TextWrapped("Vincular partida DS/DSi hacia 3DS (Trasladador / StreetPass):");
                std::vector<std::string> dsList = {{ "Ninguna ROM DS/DSi" }};
                for (const auto& r : {var_name}.romFiles) {{
                    if (r.find(".nds") != std::string::npos || r.find(".dsi") != std::string::npos) dsList.push_back(r);
                }}
                if ({var_name}.linkedDsIdx >= (int)dsList.size()) {var_name}.linkedDsIdx = 0;
                if (ImGui::BeginCombo("Cartucho DS/DSi", dsList[{var_name}.linkedDsIdx].c_str())) {{
                    for (int i = 0; i < (int)dsList.size(); ++i) {{
                        if (ImGui::Selectable(dsList[i].c_str(), {var_name}.linkedDsIdx == i)) {{
                            {var_name}.linkedDsIdx = i;
                            LibretroCore::linkedDsRomPath = (i == 0) ? "" : ({var_name}.romFolder + "/" + dsList[i]);
                        }}
                    }}
                    ImGui::EndCombo();
                }}
                if (ImGui::Button("Unirse a Sala Hibrida DS/DSi/3DS", {{-1, 30}})) {{
                    LibretroCore::dsProtocol = "nifi";
                    LibretroCore::n3dsNetwork = "local";
                    std::strcpy({var_name}.roomCode, "CROSS_DS3DS");
                    {var_name}.lan.ConnectRemote({var_name}.onlineServer, {var_name}.lanPort, true, "CROSS_DS3DS");
                }}
            }}
            """ + target_hdr

    m = m.replace(target_hdr, cross_ui)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Interconexion Cross-Play DS <-> DSi <-> 3DS integrada OK")
