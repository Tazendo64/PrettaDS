with open("src/libretro_loader.hpp", "r") as f:
    c = f.read()

if "activeOnlineSuite" not in c:
    c = c.replace(
        "static inline bool dualSlotMultiplayer = true;",
        "static inline bool dualSlotMultiplayer = true;\n"
        "    static inline std::string activeOnlineSuite = \"all\";"
    )

    old_var = 'if (k.find("enable_network") != std::string::npos) { var->value = (n3dsNetwork != "local") ? "enabled" : "disabled"; return true; }'
    new_var = '''if (k.find("enable_network") != std::string::npos) { var->value = (n3dsNetwork != "local") ? "enabled" : "disabled"; return true; }
            if (k.find("dsi_wifi") != std::string::npos || k.find("wfc") != std::string::npos) { var->value = "enabled"; return true; }
            if (k.find("spotpass") != std::string::npos || k.find("boss") != std::string::npos) { var->value = "enabled"; return true; }
            if (k.find("miiverse") != std::string::npos) { var->value = "pretendo"; return true; }'''
    c = c.replace(old_var, new_var)
    with open("src/libretro_loader.hpp", "w") as f:
        f.write(c)

with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "Multifunciones Online" not in m:
    m = m.replace(
        "bool crossDs3ds = true, dualSlotMp = true;",
        'bool crossDs3ds = true, dualSlotMp = true;\n    std::string mfStatus = "Servicios Online DS/DSi/3DS listos";'
    )

    target_hdr = 'if (ImGui::CollapsingHeader("Host Universal AP (Punto de Acceso 4 Consolas)")) {'
    mf_panel = f"""if (ImGui::CollapsingHeader("Multifunciones Online (DS, DSi y 3DS)")) {{
                ImGui::TextWrapped("Activa servicios en linea clasicos y comunitarios:");
                if (ImGui::Button("DSi: Sudomemo + Navegador + C-Gear", {{-1, 30}})) {{
                    {var_name}.dsiMode = true;
                    {var_name}.currentConsole = ConsoleType::DSi;
                    LibretroCore::useDsiMode = true;
                    LibretroCore::wifiEnabled = true;
                    std::strcpy({var_name}.customDns, "104.248.0.110"); // DNS Sudomemo / DSi Net
                    {var_name}.srv.HttpGet({var_name}.onlineServer, 8080, "/api/multifunc/status");
                    {var_name}.mfStatus = "DSi Online Activo: Sudomemo, Browser y C-Gear/WFC";
                }}
                if (ImGui::Button("DS: Wiimmfi WFC + GTS + Regalo Misterioso", {{-1, 30}})) {{
                    LibretroCore::wifiEnabled = true;
                    LibretroCore::dsProtocol = "wifi";
                    std::strcpy({var_name}.customDns, "167.86.108.126"); // DNS Wiimmfi / GTS
                    {var_name}.srv.HttpGet({var_name}.onlineServer, 8080, "/api/multifunc/status");
                    {var_name}.mfStatus = "DS Online Activo: Wiimmfi WFC, GTS y Eventos";
                }}
                if (ImGui::Button("3DS: Pretendo + Miiverse + SpotPass BOSS", {{-1, 30}})) {{
                    {var_name}.currentConsole = ConsoleType::N3DS;
                    LibretroCore::n3dsNetwork = "pretendo";
                    LibretroCore::wifiEnabled = true;
                    std::strcpy({var_name}.customDns, "88.198.140.154"); // DNS Pretendo / Miiverse
                    {var_name}.srv.HttpGet({var_name}.onlineServer, 8080, "/api/multifunc/status");
                    {var_name}.mfStatus = "3DS Online Activo: Pretendo, Juxtaposition Miiverse y SpotPass";
                }}
                ImGui::TextColored({{0.35f, 0.95f, 1.0f, 1.0f}}, "%s", {var_name}.mfStatus.c_str());
            }}
            """ + target_hdr

    m = m.replace(target_hdr, mf_panel)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Multifunciones Online de DS, DSi y 3DS integradas OK")
