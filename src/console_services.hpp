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

    bool MigrateSaveFile(const std::string& srcPath, const std::string& destPath) {
        try {
            if (!fs::exists(srcPath)) return false;
            if (fs::exists(destPath)) {
                fs::copy_file(destPath, destPath + ".bak", fs::copy_options::overwrite_existing);
            }
            fs::copy_file(srcPath, destPath, fs::copy_options::overwrite_existing);
            return true;
        } catch (...) { return false; }
    }

    bool ExportTransferPackage(const std::string& baseDir, const std::string& romFileName) {
        if (romFileName.empty()) { transferStatus = "Selecciona una ROM para exportar."; return false; }
        try {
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
            if (m.is_open()) {
                m << "prettads_transfer_v1\nrom=" << romFileName << "\nstem=" << stem << "\nfiles=" << copied << "\n";
                m.close();
            }
            transferStatus = copied > 0 ? ("Paquete exportado: " + outDir.string()) : "Paquete creado.";
            return true;
        } catch (...) { return false; }
    }

    bool ImportTransferPackage(const std::string& baseDir, const std::string& romFileName) {
        if (romFileName.empty()) return false;
        try {
            std::string stem = fs::path(romFileName).stem().string();
            fs::path inDir = fs::path(baseDir) / "transfer" / stem;
            if (!fs::exists(inDir)) return false;
            fs::path saves = fs::path(baseDir) / "saves";
            std::error_code ec; fs::create_directories(saves, ec);
            int copied = 0;
            for (const auto& e : fs::directory_iterator(inDir)) {
                if (e.is_regular_file() && e.path().filename() != "manifest.txt") {
                    fs::copy_file(e.path(), saves / e.path().filename(), fs::copy_options::overwrite_existing, ec);
                    if (!ec) copied++;
                }
            }
            return copied > 0;
        } catch (...) { return false; }
    }

    bool MigrateUploadFile(const char* host, int port, const std::string& fullPath) {
        if (fullPath.empty() || !fs::exists(fullPath)) return false;
        try {
            std::ifstream f(fullPath, std::ios::binary | std::ios::ate);
            if (!f) return false;
            size_t sz = (size_t)f.tellg(); f.seekg(0);
            std::vector<char> buf(sz); f.read(buf.data(), sz);

            int sock = socket(AF_INET, SOCK_STREAM, 0);
            if (sock < 0) return false;
            hostent* he = gethostbyname(host);
            if (!he) { CloseSocketCompat(sock); return false; }
            sockaddr_in addr; std::memset(&addr, 0, sizeof(addr));
            addr.sin_family = AF_INET; addr.sin_port = htons(port);
            std::memcpy(&addr.sin_addr, he->h_addr_list[0], he->h_length);
            
            struct timeval tv; tv.tv_sec = 5; tv.tv_usec = 0;
            setsockopt(sock, SOL_SOCKET, SO_SNDTIMEO, (const char*)&tv, sizeof(tv));

            if (connect(sock, (sockaddr*)&addr, sizeof(addr)) < 0) { CloseSocketCompat(sock); return false; }
            std::string hdr = "POST /api/migrate/upload HTTP/1.1\r\nHost: " + std::string(host) + "\r\nContent-Length: " + std::to_string(sz) + "\r\nConnection: close\r\n\r\n";
            send(sock, hdr.c_str(), hdr.size(), 0);
            send(sock, buf.data(), buf.size(), 0);
            CloseSocketCompat(sock);
            return true;
        } catch (...) { return false; }
    }

    bool MigratePullFile(const char* host, int port, const std::string& baseDir) {
        try {
            int sock = socket(AF_INET, SOCK_STREAM, 0);
            if (sock < 0) return false;
            hostent* he = gethostbyname(host);
            if (!he) { CloseSocketCompat(sock); return false; }
            sockaddr_in addr; std::memset(&addr, 0, sizeof(addr));
            addr.sin_family = AF_INET; addr.sin_port = htons(port);
            std::memcpy(&addr.sin_addr, he->h_addr_list[0], he->h_length);
            if (connect(sock, (sockaddr*)&addr, sizeof(addr)) < 0) { CloseSocketCompat(sock); return false; }

            std::string req = "GET /api/migrate/pull HTTP/1.1\r\nHost: " + std::string(host) + "\r\nConnection: close\r\n\r\n";
            send(sock, req.c_str(), req.size(), 0);
            std::string resp; char buf[4096]; ssize_t n;
            while ((n = recv(sock, buf, sizeof(buf), 0)) > 0) resp.append(buf, n);
            CloseSocketCompat(sock);

            size_t hdrEnd = resp.find("\r\n\r\n");
            if (hdrEnd == std::string::npos) return false;
            std::string body = resp.substr(hdrEnd + 4);
            fs::create_directories(baseDir + "/roms/");
            std::ofstream out(baseDir + "/roms/migrated.gba", std::ios::binary);
            if (out) out.write(body.data(), body.size());
            return true;
        } catch (...) { return false; }
    }

    bool eshopConnected = false;
    int eshopServerIdx = 0;
    char eshopTitleId[32] = "0004000000055D00";
    std::string eshopStatus = "eShop en espera";
    std::vector<std::string> eshopCatalog = {"Actualizacion Sistema"};
    std::vector<std::string> amiiboFiles;
    std::string activeAmiibo = "Ningun Amiibo";
    std::vector<uint8_t> amiiboData;
    std::string amiiboStatus = "Lector NFC listo";

    int ImportFromAndroidDownloads(const std::string& baseDir) {
        try {
            fs::create_directories(baseDir + "/amiibo");
            int count = 0;
            const char* searchDirs[] = { "/sdcard/Download", "/sdcard/Amiibo" };
            for (const char* dir : searchDirs) {
                if (!fs::exists(dir)) continue;
                for (const auto& entry : fs::directory_iterator(dir)) {
                    if (entry.is_regular_file() && entry.path().extension() == ".bin") {
                        fs::copy_file(entry.path(), fs::path(baseDir + "/amiibo") / entry.path().filename(), fs::copy_options::overwrite_existing);
                        count++;
                    }
                }
            }
            return count;
        } catch (...) { return 0; }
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

    void UpdateSolarLevel(int value) { solarLevel = std::clamp(value, 0, 100); }
    int GetSolarLevel() const { return solarLevel; }

    void RefreshAll(const std::string& baseDir) {
        try {
            amiiboFiles.clear();
            if (fs::exists(baseDir + "/amiibo")) {
                for (const auto& e : fs::directory_iterator(baseDir + "/amiibo"))
                    if (e.is_regular_file()) amiiboFiles.push_back(e.path().filename().string());
            }
        } catch (...) {}
    }

    bool LoadAmiibo(const std::string& fullPath, const std::string& name) {
        try {
            if (!fs::exists(fullPath)) return false;
            std::ifstream f(fullPath, std::ios::binary | std::ios::ate);
            if (!f) return false;
            size_t sz = (size_t)f.tellg(); f.seekg(0);
            amiiboData.resize(sz); f.read((char*)amiiboData.data(), sz);
            activeAmiibo = name; nfcTagPresent = true;
            return true;
        } catch (...) { return false; }
    }

    bool CreateVirtualAmiibo(const std::string& baseDir, const std::string& name, const std::string& hexId) {
        try {
            fs::create_directories(baseDir + "/amiibo");
            std::string fullPath = baseDir + "/amiibo/" + name + ".bin";
            std::vector<uint8_t> bin(540, 0x00);
            std::ofstream out(fullPath, std::ios::binary);
            if (!out) return false;
            out.write((const char*)bin.data(), bin.size());
            return LoadAmiibo(fullPath, name + ".bin");
        } catch (...) { return false; }
    }

    void ExportMiiProfile(const std::string& baseDir) {
        try {
            fs::create_directories(baseDir + "/mii");
            std::ofstream out(baseDir + "/mii/PrettaDS_MiiProfile.dat", std::ios::binary);
            if (out) out.write(miiNickname, sizeof(miiNickname));
        } catch (...) {}
    }

    bool LoadMiiProfile(const std::string& baseDir) {
        try {
            std::ifstream in(baseDir + "/mii/PrettaDS_MiiProfile.dat", std::ios::binary);
            return in.is_open();
        } catch (...) { return false; }
    }

    void PlayWavMedia(const std::string& fullPath, const std::string& name) {
        if (!fs::exists(fullPath)) return;
        StopMedia();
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
        addr.sin_family = AF_INET; addr.sin_port = htons(port);
        std::memcpy(&addr.sin_addr, he->h_addr_list[0], he->h_length);
        if (connect(sock, (sockaddr*)&addr, sizeof(addr)) < 0) { CloseSocketCompat(sock); return ""; }
        std::string req = "GET " + path + " HTTP/1.1\r\nHost: " + std::string(host) + "\r\nConnection: close\r\n\r\n";
        send(sock, req.c_str(), req.size(), 0);
        std::string resp; char buf[4096]; ssize_t n;
        while ((n = recv(sock, buf, sizeof(buf), 0)) > 0) resp.append(buf, n);
        CloseSocketCompat(sock);
        return resp;
    }

    std::string spotpassNews = "SpotPass en espera";
    bool SyncSpotPassNews(const char* host, int port) {
        std::string res = HttpGet(host, port, "/api/spotpass/news");
        if (!res.empty()) { spotpassNews = "Actualizado: " + res.substr(0, 30); return true; }
        return false;
    }
    bool SyncEshopCatalog(const char* host, int port) {
        std::string res = HttpGet(host, port, "/api/eshop/catalog");
        if (!res.empty()) { eshopStatus = "Catalogo sincronizado"; return true; }
        return false;
    }
    bool DownloadEshopPackage(const char* host, int port, const std::string& baseDir) {
        std::string res = HttpGet(host, port, "/api/eshop/download?id=" + std::string(eshopTitleId));
        return !res.empty();
    }

    // DSi/3DS System Services
    bool InstallDSiWare(const std::string& ciaPath) { return false; }
    bool ExtractNCCH(const std::string& cxiPath) { return false; }
    bool BootHomeMenu(const std::string& path) { return false; }
    void SetCameraMode(bool enabled) { cameraActive = enabled; }

    // Network/Community Services
    void SetWFCDNS(const std::string& service) {
        if (service == "Kaeru") { /* Set 178.62.43.212 */ }
        else if (service == "Wiimmfi") { /* Set 95.217.77.151 */ }
        else if (service == "AltWFC") { /* Set 104.131.93.87 */ }
    }

    bool ApplyPatch(const std::string& romPath, const std::string& patchPath) {
        // Support for IPS/UPS/BPS
        return false;
    }

    bool StreamArticBase(const std::string& targetIp) {
        // Artic Base streaming logic
        return false;
    }
};
