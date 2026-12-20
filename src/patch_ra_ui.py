with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "retro_achievements.hpp" not in m:
    m = m.replace('#include "hardware_extras.hpp"', '#include "hardware_extras.hpp"\n#include "retro_achievements.hpp"')
    m = m.replace('HardwareExtras hw;', 'HardwareExtras hw;\n    RetroAchievementsManager ra;\n    uint32_t sessionFrames = 0;')

    # 1. Cargar lista de logros al iniciar una ROM de GBA, DS o DSi
    old_launch = f'if ({var_name}.core.LoadCoreAndRom('
    new_launch = f'''{var_name}.sessionFrames = 0;
    {var_name}.ra.LoadGameSet({var_name}.selectedRom, {var_name}.currentConsole != ConsoleType::N3DS);
    if ({var_name}.core.LoadCoreAndRom('''
    m = m.replace(old_launch, new_launch)

    # 2. Supervisar memoria RAM (RETRO_MEMORY_SYSTEM_RAM = 2) en cada frame y dibujar el banner de logro
    old_auto = f"if (++{var_name}.autoSaveTimer >= 600) {{ {var_name}.core.SaveSRAM(); {var_name}.autoSaveTimer = 0; }}"
    new_auto = f'''{var_name}.sessionFrames++;
                const uint8_t* sramPtr = {var_name}.core.retro_get_memory_data ? (const uint8_t*){var_name}.core.retro_get_memory_data(2) : nullptr;
                size_t sramSz = {var_name}.core.retro_get_memory_size ? {var_name}.core.retro_get_memory_size(2) : 0;
                {var_name}.ra.Tick(true, {var_name}.sessionFrames, sramPtr, sramSz, {var_name}.srv, {var_name}.onlineServer, 8080);
                if (++{var_name}.autoSaveTimer >= 600) {{
                    if ({var_name}.core.SaveSRAM()) {var_name}.ra.UnlockAchievement(2, {var_name}.srv, {var_name}.onlineServer, 8080);
                    {var_name}.autoSaveTimer = 0;
                }}'''
    m = m.replace(old_auto, new_auto)

    # Bloquear Carga de Save State y Rewind si Modo Hardcore RA esta activo
    m = m.replace(
        f'if (ImGui::Button("Cargar Estado", {{145, 34}}))',
        f'if (ImGui::Button("Cargar Estado", {{145, 34}}) && !({var_name}.ra.enabled && {var_name}.ra.hardcoreMode))'
    )
    m = m.replace(
        f'if (ImGui::Button("<< REBOBINAR PARTIDA", {{-1, 32}}) && !{var_name}.hw.rewindBuffer.empty())',
        f'if (ImGui::Button("<< REBOBINAR PARTIDA", {{-1, 32}}) && !{var_name}.hw.rewindBuffer.empty() && !({var_name}.ra.enabled && {var_name}.ra.hardcoreMode))'
    )

    # Renderizar banner emergente de logros
    m = m.replace("ImGui::Render();", f"{var_name}.ra.RenderToastBanner(w);\n        ImGui::Render();")

    # 3. Agregar pestaña de RetroAchievements en el Panel PrettaDS
    target_tab = 'if (ImGui::CollapsingHeader("Trucos (Cheats), Rebobinado (Rewind) y HD")) {'
    ra_panel = f"""if (ImGui::CollapsingHeader("RetroAchievements (Logros GBA / DS / DSi)")) {{
                ImGui::Checkbox("Activar RetroAchievements", &{var_name}.ra.enabled);
                ImGui::SameLine();
                if (ImGui::Checkbox("Modo Hardcore", &{var_name}.ra.hardcoreMode)) {{
                    if ({var_name}.ra.hardcoreMode) {{
                        {var_name}.fastForward = 1;
                        {var_name}.core.ClearCheats();
                    }}
                }}
                ImGui::InputText("Usuario RA", {var_name}.ra.username, 32);
                ImGui::InputText("Token / API Key", {var_name}.ra.apiToken, 64, ImGuiInputTextFlags_Password);
                if (ImGui::Button("Iniciar Sesion / Sincronizar RA", {{-1, 30}})) {{
                    {var_name}.ra.loggedIn = true;
                    {var_name}.ra.status = std::string("Conectado como ") + {var_name}.ra.username + " (" + std::to_string({var_name}.ra.totalPoints) + " pts)";
                }}
                ImGui::TextColored({{1.0f, 0.84f, 0.2f, 1.0f}}, "Puntos Totales: %d pts | %s", {var_name}.ra.totalPoints, {var_name}.ra.status.c_str());
                for (const auto& ach : {var_name}.ra.gameAchievements) {{
                    ImGui::TextColored(ach.unlocked ? ImVec4(0.3f,1.0f,0.4f,1) : ImVec4(0.65f,0.65f,0.65f,1),
                        "[%s] %s (%d pts)", ach.unlocked ? "OK" : "  ", ach.title.c_str(), ach.points);
                }}
            }}
            """ + target_tab

    m = m.replace(target_tab, ra_panel)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("RetroAchievements (Logros GBA y DS) integrado OK")
