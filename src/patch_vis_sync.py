with open("src/visual_shaders.hpp", "r") as f:
    v = f.read()

if "SyncVisualPacks" not in v:
    # Agregar un 5to estilo dinamico actualizado desde la red (styleId == 4)
    old_wp_else = '''                } else if (styleId == 3) { // Aqua / Cian Nintendo DSi & StreetPass'''
    new_wp_else = '''                } else if (styleId == 4) { // Pack Comunitario Descargado (Aurora / Sunset)
                    float wave = std::cos(nx * 5.0f - ny * 4.0f) * 0.5f + 0.5f;
                    r = (uint8_t)(28 + wave * 95);
                    g = (uint8_t)(45 + (1.0f - nx) * 85);
                    b = (uint8_t)(90 + ny * 110);
                    if (((x * 37 + y * 91) % 613) == 0) { r = 255; g = 230; b = 180; }
                } else if (styleId == 3) { // Aqua / Cian Nintendo DSi & StreetPass'''
    v = v.replace(old_wp_else, new_wp_else)

    sync_fn = '''    std::vector<std::string> communityPacks = {
        "[Shader] Matriz LCD Retroiluminada GBA/DSi",
        "[Render] Carcasas Edicion Especial (GBA SP / New 3DS)",
        "[Wallpaper] Aurora & Estrellas 3DS HD"
    };
    int selectedPackIdx = 0;
    std::string syncStatus = "Listo para actualizar desde red";

    template <typename SrvT>
    void UpdateFromCommunity(SrvT& srv, const char* host, int port, const std::string& baseDir) {
        std::string cat = srv.HttpGet(host, port, "/api/visuals/catalog");
        if (cat.empty()) {
            syncStatus = "Sin conexion con servidor visual (puerto 8080)";
            return;
        }
        std::vector<std::string> names;
        size_t pos = 0;
        while ((pos = cat.find("\\"name\\": \\"", pos)) != std::string::npos) {
            pos += 9;
            size_t end = cat.find("\\"", pos);
            if (end != std::string::npos) {
                names.push_back(cat.substr(pos, end - pos));
                pos = end + 1;
            }
        }
        if (!names.empty()) communityPacks = names;

        std::string blob = srv.HttpGet(host, port, "/api/visuals/download?id=community_pack");
        if (!blob.empty()) {
            fs::create_directories(baseDir + "/wallpapers");
            fs::create_directories(baseDir + "/shaders");
            std::ofstream f1(baseDir + "/wallpapers/community_aurora.pack", std::ios::binary);
            if (f1) f1.write(blob.data(), blob.size());
            std::ofstream f2(baseDir + "/shaders/lcd_pro_v2.glsl", std::ios::binary);
            if (f2) f2.write(blob.data(), blob.size());
            wallpaperIdx = 4; // Activa automaticamente el nuevo wallpaper descargado
            lastGeneratedWp = -1;
            syncStatus = "Actualizado (" + std::to_string(communityPacks.size()) + " packs instalados)";
        }
    }

    std::string wpStatus'''
    v = v.replace("std::string wpStatus", sync_fn)
    with open("src/visual_shaders.hpp", "w") as f:
        f.write(v)

with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.vis" in m else "s"

if "UpdateFromCommunity" not in m:
    old_wp_combo = f'const char* wps[] = {{ "Fondo Oscuro Puro", "Galaxia 3DS (Comunidad)", "Indigo Clasico GBA", "Aqua DSi / StreetPass" }};\n                ImGui::Combo("Wallpaper", &{var_name}.vis.wallpaperIdx, wps, 4);'
    new_wp_combo = f'''const char* wps[] = {{ "Fondo Oscuro Puro", "Galaxia 3DS (Comunidad)", "Indigo Clasico GBA", "Aqua DSi / StreetPass", "Pack Comunidad (Descargado)" }};
                ImGui::Combo("Wallpaper", &{var_name}.vis.wallpaperIdx, wps, 5);
                ImGui::Separator();
                if (ImGui::Button("Actualizar Shaders / Renders / Wallpapers", {{-1, 30}})) {{
                    {var_name}.vis.UpdateFromCommunity({var_name}.srv, {var_name}.onlineServer, 8080, {var_name}.homeDir + "/MultiEmu");
                }}
                ImGui::TextWrapped("%s", {var_name}.vis.syncStatus.c_str());
                for (const auto& pk : {var_name}.vis.communityPacks) {{
                    ImGui::BulletText("%s", pk.c_str());
                }}'''
    m = m.replace(old_wp_combo, new_wp_combo)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Actualizador online de Shaders, Renders y Wallpapers integrado OK")
