with open("src/console_services.hpp", "r") as f:
    c = f.read()

amiibo_methods = '''    bool CreateVirtualAmiibo(const std::string& baseDir, const std::string& name, const std::string& hexId) {
        fs::create_directories(baseDir + "/amiibo");
        std::string safeName = name;
        for (char& ch : safeName) if (ch == ' ' || ch == '/') ch = '_';
        std::string fullPath = baseDir + "/amiibo/" + safeName + ".bin";

        // Estructura estandar NTAG215 de 540 bytes con UID y Character ID
        std::vector<uint8_t> bin(540, 0x00);
        bin[0] = 0x04; bin[1] = 0x1A; bin[2] = 0x2B; bin[3] = 0x3C; // UID NTAG215
        bin[84] = (uint8_t)std::strtoul(hexId.substr(0, 2).c_str(), nullptr, 16);
        bin[85] = (uint8_t)std::strtoul(hexId.substr(2, 2).c_str(), nullptr, 16);
        bin[86] = (uint8_t)std::strtoul(hexId.substr(12, 2).c_str(), nullptr, 16);
        bin[87] = (uint8_t)std::strtoul(hexId.substr(14, 2).c_str(), nullptr, 16);

        std::ofstream out(fullPath, std::ios::binary);
        if (!out) return false;
        out.write((const char*)bin.data(), bin.size());
        RefreshAll(baseDir);
        return LoadAmiibo(fullPath, safeName + ".bin");
    }

    std::string amiiboStatus = "Lector NFC listo (0 figuras cargadas)";
};'''

c = c.replace("};\n", amiibo_methods + "\n")
with open("src/console_services.hpp", "w") as f:
    f.write(c)
print("Generador y lector Amiibo NFC agregados OK")
