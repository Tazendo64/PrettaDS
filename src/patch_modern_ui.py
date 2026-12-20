with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "modern_theme.hpp" not in m:
    m = m.replace('#include "hardware_tier.hpp"', '#include "hardware_tier.hpp"\n#include "modern_theme.hpp"')
    m = m.replace("ImGui::StyleColorsDark();", "ImGui::StyleColorsDark();\n    ApplyPrettaModernTheme();")

    # 1. Reemplazar DrawTouch con botones circulares estilo Citra / melonDS
    old_dt = "void DrawTouch(int w, int h, const AppState& s) {"
    end_dt = "ImGui::End(); ImGui::PopStyleVar(); ImGui::PopStyleColor(5);\n}"
    i1 = m.find(old_dt)
    i2 = m.find(end_dt, i1)
    if i1 != -1 and i2 != -1:
        modern_touch = '''void DrawTouch(int w, int h, const AppState& st) {
    std::memset(LibretroCore::virtualButtons, 0, 16);
    ImGui::SetNextWindowPos({0, 32}); ImGui::SetNextWindowSize({(float)w, (float)(h - 32)});
    ImGui::PushStyleColor(ImGuiCol_WindowBg, {0,0,0,0});
    ImGui::Begin("##ModernTouch", nullptr, 1|2|4|8|32|64);
    ImDrawList* dl = ImGui::GetWindowDrawList();

    int alpha = (int)(st.btnAlpha * 255.0f);
    if (alpha < 45) alpha = 45;
    ImU32 baseCol = IM_COL32(30, 36, 48, alpha);
    ImU32 actCol  = IM_COL32(242, 122, 40, 215); // Naranja Citra al pulsar
    if (st.touchTheme == 1) { baseCol = IM_COL32(245, 130, 55, alpha); actCol = IM_COL32(255, 85, 145, 220); }
    else if (st.touchTheme == 2) { baseCol = IM_COL32(20, 180, 210, alpha); actCol = IM_COL32(40, 240, 160, 220); }

    float r = 28.0f * st.btnScale;
    float padX = 36.0f + r;
    float cy = (float)h - (r * 3.0f + 42.0f) - st.btnOffsetY;
    if (cy < 110.0f) cy = 110.0f;

    // Gatillos L / R redondeados arriba
    DrawCirclePadBtn(dl, "L", 10, {padX, 62.0f}, r * 0.95f, baseCol, actCol, LibretroCore::virtualButtons);
    DrawCirclePadBtn(dl, "R", 11, {(float)w - padX, 62.0f}, r * 0.95f, baseCol, actCol, LibretroCore::virtualButtons);

    // Cruceta D-Pad Circular Izquierda
    float step = r * 1.65f;
    DrawCirclePadBtn(dl, "^", 4, {padX + step, cy - step}, r, baseCol, actCol, LibretroCore::virtualButtons);
    DrawCirclePadBtn(dl, "v", 5, {padX + step, cy + step}, r, baseCol, actCol, LibretroCore::virtualButtons);
    DrawCirclePadBtn(dl, "<", 6, {padX, cy}, r, baseCol, actCol, LibretroCore::virtualButtons);
    DrawCirclePadBtn(dl, ">", 7, {padX + step * 2.0f, cy}, r, baseCol, actCol, LibretroCore::virtualButtons);

    // Botones A/B/X/Y Circulares Derecha con acento de color
    float rx = (float)w - padX - step * 2.0f;
    DrawCirclePadBtn(dl, "X", 9, {rx + step, cy - step}, r, baseCol, IM_COL32(60, 150, 250, 220), LibretroCore::virtualButtons);
    DrawCirclePadBtn(dl, "B", 0, {rx + step, cy + step}, r, baseCol, IM_COL32(235, 190, 40, 220), LibretroCore::virtualButtons);
    DrawCirclePadBtn(dl, "Y", 1, {rx, cy}, r, baseCol, IM_COL32(65, 200, 110, 220), LibretroCore::virtualButtons);
    DrawCirclePadBtn(dl, "A", 8, {rx + step * 2.0f, cy}, r, baseCol, IM_COL32(235, 70, 85, 220), LibretroCore::virtualButtons);

    // SELECT / START inferiores centrados
    DrawCirclePadBtn(dl, "SEL", 2, {(float)w * 0.5f - r * 1.4f, (float)h - r - 12.0f}, r * 0.78f, baseCol, actCol, LibretroCore::virtualButtons);
    DrawCirclePadBtn(dl, "STA", 3, {(float)w * 0.5f + r * 1.4f, (float)h - r - 12.0f}, r * 0.78f, baseCol, actCol, LibretroCore::virtualButtons);

    ImGui::End(); ImGui::PopStyleColor();
}'''
        m = m[:i1] + modern_touch + m[i2 + len(end_dt):]

    # 2. Agregar Biblioteca Visual estilo Citra/melonDS cuando no hay juego corriendo y el menu esta abierto
    m = m.replace(
        "int saveSlot = 1, targetFps = 60, fastForward = 1, slot2Idx = 0, linkedDsIdx = 0, listeningBtnId = -1, deviceProfile = 0;",
        "int saveSlot = 1, targetFps = 60, fastForward = 1, slot2Idx = 0, linkedDsIdx = 0, listeningBtnId = -1, deviceProfile = 0, libFilterTab = 0;\n"
        "    char searchRomBuf[64] = \"\";"
    )

    old_win_pos = f"ImGui::SetNextWindowPos({{10, 35}}, ImGuiCond_FirstUseEver);"
    new_win_pos = f'''if (!{var_name}.core.gameRunning) {{
                ImGui::SetNextWindowPos({{14, 38}}, ImGuiCond_Always);
                ImGui::SetNextWindowSize({{(float)w - 28.0f, (float)h - 52.0f}}, ImGuiCond_Always);
            }} else {{
                ImGui::SetNextWindowPos({{14, 38}}, ImGuiCond_FirstUseEver);
                ImGui::SetNextWindowSize({{w > h ? std::min(400.0f * {var_name}.uiScaleFactor, w * 0.46f) : (float)w - 28.0f, (float)h * 0.68f}}, ImGuiCond_Always);
            }}
            if (false)'''
    m = m.replace(old_win_pos, new_win_pos)

    # Insertar cuadricula de tarjetas estilo Citra/melonDS en la biblioteca de ROMs
    old_rom_loop = f'for (const auto& r : {var_name}.romFiles)'
    modern_grid = f'''ImGui::InputTextWithHint("##SearchRom", "Buscar juego en biblioteca...", {var_name}.searchRomBuf, 64);
            ImGui::SameLine();
            if (ImGui::Button("Refrescar", {{95, 30}})) RefreshRoms({var_name});
            const char* filterTabs[] = {{ "Todos", "3DS", "DS", "DSi", "GBA" }};
            for (int ft = 0; ft < 5; ++ft) {{
                if (ft > 0) ImGui::SameLine();
                if ({var_name}.libFilterTab == ft) ImGui::PushStyleColor(ImGuiCol_Button, ImVec4(0.95f, 0.48f, 0.16f, 1.0f));
                if (ImGui::Button(filterTabs[ft], {{62, 28}})) {var_name}.libFilterTab = ft;
                if ({var_name}.libFilterTab == ft) ImGui::PopStyleColor();
            }}
            int cols = (w > 850 && !{var_name}.core.gameRunning) ? 3 : ((w > 550 && !{var_name}.core.gameRunning) ? 2 : 1);
            int cardIdx = 0;
            for (const auto& r : {var_name}.romFiles) {{
                std::string ext = fs::path(r).extension().string();
                for (char& ch : ext) ch = (char)std::tolower((unsigned char)ch);
                if ({var_name}.libFilterTab == 1 && ext != ".3ds" && ext != ".cci") continue;
                if ({var_name}.libFilterTab == 2 && ext != ".nds") continue;
                if ({var_name}.libFilterTab == 3 && ext != ".dsi" && ext != ".nds") continue;
                if ({var_name}.libFilterTab == 4 && ext != ".gba") continue;
                if (std::strlen({var_name}.searchRomBuf) > 0 && r.find({var_name}.searchRomBuf) == std::string::npos) continue;

                if (cols > 1 && (cardIdx % cols) != 0) ImGui::SameLine();
                cardIdx++;

                ImVec4 badgeCol = (ext == ".3ds" || ext == ".cci") ? ImVec4(0.95f, 0.45f, 0.15f, 1.0f) :
                                  (ext == ".gba" ? ImVec4(0.45f, 0.35f, 0.85f, 1.0f) : ImVec4(0.18f, 0.65f, 0.95f, 1.0f));
                const char* badgeTxt = (ext == ".3ds" || ext == ".cci") ? "[N3DS]" : (ext == ".gba" ? "[GBA]" : "[NDS/DSi]");

                ImGui::PushID(r.c_str());
                ImGui::PushStyleColor(ImGuiCol_Button, {var_name}.selectedRom == r ? ImVec4(0.24f, 0.32f, 0.46f, 1.0f) : ImVec4(0.15f, 0.18f, 0.25f, 1.0f));
                float cardW = cols > 1 ? ((ImGui::GetContentRegionAvail().x - (cols - 1) * 10.0f) / (float)cols) : -1.0f;
                std::string btnLabel = std::string(badgeTxt) + "  " + fs::path(r).stem().string();
                if (ImGui::Button(btnLabel.c_str(), {{cardW, 48.0f}})) {{
                    {var_name}.selectedRom = r;
                    AutoDetect({var_name}, r);
                    int lay = (int){var_name}.layout;
                    if ({var_name}.mp.LoadGameProfile({var_name}.homeDir + "/PrettaDS", r,
                        {var_name}.targetFps, {var_name}.vis.shaderIdx, {var_name}.hw.internalScale, lay, {var_name}.mp.masterVolume)) {{
                        {var_name}.layout = (LayoutMode)lay;
                        LibretroCore::hdScaleFactor = {var_name}.hw.internalScale;
                    }}
                }}
                ImGui::PopStyleColor();
                ImGui::PopID();
            }}
            if (false) for (const auto& r : {var_name}.romFiles)'''

    m = m.replace(old_rom_loop, modern_grid, 1)

    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Interfaz Moderna estilo Citra + melonDS integrada OK")
