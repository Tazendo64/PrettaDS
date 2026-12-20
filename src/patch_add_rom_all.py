with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "showQuickAddRom" not in m:
    m = m.replace(
        "int importConsoleIdx = 0, importSourceIdx = 0;",
        "int importConsoleIdx = 0, importSourceIdx = 0;\n    bool showQuickAddRom = false;"
    )

    # Boton "+ Añadir ROM" justo al lado de las pestañas de consolas ("Todos", "3DS", "DS", "DSi", "GBA")
    target_tabs = '''            for (int ft = 0; ft < 5; ++ft) {'''
    quick_btn_code = f'''            for (int ft = 0; ft < 5; ++ft) {{'''

    end_tabs_loop = f'''                if ({var_name}.libFilterTab == ft) ImGui::PopStyleColor();
            }}'''

    add_rom_button = end_tabs_loop + f'''
            ImGui::SameLine();
            const char* addLabels[] = {{ "+ Añadir ROM", "+ Añadir 3DS", "+ Añadir DS", "+ Añadir DSi", "+ Añadir GBA" }};
            const int mapToImportIdx[] = {{ 0, 3, 1, 2, 0 }};
            const char* defFileNames[] = {{ "juego_drive.gba", "juego_drive.3ds", "juego_drive.nds", "juego_drive.dsi", "juego_drive.gba" }};
            ImGui::PushStyleColor(ImGuiCol_Button, ImVec4(0.92f, 0.60f, 0.24f, 0.95f));
            if (ImGui::Button(addLabels[{var_name}.libFilterTab], {{135, 28}})) {{
                {var_name}.importConsoleIdx = mapToImportIdx[{var_name}.libFilterTab];
                std::strcpy({var_name}.driveSaveName, defFileNames[{var_name}.libFilterTab]);
                {var_name}.foundDeviceRoms.clear();
                {var_name}.showQuickAddRom = !{var_name}.showQuickAddRom;
            }}
            ImGui::PopStyleColor();

            if ({var_name}.showQuickAddRom) {{
                ImGui::BeginChild("##QuickAddRomBox", ImVec2(-1, 185), true);
                const char* cNamesQ[] = {{ "Game Boy Advance (.gba)", "Nintendo DS (.nds)", "Nintendo DSi (.dsi)", "Nintendo 3DS (.3ds / .cci)" }};
                ImGui::Combo("Consola##Q", &{var_name}.importConsoleIdx, cNamesQ, 4);
                const char* srcModesQ[] = {{ "Fichero / Carpeta Local", "Mi Google Drive (Enlace)" }};
                ImGui::Combo("Metodo##Q", &{var_name}.importSourceIdx, srcModesQ, 2);

                if ({var_name}.importSourceIdx == 0) {{
                    ImGui::InputText("Ruta##Q", {var_name}.customFilePath, 256);
                    if (ImGui::Button("Buscar ROMs en Carpeta##Q", {{210, 28}})) {{
                        {var_name}.foundDeviceRoms.clear();
                        const char* dirs[] = {{ {var_name}.customFilePath, "/sdcard/Download", "/sdcard/ROMs", "/sdcard/Games" }};
                        for (const char* d : dirs) {{
                            if (!fs::exists(d)) continue;
                            if (fs::is_regular_file(d)) {var_name}.foundDeviceRoms.push_back(d);
                            else if (fs::is_directory(d)) {{
                                for (const auto& e : fs::directory_iterator(d)) {{
                                    if (!e.is_regular_file()) continue;
                                    std::string ext = e.path().extension().string();
                                    for (char& ch : ext) ch = (char)std::tolower((unsigned char)ch);
                                    bool ok = ({var_name}.importConsoleIdx == 0 && ext == ".gba") ||
                                              ({var_name}.importConsoleIdx == 1 && ext == ".nds") ||
                                              ({var_name}.importConsoleIdx == 2 && (ext == ".dsi" || ext == ".nds")) ||
                                              ({var_name}.importConsoleIdx == 3 && (ext == ".3ds" || ext == ".cci"));
                                    if (ok) {var_name}.foundDeviceRoms.push_back(e.path().string());
                                }}
                            }}
                        }}
                        {var_name}.importStatus = "Encontradas: " + std::to_string({var_name}.foundDeviceRoms.size());
                    }}
                    ImGui::SameLine();
                    if (ImGui::Button("Cerrar##Q", {{80, 28}})) {var_name}.showQuickAddRom = false;
                    for (const auto& fp : {var_name}.foundDeviceRoms) {{
                        std::string fn = fs::path(fp).filename().string();
                        if (ImGui::Button(("Copiar: " + fn).c_str(), {{-1, 26}})) {{
                            std::error_code ec;
                            fs::copy_file(fp, {var_name}.romFolder + "/" + fn, fs::copy_options::overwrite_existing, ec);
                            if (!ec) {{ RefreshRoms({var_name}); {var_name}.importStatus = "Agregado: " + fn; }}
                        }}
                    }}
                }} else {{
                    ImGui::InputText("Link Drive##Q", {var_name}.driveLink, 256);
                    ImGui::InputText("Archivo##Q", {var_name}.driveSaveName, 64);
                    if (ImGui::Button("Descargar ROM de Drive##Q", {{210, 28}})) {{
                        std::string rawUrl({var_name}.driveLink), encUrl;
                        for (unsigned char c : rawUrl) {{
                            if (std::isalnum(c) || c == '-' || c == '_' || c == '.' || c == '~') encUrl += c;
                            else {{ char hex[4]; std::snprintf(hex, 4, "%%%02X", c); encUrl += hex; }}
                        }}
                        std::string q = "/api/import/drive?url=" + encUrl + "&name=" + std::string({var_name}.driveSaveName);
                        std::string res = {var_name}.srv.HttpGet({var_name}.onlineServer, 8080, q);
                        if (res.find("\\"ok\\": true") != std::string::npos) {{ RefreshRoms({var_name}); {var_name}.importStatus = "Descargado OK"; }}
                        else {var_name}.importStatus = "Verifica enlace publico Drive";
                    }}
                    ImGui::SameLine();
                    if (ImGui::Button("Cerrar##Q", {{80, 28}})) {var_name}.showQuickAddRom = false;
                }}
                ImGui::TextDisabled("%s", {var_name}.importStatus.c_str());
                ImGui::EndChild();
            }}'''

    m = m.replace(end_tabs_loop, add_rom_button, 1)
    with open("src/main.cpp", "w") as f:
        f.write(m)
print("Botones directos '+ Añadir ROM' agregados a todas las consolas OK")
