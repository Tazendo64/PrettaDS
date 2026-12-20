with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"
win_var = "window" if "SDL_GetWindowSize(window" in m else "win"

if "listeningBtnId" not in m:
    m = m.replace(
        "int saveSlot = 1, targetFps = 60, fastForward = 1, slot2Idx = 0, linkedDsIdx = 0;",
        'int saveSlot = 1, targetFps = 60, fastForward = 1, slot2Idx = 0, linkedDsIdx = 0, listeningBtnId = -1;\n'
        '    bool isFullscreen = false;\n'
        '    std::string kbStatus = "Teclado USB / Bluetooth listo (F1-F11 y TAB)";'
    )

    # 1. Capturar remapeo de teclas y atajos globales (F1-F11, TAB, ESC) en SDL_KEYDOWN
    old_keydown = "if (ev.type == SDL_QUIT || (ev.type == SDL_KEYDOWN && ev.key.keysym.sym == SDLK_ESCAPE)) run = false;"
    if old_keydown not in m:
        old_keydown = "if (event.type == SDL_QUIT) running = false;"

    ev_var = "ev" if "SDL_PollEvent(&ev)" in m else "event"
    run_var = "run" if "while (run)" in m else "running"

    new_keydown = f'''if ({ev_var}.type == SDL_QUIT) {run_var} = false;
            if ({ev_var}.type == SDL_KEYDOWN) {{
                SDL_Scancode sc = {ev_var}.key.keysym.scancode;
                SDL_Keycode sym = {ev_var}.key.keysym.sym;
                if ({var_name}.listeningBtnId >= 0 && {var_name}.listeningBtnId < 12) {{
                    LibretroCore::keyMap[{var_name}.listeningBtnId] = sc;
                    {var_name}.kbStatus = std::string("Tecla asignada: ") + SDL_GetScancodeName(sc);
                    {var_name}.listeningBtnId = -1;
                }} else {{
                    if (sym == SDLK_ESCAPE) {run_var} = false;
                    if (sym == SDLK_TAB) {var_name}.showMenu = !{var_name}.showMenu;
                    if (sym == SDLK_F1) {var_name}.showTouch = !{var_name}.showTouch;
                    if (sym == SDLK_F2) {var_name}.targetFps = ({var_name}.targetFps == 60) ? 30 : 60;
                    if (sym == SDLK_F3) {var_name}.fastForward = ({var_name}.fastForward == 1) ? 2 : ({var_name}.fastForward == 2 ? 4 : 1);
                    if (sym == SDLK_F4) {var_name}.vis.shaderIdx = ({var_name}.vis.shaderIdx + 1) % 5;
                    if (sym == SDLK_F5 && {var_name}.core.SaveState({var_name}.saveSlot))
                        {var_name}.statusMsg = "Atajo F5: Guardado Slot " + std::to_string({var_name}.saveSlot);
                    if (sym == SDLK_F8 && {var_name}.core.LoadState({var_name}.saveSlot))
                        {var_name}.statusMsg = "Atajo F8: Cargado Slot " + std::to_string({var_name}.saveSlot);
                    if (sym == SDLK_F11) {{
                        {var_name}.isFullscreen = !{var_name}.isFullscreen;
                        SDL_SetWindowFullscreen({win_var}, {var_name}.isFullscreen ? SDL_WINDOW_FULLSCREEN_DESKTOP : 0);
                    }}
                }}
            }}'''

    m = m.replace(old_keydown, new_keydown)

    # 2. Agregar pestaña de Configuracion de Teclado Alambrico/Inalambrico y Atajos
    target_tab = 'if (ImGui::CollapsingHeader("Estilo de Botones Tactiles")) {'
    kb_panel = f"""if (ImGui::CollapsingHeader("Teclado Fisico (USB / Bluetooth) y Atajos")) {{
                ImGui::TextWrapped("%s", {var_name}.kbStatus.c_str());
                if (ImGui::Button("Perfil Clasico (Flechas + ZXAS)", {{195, 28}})) {{
                    SDL_Scancode p1[12] = {{ SDL_SCANCODE_Z, SDL_SCANCODE_A, SDL_SCANCODE_RSHIFT, SDL_SCANCODE_RETURN,
                                           SDL_SCANCODE_UP, SDL_SCANCODE_DOWN, SDL_SCANCODE_LEFT, SDL_SCANCODE_RIGHT,
                                           SDL_SCANCODE_X, SDL_SCANCODE_S, SDL_SCANCODE_Q, SDL_SCANCODE_W }};
                    std::memcpy(LibretroCore::keyMap, p1, sizeof(p1));
                    {var_name}.kbStatus = "Perfil Clasico (Flechas + ZXAS) aplicado";
                }}
                ImGui::SameLine();
                if (ImGui::Button("Perfil WASD + JKLI", {{135, 28}})) {{
                    SDL_Scancode p2[12] = {{ SDL_SCANCODE_K, SDL_SCANCODE_J, SDL_SCANCODE_SPACE, SDL_SCANCODE_RETURN,
                                           SDL_SCANCODE_W, SDL_SCANCODE_S, SDL_SCANCODE_A, SDL_SCANCODE_D,
                                           SDL_SCANCODE_L, SDL_SCANCODE_I, SDL_SCANCODE_U, SDL_SCANCODE_O }};
                    std::memcpy(LibretroCore::keyMap, p2, sizeof(p2));
                    {var_name}.kbStatus = "Perfil WASD + JKLI aplicado";
                }}
                ImGui::Separator();
                const char* btnNames[12] = {{ "Boton B", "Boton Y", "Select", "Start", "Arriba", "Abajo", "Izquierda", "Derecha", "Boton A", "Boton X", "Gatillo L", "Gatillo R" }};
                for (int i = 0; i < 12; ++i) {{
                    char lbl[64];
                    if ({var_name}.listeningBtnId == i)
                        std::snprintf(lbl, sizeof(lbl), "%s: [PRESIONA UNA TECLA...]", btnNames[i]);
                    else
                        std::snprintf(lbl, sizeof(lbl), "%s -> %s", btnNames[i], SDL_GetScancodeName(LibretroCore::keyMap[i]));
                    if (ImGui::Button(lbl, {{-1, 26}})) {{
                        {var_name}.listeningBtnId = i;
                        {var_name}.kbStatus = std::string("Esperando tecla para ") + btnNames[i] + "...";
                    }}
                }}
                if (ImGui::Button("Guardar Configuracion de Teclado", {{-1, 30}})) {{
                    std::ofstream kf({var_name}.homeDir + "/MultiEmu/system/keymap.cfg");
                    if (kf) {{
                        for (int i = 0; i < 12; ++i) kf << i << "=" << (int)LibretroCore::keyMap[i] << "\\n";
                        {var_name}.kbStatus = "Mapa de teclado guardado en ~/MultiEmu/system/keymap.cfg";
                    }}
                }}
                ImGui::Separator();
                ImGui::TextDisabled("Atajos: TAB=Panel | F1=Botones | F2=30/60FPS | F3=Vel | F4=Shader | F5/F8=Save/Load | F11=Full");
            }}
            """ + target_tab

    m = m.replace(target_tab, kb_panel)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Soporte de teclado alambrico/inalambrico y atajos integrado OK")
