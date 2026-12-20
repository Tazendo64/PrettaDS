with open("src/console_services.hpp", "r") as f:
    c = f.read()

if "ImportFromAndroidDownloads" not in c:
    imp_fn = '''    int ImportFromAndroidDownloads(const std::string& baseDir) {
        fs::create_directories(baseDir + "/amiibo");
        int count = 0;
        const char* searchDirs[] = { "/sdcard/Download", "/sdcard/Amiibo", "/sdcard/Documents" };
        for (const char* dir : searchDirs) {
            if (!fs::exists(dir)) continue;
            for (const auto& entry : fs::directory_iterator(dir)) {
                if (!entry.is_regular_file()) continue;
                std::string ext = entry.path().extension().string();
                for (char& ch : ext) ch = (char)std::tolower((unsigned char)ch);
                size_t fsz = entry.file_size();
                // Los archivos Amiibo oficiales NTAG215 pesan 532, 540 o 572 bytes
                if (ext == ".bin" && fsz >= 532 && fsz <= 572) {
                    fs::path dest = fs::path(baseDir + "/amiibo") / entry.path().filename();
                    std::error_code ec;
                    fs::copy_file(entry.path(), dest, fs::copy_options::overwrite_existing, ec);
                    if (!ec) count++;
                }
            }
        }
        RefreshAll(baseDir);
        amiiboStatus = count > 0
            ? "Importados " + std::to_string(count) + " Amiibos desde Android"
            : "No se hallaron .bin (540B) en /sdcard/Download";
        return count;
    }

    std::string amiiboStatus'''
    c = c.replace("std::string amiiboStatus", imp_fn)
    with open("src/console_services.hpp", "w") as f:
        f.write(c)

with open("src/main.cpp", "r") as f:
    m = f.read()

if "Importar de Descargas" not in m:
    target = 'if (ImGui::Button("Refrescar Amiibos (.bin)", {175, 28})) state.srv.RefreshAll(state.homeDir + "/MultiEmu");'
    new_ui = '''if (ImGui::Button("Importar de Descargas", {175, 28})) state.srv.ImportFromAndroidDownloads(state.homeDir + "/MultiEmu");
                ImGui::SameLine();
                if (ImGui::Button("Quitar NFC", {115, 28})) { state.srv.nfcTagPresent = false; state.srv.activeAmiibo = "Ningun Amiibo"; }
                ImGui::TextWrapped("%s", state.srv.amiiboStatus.c_str());
                if (false && ImGui::Button("Refrescar Amiibos (.bin)", {175, 28})) state.srv.RefreshAll(state.homeDir + "/MultiEmu");'''
    m = m.replace(target + '\n                ImGui::SameLine();\n                if (ImGui::Button("Quitar NFC", {115, 28})) { state.srv.nfcTagPresent = false; state.srv.activeAmiibo = "Ningun Amiibo"; }', new_ui)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Importador de Amiibos propios (.bin) integrado OK")
