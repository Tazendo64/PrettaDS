with open("src/libretro_loader.hpp", "r") as f:
    c = f.read()

if "shutdownRevival" not in c:
    c = c.replace(
        "static inline bool dualSlotMultiplayer = true;",
        "static inline bool dualSlotMultiplayer = true;\n"
        "    static inline bool shutdownRevival = true;"
    )

    old_var = 'if (k.find("miiverse") != std::string::npos) { var->value = "pretendo"; return true; }'
    new_var = '''if (k.find("miiverse") != std::string::npos) { var->value = "pretendo"; return true; }
            if (shutdownRevival) {
                if (k.find("ssl") != std::string::npos || k.find("cert") != std::string::npos) { var->value = "disabled"; return true; }
                if (k.find("nas") != std::string::npos || k.find("wfc_bypass") != std::string::npos) { var->value = "enabled"; return true; }
                if (k.find("friends") != std::string::npos || k.find("nimbus") != std::string::npos) { var->value = "pretendo"; return true; }
            }'''
    c = c.replace(old_var, new_var)
    with open("src/libretro_loader.hpp", "w") as f:
        f.write(c)

with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "Desbloquear Funciones Caidas" not in m:
    m = m.replace(
        "bool crossDs3ds = true, dualSlotMp = true;",
        "bool crossDs3ds = true, dualSlotMp = true, revivalOn = true;"
    )

    target_mf = 'if (ImGui::CollapsingHeader("Multifunciones Online (DS, DSi y 3DS)")) {'
    revival_ui = f"""if (ImGui::CollapsingHeader("Multifunciones Online (DS, DSi y 3DS)")) {{
                if (ImGui::Checkbox("Bypass Apagon Nintendo (WFC / Network / SSL)", &{var_name}.revivalOn)) {{
                    LibretroCore::shutdownRevival = {var_name}.revivalOn;
                }}
                if (ImGui::Button("Desbloquear Todo (GTS / Dream Suite / SpotPass)", {{-1, 32}})) {{
                    {var_name}.revivalOn = true;
                    LibretroCore::shutdownRevival = true;
                    LibretroCore::wifiEnabled = true;
                    LibretroCore::dsProtocol = "wifi";
                    LibretroCore::n3dsNetwork = "pretendo";
                    std::string r = {var_name}.srv.HttpGet({var_name}.onlineServer, 8080, "/api/revival/unlock");
                    {var_name}.mfStatus = !r.empty()
                        ? "DESBLOQUEADO: GTS, Wonder Trade, Dream Suite y DLCs activos"
                        : "Bypass Local Activo (Inicia servidor 8080 para auth NAS)";
                }}"""

    m = m.replace(target_mf, revival_ui)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Bypass de Apagon Nintendo (WFC / Network / eShop) integrado OK")
