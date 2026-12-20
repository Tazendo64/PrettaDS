with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "hardware_extras.hpp" not in m:
    m = m.replace('#include "visual_shaders.hpp"', '#include "visual_shaders.hpp"\n#include "hardware_extras.hpp"')
    m = m.replace('VisualEngine vis;', 'VisualEngine vis;\n    HardwareExtras hw;')

    # 1. Leer mandos fisicos y rebobinado en cada fotograma
    old_touch_call = f"if ({var_name}.showTouch) DrawTouch(w, h, {var_name});"
    new_touch_call = f'''if ({var_name}.showTouch) DrawTouch(w, h, {var_name});
        else std::memset(LibretroCore::virtualButtons, 0, 16);
        {var_name}.hw.PollController(LibretroCore::virtualButtons);
        LibretroCore::analogAxes[0] = {var_name}.hw.analogLX;
        LibretroCore::analogAxes[1] = {var_name}.hw.analogLY;
        LibretroCore::analogAxes[2] = {var_name}.hw.analogRX;
        LibretroCore::analogAxes[3] = {var_name}.hw.analogRY;
        LibretroCore::micBlowActive = {var_name}.hw.micBlowing;'''
    m = m.replace(old_touch_call, new_touch_call)

    # 2. Guardar fotogramas en el bufer de Rebobinado (Rewind) y tecla F12 para Screenshot
    old_run_end = f"if (++{var_name}.autoSaveTimer >= 600) {{ {var_name}.core.SaveSRAM(); {var_name}.autoSaveTimer = 0; }}"
    new_run_end = f'''if (++{var_name}.autoSaveTimer >= 600) {{ {var_name}.core.SaveSRAM(); {var_name}.autoSaveTimer = 0; }}
                if ({var_name}.hw.rewindEnabled && ({var_name}.autoSaveTimer % 6 == 0)) {{
                    std::vector<uint8_t> st;
                    if ({var_name}.core.CaptureRawState(st)) {{
                        {var_name}.hw.rewindBuffer.push_back(std::move(st));
                        if ({var_name}.hw.rewindBuffer.size() > {var_name}.hw.maxRewindFrames)
                            {var_name}.hw.rewindBuffer.pop_front();
                    }}
                }}'''
    m = m.replace(old_run_end, new_run_end)

    m = m.replace(
        f"if (sym == SDLK_F11) {{",
        f"if (sym == SDLK_F12) {var_name}.hw.SaveScreenshot(LibretroCore::frameBuffer, LibretroCore::texW, LibretroCore::texH);\n"
        f"                    if (sym == SDLK_F11) {{"
    )

    # 3. Agregar pestañas de Mandos, Microfono/Sensores, Trucos/Rewind y HD/Screenshots en el Panel
    target_tab = 'if (ImGui::CollapsingHeader("Teclado Fisico (USB / Bluetooth) y Atajos")) {'
    hw_panels = f"""if (ImGui::CollapsingHeader("Mandos Bluetooth/USB, Microfono y Sensores")) {{
                ImGui::TextColored({var_name}.hw.pad ? ImVec4(0.3f,1.0f,0.4f,1) : ImVec4(0.8f,0.8f,0.8f,1),
                    "Mando: %s", {var_name}.hw.padName.c_str());
                ImGui::Text("Sticks 3DS: L(%d, %d) | R(%d, %d)",
                    {var_name}.hw.analogLX, {var_name}.hw.analogLY, {var_name}.hw.analogRX, {var_name}.hw.analogRY);
                ImGui::Separator();
                ImGui::Button("MANTENER PARA SOPLAR MICROFONO (DS/3DS)", {{-1, 34}});
                {var_name}.hw.micBlowing = ImGui::IsItemActive();
                ImGui::SliderFloat("Giroscopio / Inclinacion X", &{var_name}.hw.gyroX, -1.0f, 1.0f);
                ImGui::SliderFloat("Giroscopio / Inclinacion Y", &{var_name}.hw.gyroY, -1.0f, 1.0f);
            }}
            if (ImGui::CollapsingHeader("Trucos (Cheats), Rebobinado (Rewind) y HD")) {{
                const char* hdOpts[] = {{ "1x Nativo", "2x HD (720p)", "3x Full HD (1080p)", "4x Ultra HD" }};
                int scIdx = {var_name}.hw.internalScale - 1;
                if (ImGui::Combo("Resolucion Interna", &scIdx, hdOpts, 4)) {{
                    {var_name}.hw.internalScale = scIdx + 1;
                    LibretroCore::hdScaleFactor = {var_name}.hw.internalScale;
                }}
                if (ImGui::Button("Tomar Captura de Pantalla (BMP)", {{-1, 30}})) {{
                    {var_name}.hw.SaveScreenshot(LibretroCore::frameBuffer, LibretroCore::texW, LibretroCore::texH);
                }}
                ImGui::TextWrapped("%s", {var_name}.hw.shotStatus.c_str());
                ImGui::Separator();
                ImGui::Checkbox("Activar Rebobinado (Rewind)", &{var_name}.hw.rewindEnabled);
                if (ImGui::Button("<< REBOBINAR PARTIDA", {{-1, 32}}) && !{var_name}.hw.rewindBuffer.empty()) {{
                    {var_name}.core.RestoreRawState({var_name}.hw.rewindBuffer.back());
                    {var_name}.hw.rewindBuffer.pop_back();
                }}
                ImGui::Separator();
                ImGui::InputText("Nombre Truco", {var_name}.hw.cheatName, 48);
                ImGui::InputText("Codigo AR/GS", {var_name}.hw.cheatCode, 128);
                if (ImGui::Button("Activar Truco", {{150, 30}})) {{
                    if ({var_name}.lan.mode != NetMode::Offline && {var_name}.lan.antiCheatEnabled) {{
                        {var_name}.hw.cheatStatus = "BLOQUEADO: Desactiva Online para usar Trucos";
                    }} else {{
                        {var_name}.core.ApplyCheat({var_name}.hw.cheatIndex++, true, {var_name}.hw.cheatCode);
                        {var_name}.hw.cheatStatus = std::string("Truco activo: ") + {var_name}.hw.cheatName;
                    }}
                }}
                ImGui::SameLine();
                if (ImGui::Button("Limpiar Trucos", {{140, 30}})) {{
                    {var_name}.core.ClearCheats();
                    {var_name}.hw.cheatStatus = "Todos los trucos desactivados";
                }}
                ImGui::TextWrapped("%s", {var_name}.hw.cheatStatus.c_str());
            }}
            """ + target_tab

    m = m.replace(target_tab, hw_panels)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Mandos, Microfono, Trucos, Rewind, HD y Capturas integrados OK")
