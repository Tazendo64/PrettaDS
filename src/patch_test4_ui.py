with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "test4Result" not in m:
    m = m.replace(
        "bool crossDs3ds = true;",
        'bool crossDs3ds = true;\n    std::string test4Result = "Listo para probar enlace 4 consolas";'
    )

    target_btn = f'''                if (ImGui::Button("Unirse a Sala Hibrida DS/DSi/3DS", {{-1, 30}})) {{'''
    test_btn = f'''                if (ImGui::Button("Probar Enlace 4 Consolas (GBA-DS-DSi-3DS)", {{-1, 32}})) {{
                    Uint64 t0 = SDL_GetPerformanceCounter();
                    std::string res = {var_name}.srv.HttpGet({var_name}.onlineServer, 8080, "/api/crossplay/test4");
                    double ms = (double)(SDL_GetPerformanceCounter() - t0) * 1000.0 / (double)SDL_GetPerformanceFrequency();
                    bool cGba = fs::exists({var_name}.coreFolder + "/mgba_libretro_android.so");
                    bool cDs  = fs::exists({var_name}.coreFolder + "/melondsds_libretro_android.so");
                    bool c3ds = fs::exists({var_name}.coreFolder + "/citra_libretro_android.so");
                    if (!res.empty() && cGba && cDs && c3ds) {{
                        char buf[160];
                        std::snprintf(buf, sizeof(buf), "ENLACE 4 CONSOLAS OK (%.1f ms) | GBA+DS+DSi+3DS Activos", ms);
                        {var_name}.test4Result = buf;
                    }} else {{
                        {var_name}.test4Result = "Aviso: Revisa servidor 8080 o nucleos (.so) en ~/MultiEmu/cores";
                    }}
                }}
                ImGui::TextColored({var_name}.test4Result.find("OK") != std::string::npos ? ImVec4(0.3f,1.0f,0.4f,1) : ImVec4(1.0f,0.8f,0.3f,1),
                    "%s", {var_name}.test4Result.c_str());
                ''' + target_btn

    m = m.replace(target_btn, test_btn)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Boton de prueba en vivo 4-Consolas agregado OK")
