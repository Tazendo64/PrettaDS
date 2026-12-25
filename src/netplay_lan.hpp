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
    uint32_t frame = 0;
};

class LanMultiplayer {
public:
    int sock = -1;
    NetMode mode = NetMode::Offline;

    void Stop() {
        if (sock >= 0) { CloseSocketCompat(sock); sock = -1; }
        mode = NetMode::Offline;
    }

    bool InitSocket(int bindPort) {
        Stop();
        sock = socket(AF_INET, SOCK_DGRAM, 0);
        if (sock < 0) return false;
        
        // Set non-blocking to prevent thread hangs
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

    void PollNetwork() {
        if (mode == NetMode::Offline || sock < 0) return;
        NetPacket pkt;
        sockaddr_in sender;
        socklen_t len = sizeof(sender);
        
        // Use non-blocking recvfrom
        int bytes = recvfrom(sock, (char*)&pkt, sizeof(pkt), 0, (sockaddr*)&sender, &len);
        if (bytes == sizeof(pkt)) {
            if (pkt.magic == 0x4D454D34) {
                // Process packet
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
