with open("src/main.cpp", "r") as f:
    code = f.read()

# 1. Variables de personalización de controles táctiles
if "btnScale" not in code:
    code = code.replace(
        "int saveSlot = 1, autoSaveTimer = 0, fastForward = 1, filterMode = 0;",
        "int saveSlot = 1, autoSaveTimer = 0, fastForward = 1, filterMode = 0, touchTheme = 0;\n"
        "    float btnScale = 1.0f, btnAlpha = 0.32f, btnOffsetY = 0.0f;"
    )

# 2. Reemplazar DrawTouch para aplicar tema de color, escala, opacidad y altura
old_touch = """void DrawTouch(int w, int h) {
    std::memset(LibretroCore::virtualButtons, 0, 16);
    ImGui::SetNextWindowPos({0, 28}); ImGui::SetNextWindowSize({(float)w, (float)(h - 28)});
    ImGui::PushStyleColor(ImGuiCol_WindowBg, {0,0,0,0});
    ImGui::PushStyleColor(ImGuiCol_Button, {0.9f,0.9f,0.95f,0.28f});
    ImGui::PushStyleColor(ImGuiCol_ButtonActive, {0.2f,0.6f,1.0f,0.75f});
    ImGui::PushStyleVar(ImGuiStyleVar_FrameRounding, 14.0f);
    ImGui::Begin("##T", nullptr, 1|2|4|8|32|64);
    float b = 54, px = 20, by = h - 200;
    TBtn("L",10,{px,40},{80,42}); TBtn("R",11,{w-px-80,40},{80,42});
    TBtn("^",4,{px+b,by},{b,b}); TBtn("v",5,{px+b,by+b*2},{b,b}); TBtn("<",6,{px,by+b},{b,b}); TBtn(">",7,{px+b*2,by+b},{b,b});
    float rx = w - px - b*3;
    TBtn("X",9,{rx+b,by},{b,b}); TBtn("B",0,{rx+b,by+b*2},{b,b}); TBtn("Y",1,{rx,by+b},{b,b}); TBtn("A",8,{rx+b*2,by+b},{b,b});
    TBtn("SEL",2,{w*0.5f-95,h-50},{85,36}); TBtn("STA",3,{w*0.5f+10,h-50},{85,36});
    ImGui::End(); ImGui::PopStyleVar(); ImGui::PopStyleColor(3);
}"""

new_touch = """void DrawTouch(int w, int h, const AppState& s) {
    std::memset(LibretroCore::virtualButtons, 0, 16);
    ImGui::SetNextWindowPos({0, 28}); ImGui::SetNextWindowSize({(float)w, (float)(h - 28)});

    ImVec4 baseCol, actCol, txtCol = {1.0f, 1.0f, 1.0f, 0.95f};
    if (s.touchTheme == 0) { // Clasico Blanco/Azul
        baseCol = {0.88f, 0.90f, 0.95f, s.btnAlpha}; actCol = {0.20f, 0.60f, 1.00f, 0.80f};
    } else if (s.touchTheme == 1) { // Waddle Dee / Kirby (Naranja y Rosa)
        baseCol = {0.98f, 0.55f, 0.22f, s.btnAlpha}; actCol = {1.00f, 0.35f, 0.60f, 0.85f};
    } else if (s.touchTheme == 2) { // Neon Cian
        baseCol = {0.10f, 0.85f, 0.95f, s.btnAlpha}; actCol = {0.10f, 1.00f, 0.60f, 0.85f};
    } else { // Oscuro Minimalista
        baseCol = {0.15f, 0.16f, 0.20f, s.btnAlpha + 0.15f}; actCol = {0.85f, 0.25f, 0.30f, 0.85f};
    }

    ImGui::PushStyleColor(ImGuiCol_WindowBg, {0,0,0,0});
    ImGui::PushStyleColor(ImGuiCol_Button, baseCol);
    ImGui::PushStyleColor(ImGuiCol_ButtonHovered, baseCol);
    ImGui::PushStyleColor(ImGuiCol_ButtonActive, actCol);
    ImGui::PushStyleColor(ImGuiCol_Text, txtCol);
    ImGui::PushStyleVar(ImGuiStyleVar_FrameRounding, 18.0f * s.btnScale);

    ImGui::Begin("##T", nullptr, 1|2|4|8|32|64);
    float b = 54.0f * s.btnScale, px = 20.0f;
    float by = (float)h - (b * 3.0f + 35.0f) - s.btnOffsetY;
    if (by < 90.0f) by = 90.0f;

    TBtn("L",10,{px, 40.0f},{80.0f * s.btnScale, 42.0f * s.btnScale});
    TBtn("R",11,{(float)w - px - 80.0f * s.btnScale, 40.0f},{80.0f * s.btnScale, 42.0f * s.btnScale});

    TBtn("^",4,{px+b,by},{b,b}); TBtn("v",5,{px+b,by+b*2},{b,b});
    TBtn("<",6,{px,by+b},{b,b}); TBtn(">",7,{px+b*2,by+b},{b,b});

    float rx = (float)w - px - b*3.0f;
    TBtn("X",9,{rx+b,by},{b,b}); TBtn("B",0,{rx+b,by+b*2},{b,b});
    TBtn("Y",1,{rx,by+b},{b,b}); TBtn("A",8,{rx+b*2,by+b},{b,b});

    float sw = 85.0f * s.btnScale, sh = 36.0f * s.btnScale;
    TBtn("SEL",2,{(float)w*0.5f - sw - 8.0f, (float)h - sh - 14.0f},{sw, sh});
    TBtn("STA",3,{(float)w*0.5f + 8.0f, (float)h - sh - 14.0f},{sw, sh});

    ImGui::End(); ImGui::PopStyleVar(); ImGui::PopStyleColor(5);
}"""

code = code.replace(old_touch, new_touch)
code = code.replace("if (s.showTouch) DrawTouch(w, h);", "if (s.showTouch) DrawTouch(w, h, s);")

# 3. Agregar controles deslizantes y selector de tema en el Panel MultiEmu
target_ui = 'if (ImGui::Button("Actualizar ROMs", {-1, 32})) RefreshRoms(s);'
custom_ui = """if (ImGui::CollapsingHeader("Estilo de Botones Tactiles")) {
                const char* themes[] = { "Clasico Azul", "Waddle Dee / Kirby", "Neon Cian", "Oscuro Minimal" };
                ImGui::Combo("Color", &s.touchTheme, themes, 4);
                ImGui::SliderFloat("Tamano", &s.btnScale, 0.70f, 1.50f, "%.2fx");
                ImGui::SliderFloat("Opacidad", &s.btnAlpha, 0.10f, 0.85f, "%.2f");
                ImGui::SliderFloat("Altura", &s.btnOffsetY, 0.0f, 180.0f, "%.0f px");
            }
            ImGui::Separator();
            """ + target_ui

code = code.replace(target_ui, custom_ui)

with open("src/main.cpp", "w") as f:
    f.write(code)
print("Personalizador de botones tactiles agregado OK")
