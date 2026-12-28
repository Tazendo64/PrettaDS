#pragma once
#include <string>
#include <vector>
#include <fstream>
#include <filesystem>
#include <thread>
#include <atomic>
#include <mutex>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <csignal>
#include <csetjmp>

#if defined(_WIN32)
  #include <winsock2.h>
  #include <ws2tcpip.h>
  #pragma comment(lib, "ws2_32.lib")
  using sock_t = SOCKET;
  #define CLOSE_SOCK closesocket
#else
  #include <sys/socket.h>
  #include <netinet/in.h>
  #include <arpa/inet.h>
  #include <unistd.h>
  using sock_t = int;
  #define INVALID_SOCKET (-1)
  #define CLOSE_SOCK close
#endif

namespace fs = std::filesystem;

struct DesktopSuite {
    std::atomic<bool> dashboardRunning{false};
    std::atomic<bool> wifiTouchRunning{false};
    std::atomic<bool> joyBusConnected{false};
    std::atomic<bool> tasRecording{false};
    std::string friendCode = "3497-6210-8841";
    std::string statusLog = "Suite Pro Lista";
    std::string detectedHdProfile = "Auto HD";
    std::vector<uint32_t> tasInputs;
    std::vector<size_t> ramSearchOffsets;
    uint32_t ramSearchTarget = 0;

    static void InitSockets() {
#if defined(_WIN32)
        static bool wsaDone = false;
        if (!wsaDone) { WSADATA w; WSAStartup(MAKEWORD(2, 2), &w); wsaDone = true; }
#endif
    }

    std::string GetOrCreateFriendCode(const std::string& homeDir) {
        fs::path p = fs::path(homeDir) / "PrettaDS" / "system" / "friend_code.txt";
        if (fs::exists(p)) {
            std::ifstream in(p);
            std::string s;
            if (std::getline(in, s) && s.size() == 14) { friendCode = s; return friendCode; }
        }
        fs::create_directories(p.parent_path());
        uint64_t seed = (uint64_t)std::chrono::high_resolution_clock::now().time_since_epoch().count();
        char buf[32];
        snprintf(buf, sizeof(buf), "%04llu-%04llu-%04llu",
                 (unsigned long long)((seed / 100000000ULL) % 10000ULL),
                 (unsigned long long)((seed / 10000ULL) % 10000ULL),
                 (unsigned long long)(seed % 10000ULL));
        friendCode = buf;
        std::ofstream out(p);
        out << friendCode << "\n";
        return friendCode;
    }

    void StartWebDashboard(int port = 8080) {
        if (dashboardRunning.exchange(true)) return;
        InitSockets();
        std::thread([this, port]() {
            sock_t srv = socket(AF_INET, SOCK_STREAM, 0);
            if (srv == INVALID_SOCKET) { dashboardRunning = false; return; }
            int opt = 1;
            setsockopt(srv, SOL_SOCKET, SO_REUSEADDR, (const char*)&opt, sizeof(opt));
            sockaddr_in addr{};
            addr.sin_family = AF_INET;
            addr.sin_addr.s_addr = INADDR_ANY;
            addr.sin_port = htons((uint16_t)port);
            if (bind(srv, (sockaddr*)&addr, sizeof(addr)) < 0 || listen(srv, 4) < 0) {
                CLOSE_SOCK(srv);
                dashboardRunning = false;
                return;
            }
            statusLog = "Dashboard Web activo en http://127.0.0.1:" + std::to_string(port);
            while (dashboardRunning.load()) {
                sock_t cli = accept(srv, nullptr, nullptr);
                if (cli == INVALID_SOCKET) break;
                char req[512] = {0};
                recv(cli, req, sizeof(req) - 1, 0);
                std::string body =
                    "<!DOCTYPE html><html><head><meta charset='utf-8'><title>PrettaDS Desktop Dashboard</title>"
                    "<style>body{font-family:sans-serif;background:#0d1117;color:#e6edf3;padding:24px;max-width:640px;margin:auto}"
                    ".card{background:#161b22;border:1px solid #30363d;border-radius:10px;padding:16px;margin-bottom:12px}"
                    "h1{color:#58a6ff}</style></head><body><h1>PrettaDS • Dashboard en Vivo</h1>"
                    "<div class='card'><b>Plataforma:</b> Escritorio (Linux / macOS / Windows)<br>"
                    "<b>Codigo de Amigo:</b> " + friendCode + "<br>"
                    "<b>Perfil HD:</b> " + detectedHdProfile + "</div>"
                    "<div class='card'><b>Pantalla Tactil Wi-Fi:</b> Puerto :8899 listo</div></body></html>";
                std::string hdr = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " +
                                  std::to_string(body.size()) + "\r\n\r\n" + body;
                send(cli, hdr.c_str(), (int)hdr.size(), 0);
                CLOSE_SOCK(cli);
            }
            CLOSE_SOCK(srv);
        }).detach();
    }

    void ConnectJoyBusGameCube(const std::string& ip, int port = 49420) {
        InitSockets();
        std::thread([this, ip, port]() {
            sock_t s = socket(AF_INET, SOCK_STREAM, 0);
            if (s == INVALID_SOCKET) return;
            sockaddr_in dst{};
            dst.sin_family = AF_INET;
            dst.sin_port = htons((uint16_t)port);
            inet_pton(AF_INET, ip.c_str(), &dst.sin_addr);
            if (connect(s, (sockaddr*)&dst, sizeof(dst)) == 0) {
                joyBusConnected = true;
                statusLog = "JoyBus GBA-GameCube conectado a Dolphin (" + ip + ":" + std::to_string(port) + ")";
                uint8_t cmd[8] = {0};
                while (joyBusConnected.load() && recv(s, (char*)cmd, sizeof(cmd), 0) > 0) {
                    if (cmd[0] == 0x00 || cmd[0] == 0xFF) {
                        uint8_t id[3] = {0x00, 0x04, 0x00};
                        send(s, (const char*)id, 3, 0);
                    }
                }
            } else {
                statusLog = "JoyBus: sin respuesta de Dolphin en " + ip + ":" + std::to_string(port);
            }
            joyBusConnected = false;
            CLOSE_SOCK(s);
        }).detach();
    }

    bool ExportPortablePretta(const std::string& homeDir, const std::string& romName) {
        if (romName.empty()) { statusLog = "Selecciona una ROM primero"; return false; }
        fs::path base = fs::path(homeDir) / "PrettaDS";
        fs::path outDir = base / "backups";
        fs::create_directories(outDir);
        std::string stem = fs::path(romName).stem().string();
        fs::path outFile = outDir / (stem + ".pretta");
        std::ofstream out(outFile, std::ios::binary);
        if (!out) return false;
        std::string hdr = "PRETTA_PORTABLE_V1\nGAME=" + stem + "\nFC=" + friendCode + "\n";
        out.write(hdr.data(), (std::streamsize)hdr.size());
        fs::path sav = base / "saves" / (stem + ".sav");
        if (fs::exists(sav)) {
            std::ifstream in(sav, std::ios::binary);
            out << in.rdbuf();
        }
        statusLog = "Respaldo portable creado: " + outFile.filename().string();
        return true;
    }


    std::string Find3dsHomeMenuApp(const std::string& homeDir) {
        fs::path nandDir = fs::path(homeDir) / "PrettaDS" / "saves" / "Citra" / "nand" / "0000000000000000" / "title" / "00040030";
        if (!fs::exists(nandDir)) return "";
        for (const auto& tid : fs::directory_iterator(nandDir)) {
            fs::path cdir = tid.path() / "content";
            if (!fs::exists(cdir)) continue;
            std::string best;
            for (const auto& f : fs::directory_iterator(cdir)) {
                std::string ext = f.path().extension().string();
                std::transform(ext.begin(), ext.end(), ext.begin(), ::tolower);
                if (ext == ".app" && f.path().string() > best) best = f.path().string();
            }
            if (!best.empty()) return best;
        }
        return "";
    }

    void ExportTasPtas(const std::string& homeDir, const std::string& romName) {
        fs::path outDir = fs::path(homeDir) / "PrettaDS" / "tas";
        fs::create_directories(outDir);
        std::string stem = romName.empty() ? "session" : fs::path(romName).stem().string();
        fs::path outFile = outDir / (stem + ".ptas");
        std::ofstream out(outFile, std::ios::binary);
        const char magic[8] = {'P','T','A','S','0','0','0','1'};
        out.write(magic, 8);
        if (!tasInputs.empty()) {
            out.write((const char*)tasInputs.data(), (std::streamsize)(tasInputs.size() * sizeof(uint32_t)));
        }
        statusLog = "Archivo TAS guardado: " + outFile.filename().string() + " (" + std::to_string(tasInputs.size()) + " frames)";
    }
};
