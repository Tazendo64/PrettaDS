with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "importConsoleIdx" not in m:
    # 1. Variables del asistente opcional por consola
    m = m.replace(
        "bool crossDs3ds = true, dualSlotMp = true, revivalOn = true;",
        'bool crossDs3ds = true, dualSlotMp = true, revivalOn = true;\n'
        '    int importConsoleIdx = 0, importSourceIdx = 0;\n'
        '    char customFilePath[256] = "/sdcard/Download/";\n'
        '    char driveLink[256] = "";\n'
        '    char driveSaveName[64] = "juego_drive.gba";\n'
        '    std::vector<std::string> foundDeviceRoms;\n'
        '    std::string importStatus = "Opcional: Elige fichero local o Drive";'
    )

    # 2. Agregar panel desplegable opcional por consola (GBA, DS, DSi y 3DS)
    target_roms_btn = f'if (ImGui::Button("Actualizar lista de ROMs", {{-1, 32}})) RefreshRoms({var_name});'
    importer_ui = f"""if (ImGui::CollapsingHeader("Importar ROMs por Consola (Fichero o Google Drive)")) {{
                const char* cNames[] = {{ "Game Boy Advance (.gba)", "Nintendo DS (.nds)", "Nintendo DSi (.dsi)", "Nintendo 3DS (.3ds / .cci)" }};
                const char* defaultNames[] = {{ "juego_drive.gba", "juego_drive.nds", "juego_drive.dsi", "juego_drive.3ds" }};
                if (ImGui::Combo("Consola Destino", &{var_name}.importConsoleIdx, cNames, 4)) {{
                    std::strcpy({var_name}.driveSaveName, defaultNames[{var_name}.importConsoleIdx]);
                    {var_name}.foundDeviceRoms.clear();
                }}

                const char* srcModes[] = {{ "Desde Fichero / Carpeta Local", "Desde mi Google Drive (Enlace)" }};
                ImGui::Combo("Origen Opcional", &{var_name}.importSourceIdx, srcModes, 2);

                if ({var_name}.importSourceIdx == 0) {{
                    ImGui::InputText("Ruta Fichero/Dir", {var_name}.customFilePath, 256);
                    if (ImGui::Button("Escanear Ficheros de esta Consola", {{-1, 30}})) {{
                        {var_name}.foundDeviceRoms.clear();
                        const char* dirs[] = {{ {var_name}.customFilePath, "/sdcard/Download", "/sdcard/ROMs", "/sdcard/Games" }};
                        for (const char* d : dirs) {{
                            if (!fs::exists(d)) continue;
                            if (fs::is_regular_file(d)) {{
                                {var_name}.foundDeviceRoms.push_back(d);
                            }} else if (fs::is_directory(d)) {{
                                for (const auto& e : fs::directory_iterator(d)) {{
                                    if (!e.is_regular_file()) continue;
                                    std::string ext = e.path().extension().string();
                                    for (char& ch : ext) ch = (char)std::tolower((unsigned char)ch);
                                    bool match = ({var_name}.importConsoleIdx == 0 && ext == ".gba") ||
                                                 ({var_name}.importConsoleIdx == 1 && ext == ".nds") ||
                                                 ({var_name}.importConsoleIdx == 2 && (ext == ".dsi" || ext == ".nds")) ||
                                                 ({var_name}.importConsoleIdx == 3 && (ext == ".3ds" || ext == ".cci"));
                                    if (match) {var_name}.foundDeviceRoms.push_back(e.path().string());
                                }}
                            }}
                        }}
                        {var_name}.importStatus = "Encontrados: " + std::to_string({var_name}.foundDeviceRoms.size()) + " archivos";
                    }}
                    for (const auto& fpath : {var_name}.foundDeviceRoms) {{
                        std::string fname = fs::path(fpath).filename().string();
                        if (ImGui::Button(("Importar: " + fname).c_str(), {{-1, 28}})) {{
                            std::error_code ec;
                            fs::copy_file(fpath, {var_name}.romFolder + "/" + fname, fs::copy_options::overwrite_existing, ec);
                            if (!ec) {{
                                {var_name}.importStatus = "Importado OK: " + fname;
                                RefreshRoms({var_name});
                            }}
                        }}
                    }}
                }} else {{
                    ImGui::InputText("Enlace / ID Drive", {var_name}.driveLink, 256);
                    ImGui::InputText("Guardar como", {var_name}.driveSaveName, 64);
                    if (ImGui::Button("Descargar desde mi Google Drive", {{-1, 32}})) {{
                        std::string rawUrl({var_name}.driveLink);
                        std::string encUrl;
                        for (unsigned char c : rawUrl) {{
                            if (std::isalnum(c) || c == '-' || c == '_' || c == '.' || c == '~') encUrl += c;
                            else {{ char hex[4]; std::snprintf(hex, 4, "%%%02X", c); encUrl += hex; }}
                        }}
                        std::string q = "/api/import/drive?url=" + encUrl + "&name=" + std::string({var_name}.driveSaveName);
                        std::string res = {var_name}.srv.HttpGet({var_name}.onlineServer, 8080, q);
                        if (res.find("\\"ok\\": true") != std::string::npos) {{
                            {var_name}.importStatus = "ROM descargada desde Drive: " + std::string({var_name}.driveSaveName);
                            RefreshRoms({var_name});
                        }} else {{
                            {var_name}.importStatus = "Revisa enlace publico de Drive o servidor 8080";
                        }}
                    }}
                }}
                ImGui::TextWrapped("%s", {var_name}.importStatus.c_str());
            }}
            """ + target_roms_btn

    m = m.replace(target_roms_btn, importer_ui)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Asistente opcional de importacion (Fichero Local / Google Drive) integrado OK")
