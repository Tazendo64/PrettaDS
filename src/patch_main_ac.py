with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.lan" in m else "s"

if "securityStatus" not in m:
    # 1. Aplicar Leyes de Trafico y bloqueo de Speedhack cuando hay red activa
    old_net_send = f"{var_name}.lan.SendInputs(localMask, {var_name}.roomCode);"
    new_net_send = f"""localMask = {var_name}.lan.SanitizeInputs(localMask, "Local");
            if ({var_name}.lan.mode != NetMode::Offline && {var_name}.lan.antiCheatEnabled && {var_name}.fastForward > 1) {{
                {var_name}.fastForward = 1;
                {var_name}.lan.cheatAlerts++;
                {var_name}.lan.securityStatus = "ANTI-CHEAT: Speedhack (Vel > 1x) bloqueado en Online";
            }}
            {var_name}.lan.SendInputs(localMask, {var_name}.roomCode);"""
    m = m.replace(old_net_send, new_net_send)

    # 2. Agregar panel visual de Leyes de Trafico y Detector de Cheats
    target_hdr = 'if (ImGui::CollapsingHeader("Protocolos, Multijugador y DLCs"))'
    ac_panel = f"""if (ImGui::CollapsingHeader("Leyes de Trafico y Anti-Cheat (Online / LAN)")) {{
                ImGui::Checkbox("Activar Leyes de Trafico (QoS / Rate Limit)", &{var_name}.lan.trafficLawEnabled);
                ImGui::Checkbox("Activar Detector Anti-Cheat en Tiempo Real", &{var_name}.lan.antiCheatEnabled);
                ImGui::SliderInt("Limite Paquetes/s", &{var_name}.lan.maxPacketsPerSec, 30, 60);
                ImGui::TextColored({var_name}.lan.cheatAlerts == 0 ? ImVec4(0.3f,1.0f,0.4f,1) : ImVec4(1.0f,0.3f,0.3f,1),
                    "Estado: %s", {var_name}.lan.securityStatus.c_str());
                ImGui::Text("Alertas bloqueadas: %u | Paquetes filtrados: %u", {var_name}.lan.cheatAlerts, {var_name}.lan.droppedPackets);
                if (ImGui::Button("Reiniciar Contador Seguridad", {{-1, 28}})) {{
                    {var_name}.lan.cheatAlerts = 0; {var_name}.lan.droppedPackets = 0;
                    {var_name}.lan.securityStatus = "Juego Limpio (Verificado)";
                }}
            }}
            """ + target_hdr
    m = m.replace(target_hdr, ac_panel)

    with open("src/main.cpp", "w") as f:
        f.write(m)
print("Panel de Leyes de Trafico y Anti-Cheat integrado en main.cpp OK")
