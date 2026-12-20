with open("src/main.cpp", "r") as f:
    m = f.read()

if "dlcFiles" not in m:
    m = m.replace(
        'std::string romFolder = homeDir + "/MultiEmu/roms", coreFolder = homeDir + "/MultiEmu/cores";',
        'std::string romFolder = homeDir + "/MultiEmu/roms", coreFolder = homeDir + "/MultiEmu/cores", dlcFolder = homeDir + "/MultiEmu/dlc";\n'
        '    std::vector<std::string> dlcFiles;\n'
        '    std::string selectedDlc = "Ninguno";\n'
        '    int gbaProtoIdx = 0, dsProtoIdx = 0, n3dsNetIdx = 0, localSwapPad = 0;\n'
        '    char onlineServer[64] = "relay.multi-emu.net", roomCode[16] = "GBA01";'
    )

# Escanear también DLCs/Parches en RefreshRoms
old_ref = "std::sort(s.romFiles.begin(), s.romFiles.end());\n}"
new_ref = """std::sort(s.romFiles.begin(), s.romFiles.end());
    s.dlcFiles.clear();
    if (fs::exists(s.dlcFolder)) {
        for (const auto& e : fs::directory_iterator(s.dlcFolder)) {
            if (e.is_regular_file()) s.dlcFiles.push_back(e.path().filename().string());
        }
        std::sort(s.dlcFiles.begin(), s.dlcFiles.end());
    }
}"""
m = m.replace(old_ref, new_ref)

# Actualizar bucle de red para 4 jugadores (Local + LAN + Online)
old_net_loop = """        s.lan.PollNetwork();
        LibretroCore::remotePadMask = s.lan.remoteButtons;
        if (s.core.gameRunning && s.core.retro_run) {
            uint16_t localMask = 0;
            for (int b = 0; b < 16; ++b) if (LibretroCore::virtualButtons[b]) localMask |= (1 << b);
            s.lan.SendButtons(localMask);"""

new_net_loop = """        s.lan.PollNetwork();
        LibretroCore::multiPadMasks = s.lan.playerButtons;
        if (s.core.gameRunning && s.core.retro_run) {
            uint16_t localMask = 0;
            for (int b = 0; b < 16; ++b) if (LibretroCore::virtualButtons[b]) localMask |= (1 << b);
            if (s.lan.mode == NetMode::Offline && s.localSwapPad > 0) {
                LibretroCore::multiPadMasks[s.localSwapPad] = localMask;
            } else {
                s.lan.SendInputs(localMask, s.roomCode);
            }"""
m = m.replace(old_net_loop, new_net_loop)

# Reemplazar sección de red con el panel completo de Protocolos, DLCs y Multijugador GBA/DS/3DS
old_wifi_sec = 'if (ImGui::CollapsingHeader("Wi-Fi, Network y DNS (DS / DSi / 3DS)"))'
new_mega_sec = """if (ImGui::CollapsingHeader("Protocolos de Juego y Red (GBA / DS / DSi / 3DS)")) {
                const char* gbaProtos[] = { "GBA Link Cable (SIO)", "GBA Wireless Adapter", "Desactivado" };
                if (ImGui::Combo("Protocolo GBA", &s.gbaProtoIdx, gbaProtos, 3))
                    LibretroCore::gbaProtocol = (s.gbaProtoIdx == 0) ? "cable" : (s.gbaProtoIdx == 1 ? "wireless" : "off");

                const char* dsProtos[] = { "Nintendo WFC (Wi-Fi Online)", "Nintendo NiFi (Inalambrico Local)", "Desactivado" };
                if (ImGui::Combo("Protocolo DS/DSi", &s.dsProtoIdx, dsProtos, 3))
                    LibretroCore::dsProtocol = (s.dsProtoIdx == 0) ? "wifi" : (s.dsProtoIdx == 1 ? "nifi" : "off");

                const char* n3dsNets[] = { "Pretendo Network (3DS Online)", "Nintendo Network", "3DS Local Play" };
                if (ImGui::Combo("Protocolo 3DS", &s.n3dsNetIdx, n3dsNets, 3))
                    LibretroCore::n3dsNetwork = (s.n3dsNetIdx == 0) ? "pretendo" : (s.n3dsNetIdx == 1 ? "nintendo" : "local");

                ImGui::Separator();
                ImGui::Checkbox("Activar Antena Wi-Fi / Network", &s.wifiOn);
                ImGui::InputText("DNS Servidor", s.customDns, 64);
                if (ImGui::Button("Wiimmfi", {85, 28})) std::strcpy(s.customDns, "167.86.108.126");
                ImGui::SameLine();
                if (ImGui::Button("Kaeru", {75, 28})) std::strcpy(s.customDns, "178.62.43.212");
                ImGui::SameLine();
                if (ImGui::Button("Pretendo", {95, 28})) std::strcpy(s.customDns, "88.198.140.154");
                if (ImGui::Checkbox("Forzar modo DSi", &s.dsiMode))
                    s.currentConsole = s.dsiMode ? ConsoleType::DSi : ConsoleType::DS;
            }
            if (ImGui::CollapsingHeader("Multijugador GBA / DS / 3DS (Local, LAN y Online)")) {
                ImGui::TextWrapped("Estado Red: %s", s.lan.status.c_str());
                const char* pads[] = { "Controlar Jugador 1 (Local)", "Controlar Jugador 2 (Local Link)", "Controlar Jugador 3", "Controlar Jugador 4" };
                ImGui::Combo("Modo Local", &s.localSwapPad, pads, 4);
                ImGui::Separator();
                ImGui::Text("Modo LAN (Misma red Wi-Fi):");
                ImGui::InputText("IP Host LAN", s.lanIp, 64);
                ImGui::InputInt("Puerto LAN", &s.lanPort);
                if (ImGui::Button("Crear Sala LAN (Host)", {155, 30})) s.lan.StartHost(s.lanPort, s.gbaProtoIdx);
                ImGui::SameLine();
                if (ImGui::Button("Unirse LAN", {140, 30})) s.lan.ConnectRemote(s.lanIp, s.lanPort, false, s.roomCode);
                ImGui::Separator();
                ImGui::Text("Modo Online (Internet / Sala):");
                ImGui::InputText("Servidor/IP", s.onlineServer, 64);
                ImGui::InputText("Codigo Sala", s.roomCode, 16);
                if (ImGui::Button("Conectar Online", {155, 30})) s.lan.ConnectRemote(s.onlineServer, s.lanPort, true, s.roomCode);
                ImGui::SameLine();
                if (s.lan.mode != NetMode::Offline && ImGui::Button("Desconectar", {140, 30})) s.lan.Stop();
            }
            if (ImGui::CollapsingHeader("DLCs, Actualizaciones y Parches (~/MultiEmu/dlc)")) {
                ImGui::TextWrapped("DLC / Parche activo: %s", s.selectedDlc.c_str());
                if (ImGui::Button("Desactivar DLC", {-1, 28})) { s.selectedDlc = "Ninguno"; LibretroCore::activeDlcPath = ""; }
                for (const auto& d : s.dlcFiles) {
                    if (ImGui::Selectable(d.c_str(), s.selectedDlc == d)) {
                        s.selectedDlc = d;
                        LibretroCore::activeDlcPath = s.dlcFolder + "/" + d;
                    }
                }
                if (s.dlcFiles.empty()) ImGui::TextDisabled("Copia .cia, .dlc, .ips o .bps en ~/MultiEmu/dlc");
            }
            if (false && ImGui::CollapsingHeader("Wi-Fi, Network y DNS (DS / DSi / 3DS)"))"""

m = m.replace(old_wifi_sec, new_mega_sec)

with open("src/main.cpp", "w") as f:
    f.write(m)
print("Protocolos, DLCs y Multijugador GBA/DS/3DS agregados OK")
