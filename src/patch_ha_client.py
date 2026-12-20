with open("src/netplay_lan.hpp", "r") as f:
    c = f.read()

if "antiDropEnabled" not in c:
    ha_vars = '''    std::string apName = "MultiEmu_Universal_AP";
    bool antiDropEnabled = true;
    bool autoPromoteHost = true;
    uint32_t lastRxTick = 0;
    uint32_t lastReconnectTick = 0;
    int reconnectAttempts = 0;
    std::string lastTargetHost = "127.0.0.1";
    int lastTargetPort = 55435;
    bool lastWasOnline = false;
    std::string lastRoomCode = "AP_UNIV";'''

    c = c.replace('    std::string apName = "MultiEmu_Universal_AP";', ha_vars)

    # Guardar datos de destino al conectar para poder auto-reconectar si cae la red
    old_conn = "bool ConnectRemote(const char* hostOrDomain, int port = 55435, bool isOnline = false, const char* room = \"GBA01\") {"
    new_conn = '''bool ConnectRemote(const char* hostOrDomain, int port = 55435, bool isOnline = false, const char* room = "GBA01") {
        lastTargetHost = hostOrDomain; lastTargetPort = port; lastWasOnline = isOnline; lastRoomCode = room;'''
    c = c.replace(old_conn, new_conn)

    # Actualizar marca de tiempo al recibir paquetes y supervisar caidas
    c = c.replace(
        "if (pkt.magic != 0x4D454D34) continue;",
        "if (pkt.magic != 0x4D454D34) continue;\n            lastRxTick = (uint32_t)time(nullptr); reconnectAttempts = 0;"
    )

    ha_tick = '''    void TickAntiDrop() {
        if (!antiDropEnabled || mode == NetMode::Offline) return;
        uint32_t now = (uint32_t)time(nullptr);
        if (lastRxTick == 0) lastRxTick = now;

        // Si es cliente y pasan > 3 segundos sin respuesta del Host AP
        if ((mode == NetMode::ClientLAN || mode == NetMode::OnlineRoom) && (now - lastRxTick) >= 3) {
            if ((now - lastReconnectTick) >= 2) {
                lastReconnectTick = now;
                reconnectAttempts++;
                if (reconnectAttempts <= 3) {
                    status = "ANTI-CAIDA: Reconectando al Host AP (" + std::to_string(reconnectAttempts) + "/3)...";
                    if (!DiscoverAndJoinAP(55436, lastRoomCode.c_str())) {
                        ConnectRemote(lastTargetHost.c_str(), lastTargetPort, lastWasOnline, lastRoomCode.c_str());
                    }
                } else if (autoPromoteHost) {
                    // Migracion de Host: este dispositivo asume el rol de Host Universal AP para no cortar la partida
                    StartUniversalAP(lastTargetPort);
                    status = "FAILOVER ACTIVO: Promovido a Host Universal AP (Partida a salvo)";
                    reconnectAttempts = 0;
                    lastRxTick = now;
                }
            }
        }
    }

    void PollNetwork() {'''

    c = c.replace("    void PollNetwork() {", ha_tick)
    with open("src/netplay_lan.hpp", "w") as f:
        f.write(c)

with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.lan" in m else "s"

if "TickAntiDrop" not in m:
    m = m.replace(
        f"{var_name}.lan.PollNetwork();",
        f"{var_name}.lan.PollNetwork();\n        {var_name}.lan.TickAntiDrop();"
    )

    target_ap_ui = 'if (ImGui::CollapsingHeader("Host Universal AP (Punto de Acceso 4 Consolas)")) {'
    ha_ui = f"""if (ImGui::CollapsingHeader("Host Universal AP (Punto de Acceso 4 Consolas)")) {{
                ImGui::Checkbox("Soporte Anti-Caida y Auto-Reconexion", &{var_name}.lan.antiDropEnabled);
                ImGui::SameLine();
                ImGui::Checkbox("Auto-Migrar Host", &{var_name}.lan.autoPromoteHost);"""
    m = m.replace(target_ap_ui, ha_ui)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Soporte Anti-Caida y Migracion de Host integrado OK")
