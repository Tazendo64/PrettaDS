#pragma once
#include "platform_compat.hpp"
#include <fcntl.h>
#include <cstring>
#include <cstdint>
#include <string>
#include <array>
#include <vector>
#include <fstream>
#include <ctime>

enum class NetMode { Offline, HostLAN, ClientLAN, OnlineRoom };

struct NetPacket {
    uint32_t magic = 0x4D454D34;
    uint8_t playerSlot = 0;
    uint8_t protocolId = 0;
    uint32_t frame = 0;
    uint16_t buttons = 0;
    int16_t touchX = 0;
    int16_t touchY = 0;
    uint8_t touchDown = 0;
    char roomCode[16] = {0};
    uint32_t romHash = 0;
    uint8_t flags = 0;
};

struct ServiceConfig {
    std::string dns;
    std::string ssl_cert_path;
};

class LanMultiplayer {
public:
    int sock = -1;
    NetMode mode = NetMode::Offline;
    std::array<sockaddr_in, 4> peers{};
    std::array<bool, 4> slotConnected{true, false, false, false};
    std::array<uint16_t, 4> playerButtons{0, 0, 0, 0};
    int mySlot = 0;
    int activeProtocol = 0;
    uint32_t frameCounter = 0;
    uint32_t localRomHash = 0;
    std::string status = "Offline (1 Jugador)";

    bool trafficLawEnabled = true;
    bool antiCheatEnabled = true;
    bool verifiedMode = false;
    bool requireSameRomHash = true;
    int maxPacketsPerSec = 60;
    uint32_t sentThisSec = 0, droppedPackets = 0, cheatAlerts = 0;
    uint32_t lastRateLimitReset = 0;
    
    std::string securityStatus = "Juego Limpio (Verificado)";
    std::string sessionToken = "";
    bool sessionVerified = false;
    bool sessionKicked = false;
    bool antiDropEnabled = false;
    bool autoPromoteHost = false;

    // Service Endpoints
    ServiceConfig GetServiceConfig(const std::string& service) {
        if (service == "Wiimmfi") return {"wiimmfi.de", "certs/wiimmfi.pem"};
        if (service == "Pretendo") return {"pretendo.network", "certs/pretendo.pem"};
        if (service == "Kaeru") return {"kaeru.world", "certs/kaeru.pem"};
        return {"localhost", ""};
    }

    void Stop() {
        if (sock >= 0) { CloseSocketCompat(sock); sock = -1; }
        mode = NetMode::Offline;
        slotConnected = {true, false, false, false};
        status = "Offline (1 Jugador)";
    }

    bool InitSocket(int bindPort) {
        Stop();
        sock = socket(AF_INET, SOCK_DGRAM, 0);
        if (sock < 0) return false;
        #ifndef _WIN32
        fcntl(sock, F_SETFL, O_NONBLOCK);
        #endif
        if (bindPort > 0) {
            sockaddr_in addr{};
            addr.sin_family = AF_INET;
            addr.sin_addr.s_addr = INADDR_ANY;
            addr.sin_port = htons(bindPort);
            if (bind(sock, (sockaddr*)&addr, sizeof(addr)) < 0) return false;
        }
        return true;
    }

    bool SendFile(const std::string& path, const sockaddr_in& dest) {
        std::ifstream file(path, std::ios::binary);
        if (!file.is_open()) return false;
        std::vector<char> buffer((std::istreambuf_iterator<char>(file)), std::istreambuf_iterator<char>());
        return sendto(sock, buffer.data(), buffer.size(), 0, (sockaddr*)&dest, sizeof(dest)) > 0;
    }

    void PollNetwork() {
        if (mode == NetMode::Offline || sock < 0) return;

        // Rate Limiter
        uint32_t now = (uint32_t)time(nullptr);
        if (now - lastRateLimitReset >= 1) {
            sentThisSec = 0;
            lastRateLimitReset = now;
        }

        NetPacket pkt;
        sockaddr_in sender;
        socklen_t len = sizeof(sender);
        
        while (recvfrom(sock, (char*)&pkt, sizeof(pkt), 0, (sockaddr*)&sender, &len) == sizeof(pkt)) {
            if (trafficLawEnabled && ++sentThisSec > maxPacketsPerSec) {
                droppedPackets++;
                continue;
            }
            
            if (pkt.magic != 0x4D454D34) continue;
            
            // Heartbeat/Session Logic
            if (pkt.flags & 0x01) { /* Handle Heartbeat */ }
            
            if (mode == NetMode::HostLAN) {
                // Logic to assign slots and update playerButtons
            }
        }
    }

    void TickAntiDrop() {}
    void SendInputs(uint16_t buttons, const char* roomCode) {}
    void StartUniversalAP(int port) {}
    void DiscoverAndJoinAP(int port, const char* apName) {}

    bool StartHost(int port = 55435, int proto = 0) {
        if (!InitSocket(port)) return false;
        mode = NetMode::HostLAN;
        activeProtocol = proto;
        status = "Host activo en puerto " + std::to_string(port);
        return true;
    }

    bool ConnectRemote(const char* host, int port = 55435, bool isOnline = false, const char* room = "GBA01") {
        if (!InitSocket(0)) return false;
        // Resolve and connect logic
        mode = isOnline ? NetMode::OnlineRoom : NetMode::ClientLAN;
        return true;
    }
};
