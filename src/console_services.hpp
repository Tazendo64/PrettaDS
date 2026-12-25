#pragma once
#include "platform_compat.hpp"
#include <SDL.h>
#include <string>
#include <vector>
#include <fstream>
#include <filesystem>
#include <cstring>
#include <cstdlib>
#include <algorithm>

namespace fs = std::filesystem;

struct ConsoleServices {
    std::string migrateStatus = "Migracion Wi-Fi lista";
    std::string transferStatus = "Transferencia local lista (sav/states)";

    bool ExportTransferPackage(const std::string& baseDir, const std::string& romFileName) {
        if (romFileName.empty()) { transferStatus = "Selecciona una ROM para exportar."; return false; }
        fs::path romPath(romFileName);
        std::string stem = romPath.stem().string();
        if (stem.empty()) stem = romFileName;
        fs::path outDir = fs::path(baseDir) / "transfer" / stem;
        std::error_code ec;
        fs::create_directories(outDir, ec);
        int copied = 0;
        auto copyIf = [&](const fs::path& src){
            if (!fs::exists(src)) return;
            fs::copy_file(src, outDir / src.filename(), fs::copy_options::overwrite_existing, ec);
            if (!ec) copied++;
        };
        copyIf(fs::path(baseDir) / "saves" / (stem + ".sav"));
        fs::path saves = fs::path(baseDir) / "saves";
        if (fs::exists(saves)) {
            for (const auto& e : fs::directory_iterator(saves)) {
                if (!e.is_regular_file()) continue;
                std::string name = e.path().filename().string();
                if (name.rfind(stem, 0) == 0 && (name.find(".state") != std::string::npos || name.find(".ml") != std::string::npos)) {
                    copyIf(e.path());
                }
            }
        }
        std::ofstream m(outDir / "manifest.txt", std::ios::binary);
        m << "prettads_transfer_v1\n";
        m << "rom=" << romFileName << "\n";
        m << "stem=" << stem << "\n";
        m << "files=" << copied << "\n";
        m.close();
        transferStatus = copied > 0
            ? ("Paquete exportado: " + outDir.string() + " (" + std::to_string(copied) + " archivos)")
            : ("Paquete creado (sin saves aun): " + outDir.string());
        return true;
    }

    bool ImportTransferPackage(const std::string& baseDir, const std::string& romFileName) {
        if (romFileName.empty()) { transferStatus = "Selecciona una ROM para importar."; return false; }
        std::string stem = fs::path(romFileName).stem().string();
        fs::path inDir = fs::path(baseDir) / "transfer" / stem;
        if (!fs::exists(inDir)) { transferStatus = "No hay paquete en: " + inDir.string(); return false; }
        fs::path saves = fs::path(baseDir) / "saves";
        std::error_code ec; fs::create_directories(saves, ec);
        int copied = 0;
        for (const auto& e : fs::directory_iterator(inDir)) {
            if (!e.is_regular_file()) continue;
            std::string name = e.path().filename().string();
            if (name == "manifest.txt") continue;
            fs::copy_file(e.path(), saves / name, fs::copy_options::overwrite_existing, ec);
            if (!ec) copied++;
        }
        transferStatus = copied > 0
            ? ("Importado a saves/: " + std::to_string(copied) + " archivos desde " + inDir.string())
            : "Paquete encontrado pero sin archivos para importar.";
        return copied > 0;
    }

    bool MigrateUploadFile(const char* host, int port, const std::string& fullPath) {
        if (fullPath.empty() || !fs::exists(fullPath)) {
            migrateStatus = "Selecciona una ROM primero para migrar";
            return false;
        }
        std::ifstream f(fullPath, std::ios::binary | std::ios::ate);
        if (!f) return false;
        size_t sz = f.tellg(); f.seekg(0);
        std::vector<char> buf(sz); f.read(buf.data(), sz);

        int sock = socket(AF_INET, SOCK_STREAM, 0);
        if (sock < 0) return false;
        hostent* he = gethostbyname(host);
        if (!he) { CloseSocketCompat(sock); return false; }
        sockaddr_in addr; std::memset(&addr, 0, sizeof(addr));
        addr.sin_family = AF_INET; addr.sin_port = htons(port);
        std::memcpy(&addr.sin_addr, he->h_addr_list[0], he->h_length);
        if (connect(sock, (sockaddr*)&addr, sizeof(addr)) < 0) {
            CloseSocketCompat(sock); migrateStatus = "No se pudo conectar al servidor Wi-Fi"; return false;
        }

        std::string fname = fs::path(fullPath).filename().string();
        std::string hdr = "POST /api/migrate/upload HTTP/1.1\r\nHost: " + std::string(host) +
                          "\r\nX-Filename: " + fname +
                          "\r\nContent-Length: " + std::to_string(sz) + "\r\nConnection: close\r\n\r\n";
        send(sock, hdr.c_str(), hdr.size(), 0);
        send(sock, buf.data(), buf.size(), 0);

        char rbuf[512]; recv(sock, rbuf, sizeof(rbuf), 0);
        CloseSocketCompat(sock);
        migrateStatus = "Enviado por Wi-Fi: " + fname + " (" + std::to_string(sz / 1024) + " KB)";
        return true;
    }

    bool MigratePullFile(const char* host, int port, const std::string& baseDir) {
        int sock = socket(AF_INET, SOCK_STREAM, 0);
        if (sock < 0) return false;
        hostent* he = gethostbyname(host);
        if (!he) { CloseSocketCompat(sock); return false; }
        sockaddr_in addr; std::memset(&addr, 0, sizeof(addr));
        addr.sin_family = AF_INET; addr.sin_port = htons(port);
        std::memcpy(&addr.sin_addr, he->h_addr_list[0], he->h_length);
        if (connect(sock, (sockaddr*)&addr, sizeof(addr)) < 0) {
            CloseSocketCompat(sock); migrateStatus = "Servidor Wi-Fi sin respuesta"; return false;
        }

        std::string req = "GET /api/migrate/pull HTTP/1.1\r\nHost: " + std::string(host) + "\r\nConnection: close\r\n\r\n";
        send(sock, req.c_str(), req.size(), 0);

        std::string resp;
        char buf[4096];
        ssize_t n;
        while ((n = recv(sock, buf, sizeof(buf), 0)) > 0) resp.append(buf, n);
        CloseSocketCompat(sock);

        size_t hdrEnd = resp.find("\r\n\r\n");
        if (hdrEnd == std::string::npos || resp.find("200 OK") == std::string::npos) {
            migrateStatus = "No hay juegos pendientes en la red Wi-Fi";
            return false;
        }
        std::string headers = resp.substr(0, hdrEnd);
        std::string body = resp.substr(hdrEnd + 4);
        std::string fname = "migrated_game.gba";
        size_t fnPos = headers.find("X-Filename: ");
        if (fnPos != std::string::npos) {
            fnPos += 12;
            size_t fnEnd = headers.find("\r\n", fnPos);
            if (fnEnd != std::string::npos) fname = headers.substr(fnPos, fnEnd - fnPos);
        }

        std::string destFolder = (fname.find(".sav") != std::string::npos) ? (baseDir + "/saves/") : (baseDir + "/roms/");
        fs::create_directories(destFolder);
        std::ofstream out(destFolder + fname, std::ios::binary);
        if (out) {
            out.write(body.data(), body.size());
            migrateStatus = "Migrado con exito: " + fname + " (" + std::to_string(body.size() / 1024) + " KB)";
            return true;
        }
        return false;
    }

    bool eshopConnected = false;
    int eshopServerIdx = 0;
    char eshopTitleId[32] = "0004000000055D00";
    std::string eshopStatus = "eShop en espera (Wi-Fi listo)";
    std::vector<std::string> eshopCatalog = {
        "Actualizacion Sistema / Firmware",
        "Canal Mii Plaza / StreetPass DLC",
        "Parche Compatibilidad Online (WFC/Pretendo)",
        "Pack Temas e Iconos de Consola"
    };

    std::vector<std::string> amiiboFiles;
    std::string activeAmiibo = "Ningun Amiibo";
    std::vector<uint8_t> amiiboData;
    std::string amiiboStatus = "Lector NFC listo";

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

    bool nfcTagPresent = false;
    char miiNickname[24] = "Jugador";
    int consoleRegion = 1;
    int birthdayMonth = 1, birthdayDay = 1;
    std::string miiStatus = "Perfil Mii listo";

    bool cameraActive = false;
    int solarLevel = 5;
    float tiltX = 0.0f, tiltY = 0.0f;
    std::vector<std::string> mediaFiles;
    std::string activeMedia = "Ninguno";
    SDL_AudioDeviceID musicDev = 0;
    bool isPlayingMusic = false;

    void UpdateSolarLevel(int value) {
        solarLevel = std::clamp(value, 0, 100);
    }

    int GetSolarLevel() const { return solarLevel; }

    void RefreshAll(const std::string& baseDir) {
        amiiboFiles.clear();
        if (fs::exists(baseDir + "/amiibo")) {
            for (const auto& e : fs::directory_iterator(baseDir + "/amiibo"))
                if (e.is_regular_file()) amiiboFiles.push_back(e.path().filename().string());
        }
        mediaFiles.clear();
        if (fs::exists(baseDir + "/media")) {
            for (const auto& e : fs::directory_iterator(baseDir + "/media"))
                if (e.is_regular_file()) mediaFiles.push_back(e.path().filename().string());
        }
    }

    bool LoadAmiibo(const std::string& fullPath, const std::string& name) {
        std::ifstream f(fullPath, std::ios::binary | std::ios::ate);
        if (!f) return false;
        size_t sz = f.tellg(); f.seekg(0);
        amiiboData.resize(sz); f.read((char*)amiiboData.data(), sz);
        activeAmiibo = name; nfcTagPresent = true;
        return true;
    }

    bool CreateVirtualAmiibo(const std::string& baseDir, const std::string& name, const std::string& hexId) {
        fs::create_directories(baseDir + "/amiibo");
        std::string safeName = name;
        for (char& ch : safeName) if (ch == ' ' || ch == '/') ch = '_';
        std::string fullPath = baseDir + "/amiibo/" + safeName + ".bin";

        // NTAG215 structure: 540 bytes
        std::vector<uint8_t> bin(540, 0x00);
        // Capability Container (CC)
        bin[12] = 0xE1; bin[13] = 0x10; bin[14] = 0x6D; bin[15] = 0x00;
        // UID simulation
        bin[0] = 0x04; bin[1] = (uint8_t)std::strtoul(hexId.substr(0, 2).c_str(), nullptr, 16);
        bin[2] = (uint8_t)std::strtoul(hexId.substr(2, 2).c_str(), nullptr, 16);
        bin[3] = 0x00; // BCC
        bin[4] = (uint8_t)std::strtoul(hexId.substr(12, 2).c_str(), nullptr, 16);
        bin[5] = (uint8_t)std::strtoul(hexId.substr(14, 2).c_str(), nullptr, 16);

        std::ofstream out(fullPath, std::ios::binary);
        if (!out) return false;
        out.write((const char*)bin.data(), bin.size());
        RefreshAll(baseDir);
        return LoadAmiibo(fullPath, safeName + ".bin");
    }

    void ExportMiiProfile(const std::string& baseDir) {
        fs::create_directories(baseDir + "/mii");
        std::ofstream out(baseDir + "/mii/PrettaDS_MiiProfile.dat", std::ios::binary);
        if (out) {
            out.write("MEMU_MII", 8);
            out.write(miiNickname, sizeof(miiNickname));
            out.write((char*)&consoleRegion, sizeof(int));
            out.write((char*)&birthdayMonth, sizeof(int));
            out.write((char*)&birthdayDay, sizeof(int));
            miiStatus = "Mii '" + std::string(miiNickname) + "' guardado en ~/PrettaDS/mii";
        }
    }

    bool LoadMiiProfile(const std::string& baseDir) {
        std::ifstream in(baseDir + "/mii/PrettaDS_MiiProfile.dat", std::ios::binary);
        if (!in) return false;
        char magic[8];
        in.read(magic, 8);
        if (std::string(magic, 8) != "MEMU_MII") return false;
        in.read(miiNickname, sizeof(miiNickname));
        in.read((char*)&consoleRegion, sizeof(int));
        in.read((char*)&birthdayMonth, sizeof(int));
        in.read((char*)&birthdayDay, sizeof(int));
        miiStatus = "Mii '" + std::string(miiNickname) + "' cargado.";
        return true;
    }

    void PlayWavMedia(const std::string& fullPath, const std::string& name) {
        StopMedia();
        SDL_AudioSpec wavSpec; std::memset(&wavSpec, 0, sizeof(wavSpec));
        Uint32 wavLen = 0; Uint8* wavBuf = nullptr;
        if (SDL_LoadWAV(fullPath.c_str(), &wavSpec, &wavBuf, &wavLen)) {
            musicDev = SDL_OpenAudioDevice(nullptr, 0, &wavSpec, nullptr, 0);
            if (musicDev) {
                SDL_QueueAudio(musicDev, wavBuf, wavLen);
                SDL_PauseAudioDevice(musicDev, 0);
                activeMedia = name; isPlayingMusic = true;
            }
            SDL_FreeWAV(wavBuf);
        } else {
            activeMedia = name + " (Usa .wav o abre en nucleo)";
        }
    }

    void StopMedia() {
        if (musicDev) { SDL_CloseAudioDevice(musicDev); musicDev = 0; }
        isPlayingMusic = false;
    }

    std::string HttpGet(const char* host, int port, const std::string& path) {
        int sock = socket(AF_INET, SOCK_STREAM, 0);
        if (sock < 0) return "";
        hostent* he = gethostbyname(host);
        if (!he) { CloseSocketCompat(sock); return ""; }
        sockaddr_in addr; std::memset(&addr, 0, sizeof(addr));
        addr.sin_family = AF_INET;
        addr.sin_port = htons(port);
        std::memcpy(&addr.sin_addr, he->h_addr_list[0], he->h_length);
        if (connect(sock, (sockaddr*)&addr, sizeof(addr)) < 0) { CloseSocketCompat(sock); return ""; }

        std::string req = "GET " + path + " HTTP/1.1\r\nHost: " + std::string(host) + "\r\nConnection: close\r\n\r\n";
        send(sock, req.c_str(), req.size(), 0);

        std::string resp;
        char buf[1024];
        ssize_t n;
        while ((n = recv(sock, buf, sizeof(buf), 0)) > 0) resp.append(buf, n);
        CloseSocketCompat(sock);

        size_t bodyPos = resp.find("\r\n\r\n");
        return (bodyPos != std::string::npos) ? resp.substr(bodyPos + 4) : "";
    }

    std::string spotpassNews = "SpotPass en espera";
    bool SyncSpotPassNews(const char* host, int port = 8080) {
        std::string body = HttpGet(host, port, "/api/spotpass/news");
        if (body.empty()) { spotpassNews = "SpotPass sin conexion al host"; return false; }
        size_t pos = body.find("\"message\": \"");
        if (pos != std::string::npos) {
            pos += 12;
            size_t end = body.find("\"", pos);
            if (end != std::string::npos) spotpassNews = body.substr(pos, end - pos);
        }
        return true;
    }

    bool SyncEshopCatalog(const char* host, int port = 8080) {
        std::string body = HttpGet(host, port, "/api/eshop/catalog");
        if (body.empty()) {
            eshopStatus = "Error: Servidor eShop no responde en puerto " + std::to_string(port);
            return false;
        }
        std::vector<std::string> parsed;
        size_t pos = 0;
        while ((pos = body.find("\"name\": \"", pos)) != std::string::npos) {
            pos += 9;
            size_t end = body.find("\"", pos);
            if (end != std::string::npos) {
                parsed.push_back(body.substr(pos, end - pos));
                pos = end + 1;
            }
        }
        if (!parsed.empty()) {
            eshopCatalog = parsed;
            eshopConnected = true;
            eshopStatus = "Catalogo sincronizado (" + std::to_string(parsed.size()) + " items reales)";
            return true;
        }
        eshopStatus = "Conectado, pero catalogo vacio.";
        return false;
    }

    bool DownloadEshopPackage(const char* host, int port, const std::string& baseDir) {
        std::string data = HttpGet(host, port, "/api/eshop/download?id=" + std::string(eshopTitleId));
        if (data.empty()) {
            eshopStatus = "Fallo al descargar Title ID " + std::string(eshopTitleId);
            return false;
        }
        fs::create_directories(baseDir + "/eshop/packages");
        std::string outPath = baseDir + "/eshop/packages/" + std::string(eshopTitleId) + ".cia";
        std::ofstream out(outPath, std::ios::binary);
        if (out) {
            out.write(data.data(), data.size());
            eshopStatus = "Instalado: " + std::string(eshopTitleId) + ".cia (" + std::to_string(data.size()) + " B)";
            return true;
        }
        return false;
    }
};
