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
#include <chrono>

enum class NetMode { Offline, HostLAN, ClientLAN, OnlineRoom };

struct NetPacket {
    uint32_t magic = 0x4D454D34;
    uint8_t type = 0;
    uint8_t playerSlot = 0;
    uint32_t frame = 0;
    uint32_t inputs = 0;
};

class LanMultiplayer {
public:
    int sock = -1;
    NetMode mode = NetMode::Offline;
    bool antiDropEnabled = true;
    bool verifiedMode = false;
    uint32_t localRomHash = 0;
    std::string sessionToken;
    bool sessionKicked = false;
    bool sessionVerified = false;
    std::string securityStatus;
    std::chrono::steady_clock::time_point lastPacketTime;
    sockaddr_in hostAddr{};

    bool autoPromoteHost = false;
    std::string status;
    bool trafficLawEnabled = false;
    bool antiCheatEnabled = false;
    int maxPacketsPerSec = 60;
    uint32_t cheatAlerts = 0;
    uint32_t droppedPackets = 0;

    void Stop() {
        if (sock >= 0) { CloseSocketCompat(sock); sock = -1; }
        mode = NetMode::Offline;
    }

    bool InitSocket(int bindPort) {
        Stop();
        sock = socket(AF_INET, SOCK_DGRAM, 0);
        if (sock < 0) return false;
        
        #ifdef _WIN32
        u_long mode = 1; ioctlsocket(sock, FIONBIO, &mode);
        #else
        fcntl(sock, F_SETFL, O_NONBLOCK);
        #endif

        if (bindPort > 0) {
            sockaddr_in addr{};
            addr.sin_family = AF_INET;
            addr.sin_addr.s_addr = INADDR_ANY;
            addr.sin_port = htons(bindPort);
            if (bind(sock, (sockaddr*)&addr, sizeof(addr)) < 0) { Stop(); return false; }
        }
        return true;
    }

    void StartHost(int port, int protoIdx) {
        if (InitSocket(port)) {
            mode = NetMode::HostLAN;
        }
    }

    void StartUniversalAP(int port) {
        if (InitSocket(port)) {
            mode = NetMode::HostLAN;
        }
    }

    void DiscoverAndJoinAP(const std::string& ip, int port) {
        if (InitSocket(0)) {
            hostAddr.sin_family = AF_INET;
            hostAddr.sin_port = htons(port);
            inet_pton(AF_INET, ip.c_str(), &hostAddr.sin_addr);
            mode = NetMode::ClientLAN;
            lastPacketTime = std::chrono::steady_clock::now();
        }
    }

    void DiscoverAndJoinAP(int port, const char* ip) {
        DiscoverAndJoinAP(std::string(ip), port);
    }

    void SendInputs(uint32_t inputs, int slot) {
        if (mode == NetMode::Offline || sock < 0) return;
        NetPacket pkt;
        pkt.inputs = inputs;
        pkt.playerSlot = (uint8_t)slot;
        sendto(sock, (char*)&pkt, sizeof(pkt), 0, (sockaddr*)&hostAddr, sizeof(hostAddr));
    }

    void SendInputs(uint16_t inputs, const char* roomCode) {
        if (mode == NetMode::Offline || sock < 0) return;
        NetPacket pkt;
        pkt.inputs = inputs;
        pkt.frame = 0; // Sync frame
        sendto(sock, (char*)&pkt, sizeof(pkt), 0, (sockaddr*)&hostAddr, sizeof(hostAddr));
    }

    void ConnectRemote(const std::string& ip, int port, bool verified, const std::string& proto) {
        InitSocket(0);
        hostAddr.sin_family = AF_INET;
        hostAddr.sin_port = htons(port);
        inet_pton(AF_INET, ip.c_str(), &hostAddr.sin_addr);
        mode = NetMode::OnlineRoom;
        this->verifiedMode = verified;
    }

    std::vector<std::string> chatLog;
    void SendChatMessage(const std::string& msg) { chatLog.push_back(msg); if (sock >= 0 && mode != NetMode::Offline) { NetPacket pkt{}; pkt.magic = 0x4D454C34; pkt.type = 99; sendto(sock, (const char*)&pkt, sizeof(pkt), 0, (sockaddr*)&hostAddr, sizeof(hostAddr)); } }
    bool gbaWirelessAdapter = false;
    void SetGBAWirelessMode(bool enabled) { gbaWirelessAdapter = enabled; if (enabled) InitSocket(6490); }

    void TickAntiDrop() {
        if (mode != NetMode::ClientLAN || !antiDropEnabled) return;
        auto now = std::chrono::steady_clock::now();
        if (std::chrono::duration_cast<std::chrono::seconds>(now - lastPacketTime).count() > 5) {
            lastPacketTime = now;
        }
    }

    void PollNetwork() {
        if (mode == NetMode::Offline || sock < 0) return;
        NetPacket pkt;
        sockaddr_in sender;
        socklen_t len = sizeof(sender);
        
        int bytes = recvfrom(sock, (char*)&pkt, sizeof(pkt), 0, (sockaddr*)&sender, &len);
        if (bytes == sizeof(pkt)) {
            if (pkt.magic == 0x4D454D34) {
                lastPacketTime = std::chrono::steady_clock::now();
            }
        }
    }

    bool SendFile(const std::string& path, const sockaddr_in& dest) {
        try {
            if (!fs::exists(path)) return false;
            std::ifstream file(path, std::ios::binary);
            if (!file.is_open()) return false;
            std::vector<char> buffer((std::istreambuf_iterator<char>(file)), std::istreambuf_iterator<char>());
            return sendto(sock, buffer.data(), buffer.size(), 0, (sockaddr*)&dest, sizeof(dest)) > 0;
        } catch (...) { return false; }
    }
};
