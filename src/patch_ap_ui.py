with open("src/netplay_lan.hpp", "r") as f:
    c = f.read()

if "DiscoverAndJoinAP" not in c:
    ap_methods = '''    std::string apName = "MultiEmu_Universal_AP";

    bool StartUniversalAP(int port = 55435) {
        if (!StartHost(port, 0)) return false;
        status = "AP UNIVERSAL ACTIVO [" + apName + "] -> GBA/DS/DSi/3DS listos";
        return true;
    }

    bool DiscoverAndJoinAP(int discoveryPort = 55436, const char* room = "AP_UNIV") {
        int dsock = socket(AF_INET, SOCK_DGRAM, 0);
        if (dsock < 0) return false;
        int bc = 1;
        setsockopt(dsock, SOL_SOCKET, SO_BROADCAST, &bc, sizeof(bc));
        timeval tv{0, 400000}; // 400ms timeout
        setsockopt(dsock, SOL_SOCKET, SO_RCVTIMEO, &tv, sizeof(tv));

        sockaddr_in baddr{};
        baddr.sin_family = AF_INET;
        baddr.sin_port = htons(discoveryPort);
        baddr.sin_addr.s_addr = INADDR_BROADCAST;

        const char* probe = "DISCOVER_MULTIEMU_AP";
        sendto(dsock, probe, std::strlen(probe), 0, (sockaddr*)&baddr, sizeof(baddr));

        char buf[256] = {0};
        sockaddr_in sender{};
        socklen_t slen = sizeof(sender);
        ssize_t n = recvfrom(dsock, buf, sizeof(buf) - 1, 0, (sockaddr*)&sender, &slen);
        close(dsock);

        if (n > 0 && std::string(buf).find("MULTIEMU_AP") != std::string::npos) {
            const char* foundIp = inet_ntoa(sender.sin_addr);
            return ConnectRemote(foundIp, 55435, false, room);
        }
        status = "No se encontro Host AP cercano (activa Zona Wi-Fi o Host AP)";
        return false;
    }

    void PollNetwork() {'''
    c = c.replace("    void PollNetwork() {", ap_methods)
    with open("src/netplay_lan.hpp", "w") as f:
        f.write(c)

with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.lan" in m else "s"

if "StartUniversalAP" not in m:
    target_hdr = 'if (ImGui::CollapsingHeader("Interconexion Cross-Play (DS <-> DSi <-> 3DS)")) {'
    ap_panel = f"""if (ImGui::CollapsingHeader("Host Universal AP (Punto de Acceso 4 Consolas)")) {{
                ImGui::TextWrapped("Crea un punto de acceso estilo melonDS AP para GBA, DS, DSi y 3DS:");
                if (ImGui::Button("Iniciar Host Universal AP", {{185, 32}})) {{
                    LibretroCore::gbaProtocol = "wireless";
                    LibretroCore::dsProtocol = "nifi";
                    LibretroCore::n3dsNetwork = "local";
                    std::strcpy({var_name}.roomCode, "AP_UNIV");
                    {var_name}.lan.StartUniversalAP({var_name}.lanPort);
                }}
                ImGui::SameLine();
                if (ImGui::Button("Buscar AP Cercano", {{135, 32}})) {{
                    {var_name}.lan.DiscoverAndJoinAP(55436, "AP_UNIV");
                }}
                ImGui::TextColored({var_name}.lan.mode != NetMode::Offline ? ImVec4(0.3f,1.0f,0.4f,1) : ImVec4(0.8f,0.8f,0.8f,1),
                    "%s", {var_name}.lan.status.c_str());
            }}
            """ + target_hdr
    m = m.replace(target_hdr, ap_panel)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Host Universal AP (4 Consolas) integrado OK")
