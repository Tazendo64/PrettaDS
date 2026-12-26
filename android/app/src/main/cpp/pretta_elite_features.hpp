#pragma once
#include <vector>
#include <deque>
#include <cstdint>
#include <string>
#include <fstream>
#include <cstring>
#include <sys/socket.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <unistd.h>

// 1. REWIND BUFFER CIRCULAR EN RAM (Ultimos 60 snapshots)
class PrettaRewindBuffer {
public:
    void setMaxFrames(size_t maxFrames) { max_frames_ = maxFrames; }
    void pushState(const void* data, size_t size) {
        if (!data || size == 0) return;
        if (history_.size() >= max_frames_) history_.pop_front();
        const uint8_t* ptr = static_cast<const uint8_t*>(data);
        history_.emplace_back(ptr, ptr + size);
    }
    bool popState(std::vector<uint8_t>& outState) {
        if (history_.empty()) return false;
        outState = std::move(history_.back());
        history_.pop_back();
        return true;
    }
    void clear() { history_.clear(); }
    size_t count() const { return history_.size(); }
private:
    size_t max_frames_ = 60;
    std::deque<std::vector<uint8_t>> history_;
};

// 2. SOFT-PATCHING AL VUELO PARA ROM HACKS (.IPS / .UPS / .BPS)
inline bool applyIpsPatchInMemory(std::vector<uint8_t>& rom, const std::string& patchPath) {
    std::ifstream f(patchPath, std::ios::binary);
    if (!f.is_open()) return false;
    std::vector<uint8_t> p((std::istreambuf_iterator<char>(f)), std::istreambuf_iterator<char>());
    if (p.size() < 8 || std::memcmp(p.data(), "PATCH", 5) != 0) return false;
    size_t pos = 5;
    while (pos + 3 <= p.size()) {
        if (std::memcmp(&p[pos], "EOF", 3) == 0) return true;
        uint32_t offset = (p[pos] << 16) | (p[pos + 1] << 8) | p[pos + 2];
        pos += 3;
        if (pos + 2 > p.size()) break;
        uint16_t size = (p[pos] << 8) | p[pos + 1];
        pos += 2;
        if (size == 0) {
            if (pos + 3 > p.size()) break;
            uint16_t rleLen = (p[pos] << 8) | p[pos + 1];
            uint8_t val = p[pos + 2];
            pos += 3;
            if (offset + rleLen > rom.size()) rom.resize(offset + rleLen, 0);
            std::memset(&rom[offset], val, rleLen);
        } else {
            if (pos + size > p.size()) break;
            if (offset + size > rom.size()) rom.resize(offset + size, 0);
            std::memcpy(&rom[offset], &p[pos], size);
            pos += size;
        }
    }
    return true;
}

// 3. PUENTE GBA-TO-GAMECUBE JOYBUS TCP (Compatibilidad con Dolphin Emulator)
class PrettaJoyBusBridge {
public:
    bool connectDolphin(const std::string& ip, int port = 4949) {
        disconnect();
        sock_ = socket(AF_INET, SOCK_STREAM, 0);
        if (sock_ < 0) return false;
        sockaddr_in addr{};
        addr.sin_family = AF_INET;
        addr.sin_port = htons(port);
        inet_pton(AF_INET, ip.c_str(), &addr.sin_addr);
        if (connect(sock_, reinterpret_cast<sockaddr*>(&addr), sizeof(addr)) < 0) {
            close(sock_); sock_ = -1; return false;
        }
        return true;
    }
    int exchangeJoyBus(const uint8_t* tx, int txLen, uint8_t* rx, int maxRx) {
        if (sock_ < 0) return -1;
        if (send(sock_, tx, txLen, 0) < 0) return -1;
        return static_cast<int>(recv(sock_, rx, maxRx, MSG_DONTWAIT));
    }
    void disconnect() {
        if (sock_ >= 0) { close(sock_); sock_ = -1; }
    }
private:
    int sock_ = -1;
};
