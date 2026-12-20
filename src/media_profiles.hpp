#pragma once
#include <string>
#include <vector>
#include <fstream>
#include <sstream>
#include <filesystem>
#include <cstdio>

namespace fs = std::filesystem;

struct MediaAndProfiles {
    // 1. Texturas HD Personalizadas (3DS / DS / DSi / GBA)
    bool customTexturesEnabled = true;
    std::vector<std::string> texturePacks;
    std::string texStatus = "Texturas HD listas (~/PrettaDS/textures)";

    // 2. Mezclador de Audio Avanzado
    float masterVolume = 1.0f; // 0.0 a 1.5
    bool audioMuted = false;
    bool bassBoost = false;

    // 3. Perfiles Individuales por Juego (.cfg)
    std::string profileStatus = "Perfiles por juego activos";

    void ScanTexturePacks(const std::string& baseDir) {
        texturePacks.clear();
        std::string tdir = baseDir + "/textures";
        fs::create_directories(tdir);
        for (const auto& e : fs::directory_iterator(tdir)) {
            texturePacks.push_back(e.path().filename().string());
        }
        texStatus = texturePacks.empty()
            ? "Copia carpetas o .zip de texturas en ~/PrettaDS/textures"
            : ("Packs detectados: " + std::to_string(texturePacks.size()));
    }

    void SaveGameProfile(const std::string& baseDir, const std::string& romName,
                         int fps, int shader, int hdScale, int layout, float vol) {
        if (romName.empty()) {
            profileStatus = "Selecciona una ROM primero";
            return;
        }
        std::string pdir = baseDir + "/profiles";
        fs::create_directories(pdir);
        std::string stem = fs::path(romName).stem().string();
        std::ofstream out(pdir + "/" + stem + ".cfg");
        if (out) {
            out << "FPS=" << fps << "\n"
                << "SHADER=" << shader << "\n"
                << "HDSCALE=" << hdScale << "\n"
                << "LAYOUT=" << layout << "\n"
                << "VOL=" << vol << "\n";
            profileStatus = "Perfil guardado para: " + stem;
        }
    }

    bool LoadGameProfile(const std::string& baseDir, const std::string& romName,
                         int& fps, int& shader, int& hdScale, int& layout, float& vol) {
        if (romName.empty()) return false;
        std::string stem = fs::path(romName).stem().string();
        std::string pfile = baseDir + "/profiles/" + stem + ".cfg";
        if (!fs::exists(pfile)) return false;

        std::ifstream in(pfile);
        std::string line;
        while (std::getline(in, line)) {
            size_t eq = line.find('=');
            if (eq == std::string::npos) continue;
            std::string k = line.substr(0, eq);
            std::string v = line.substr(eq + 1);
            if (k == "FPS") fps = std::stoi(v);
            else if (k == "SHADER") shader = std::stoi(v);
            else if (k == "HDSCALE") hdScale = std::stoi(v);
            else if (k == "LAYOUT") layout = std::stoi(v);
            else if (k == "VOL") vol = std::stof(v);
        }
        profileStatus = "Perfil cargado automaticamente: " + stem;
        return true;
    }
};
