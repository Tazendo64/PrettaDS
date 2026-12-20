with open("src/console_services.hpp", "r") as f:
    c = f.read()

if "ImportFromAndroidDownloads" not in c:
    imp_fn = '''    std::string amiiboStatus = "Lector NFC listo";
    int ImportFromAndroidDownloads(const std::string& baseDir) {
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

    bool nfcTagPresent = false;'''
    c = c.replace("bool nfcTagPresent = false;", imp_fn)
    with open("src/console_services.hpp", "w") as f:
        f.write(c)
print("ImportFromAndroidDownloads agregado OK")
