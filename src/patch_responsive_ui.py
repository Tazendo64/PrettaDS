with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "deviceProfile" not in m:
    # 1. Añadir selector de perfil de dispositivo (0=Auto, 1=Celular, 2=Tablet, 3=PC, 4=TV)
    m = m.replace(
        "int saveSlot = 1, targetFps = 60, fastForward = 1, slot2Idx = 0, linkedDsIdx = 0, listeningBtnId = -1;",
        "int saveSlot = 1, targetFps = 60, fastForward = 1, slot2Idx = 0, linkedDsIdx = 0, listeningBtnId = -1, deviceProfile = 0;\n"
        "    float uiScaleFactor = 1.0f;"
    )

    # 2. Funcion de escalado dinamico segun resolucion y orientacion (Portrait / Landscape / 4K / TV)
    resp_fn = '''void ApplyResponsiveScale(int w, int h, AppState& st) {
    bool isPortrait = (h > w);
    int mode = st.deviceProfile;
    if (mode == 0) { // Deteccion automatica
        if (isPortrait) mode = 1;           // Celular vertical
        else if (w >= 1800) mode = 4;       // Monitor 2K/4K o Modo TV
        else if (st.hw.pad != nullptr) mode = 3; // PC / Consola con mando fisico
        else mode = 2;                      // Tablet tactil
    }

    float baseDim = (float)std::min(w, h);
    float scale = baseDim / 540.0f;
    if (scale < 0.85f) scale = 0.85f;
    if (scale > 2.20f) scale = 2.20f;

    if (mode == 1) { // Celular Vertical
        ImGui::GetIO().FontGlobalScale = 1.15f * scale;
        st.btnScale = 0.85f * scale;
        st.showTouch = true;
        if (st.currentConsole != ConsoleType::GBA) st.layout = LayoutMode::Vertical;
    } else if (mode == 2) { // Tablet Tactil
        ImGui::GetIO().FontGlobalScale = 1.30f * scale;
        st.btnScale = 1.00f * scale;
    } else if (mode == 3) { // PC Escritorio
        ImGui::GetIO().FontGlobalScale = 1.20f * scale;
        st.showTouch = false;
    } else if (mode == 4) { // Modo TV / Big Picture
        ImGui::GetIO().FontGlobalScale = 1.65f * scale;
        st.showTouch = false;
    }
    st.uiScaleFactor = scale;
}

int main('''
    m = m.replace("int main(", resp_fn)

    # 3. Llamar a ApplyResponsiveScale en cada frame y adaptar tamaño del panel flotante
    m = m.replace(
        f"SDL_GetWindowSize({ 'window' if 'SDL_GetWindowSize(window' in m else 'win' }, &w, &h);",
        f"SDL_GetWindowSize({ 'window' if 'SDL_GetWindowSize(window' in m else 'win' }, &w, &h);\n        ApplyResponsiveScale(w, h, {var_name});"
    )

    m = m.replace(
        "ImGui::SetNextWindowSize({340, 480}, ImGuiCond_FirstUseEver);",
        "ImGui::SetNextWindowSize({w > h ? std::min(380.0f * " + var_name + ".uiScaleFactor, w * 0.45f) : (float)w - 20.0f, (float)h * 0.65f}, ImGuiCond_Always);"
    )

    # 4. Boton en barra superior para cambiar entre Auto / Celular / Tablet / PC / TV
    old_bar = f'if (ImGui::MenuItem({var_name}.showTouch ? "Botones: ON" : "Botones: OFF"))'
    new_bar = f'''const char* devNames[] = {{ "UI: Auto", "UI: Celular", "UI: Tablet", "UI: PC", "UI: TV" }};
            if (ImGui::MenuItem(devNames[{var_name}.deviceProfile])) {{
                {var_name}.deviceProfile = ({var_name}.deviceProfile + 1) % 5;
            }}
            ''' + old_bar
    m = m.replace(old_bar, new_bar)

    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Interfaz adaptativa para Celular, Tablet, PC y TV integrada OK")
