with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "Comunidades Reales (Wiimmfi / Pretendo / GBA)" not in m:
    target_hdr = 'if (ImGui::CollapsingHeader("Multifunciones Online (DS, DSi y 3DS)")) {'
    comm_ui = f"""if (ImGui::CollapsingHeader("Comunidades Reales (Wiimmfi / Pretendo / GBA)")) {{
                ImGui::TextWrapped("Conecta directamente con jugadores reales de cada comunidad:");
                if (ImGui::Button("DS / DSi: Comunidad Wiimmfi WFC", {{-1, 28}})) {{
                    LibretroCore::wifiEnabled = true; LibretroCore::dsProtocol = "wifi";
                    std::strcpy({var_name}.customDns, "95.217.77.181");
                    {var_name}.srv.HttpGet({var_name}.onlineServer, 8080, "/api/community/select?net=wiimmfi");
                    {var_name}.mfStatus = "Conectado a Comunidad Global Wiimmfi (DS / DSi)";
                }}
                if (ImGui::Button("DS / DSi: Comunidad Kaeru WFC", {{-1, 28}})) {{
                    LibretroCore::wifiEnabled = true; LibretroCore::dsProtocol = "wifi";
                    std::strcpy({var_name}.customDns, "178.62.43.212");
                    {var_name}.srv.HttpGet({var_name}.onlineServer, 8080, "/api/community/select?net=kaeru");
                    {var_name}.mfStatus = "Conectado a Comunidad Kaeru WFC (DS / DSi)";
                }}
                if (ImGui::Button("DSi: Comunidad Sudomemo (Flipnote)", {{-1, 28}})) {{
                    {var_name}.dsiMode = true; {var_name}.currentConsole = ConsoleType::DSi;
                    LibretroCore::useDsiMode = true; LibretroCore::wifiEnabled = true;
                    std::strcpy({var_name}.customDns, "104.248.0.110");
                    {var_name}.srv.HttpGet({var_name}.onlineServer, 8080, "/api/community/select?net=sudomemo");
                    {var_name}.mfStatus = "Conectado a Comunidad Sudomemo DSi";
                }}
                if (ImGui::Button("3DS: Comunidad Pretendo & NetPass", {{-1, 28}})) {{
                    {var_name}.currentConsole = ConsoleType::N3DS;
                    LibretroCore::n3dsNetwork = "pretendo"; LibretroCore::wifiEnabled = true;
                    std::strcpy({var_name}.customDns, "88.198.140.154");
                    {var_name}.srv.HttpGet({var_name}.onlineServer, 8080, "/api/community/select?net=pretendo");
                    {var_name}.mfStatus = "Conectado a Comunidad Pretendo / NetPass 3DS";
                }}
                if (ImGui::Button("GBA: Sala Comunitaria Wireless / Netplay", {{-1, 28}})) {{
                    {var_name}.currentConsole = ConsoleType::GBA;
                    LibretroCore::gbaProtocol = "wireless";
                    {var_name}.lan.ConnectRemote({var_name}.onlineServer, 55435, true, "GBA_COMM");
                    {var_name}.mfStatus = "Conectado a Sala Comunitaria GBA (Link / Wireless)";
                }}
            }}
            """ + target_hdr

    m = m.replace(target_hdr, comm_ui)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Selector de Comunidades Reales integrado OK")
