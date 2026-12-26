#pragma once
#include <cstdint>
#include <vector>
#include <string>
#include <fstream>
#include <cstring>
#include <mutex>

// 1. BUSCADOR Y EDITOR DE RAM EN VIVO (CHEAT ENGINE NATIVO PARA GBA / DS / 3DS)
struct RamSearchResult {
    size_t offset;
    uint32_t value;
};

struct FrozenAddress {
    size_t offset;
    uint32_t value;
    int byteWidth; // 1, 2 o 4 bytes
};

class PrettaRamScanner {
public:
    std::vector<RamSearchResult> results;
    std::vector<FrozenAddress> frozen;
    std::mutex mtx;

    // Primer escaneo por valor exacto (8, 16 o 32 bits)
    void scanExact(uint8_t* ram, size_t ramSize, uint32_t target, int width) {
        std::lock_guard<std::mutex> lock(mtx);
        results.clear();
        if (!ram || ramSize < static_cast<size_t>(width)) return;
        for (size_t i = 0; i + width <= ramSize; i += width) {
            uint32_t v = readVal(ram + i, width);
            if (v == target) {
                results.push_back({i, v});
                if (results.size() >= 2000) break;
            }
        }
    }

    // Filtrar resultados previos con nuevo valor
    void filterExact(uint8_t* ram, size_t ramSize, uint32_t target, int width) {
        std::lock_guard<std::mutex> lock(mtx);
        if (!ram) return;
        std::vector<RamSearchResult> next;
        for (const auto& r : results) {
            if (r.offset + width <= ramSize) {
                uint32_t v = readVal(ram + r.offset, width);
                if (v == target) next.push_back({r.offset, v});
            }
        }
        results = std::move(next);
    }

    // Escribir y congelar direccion en cada frame
    void freezeAddress(size_t offset, uint32_t val, int width) {
        std::lock_guard<std::mutex> lock(mtx);
        for (auto& f : frozen) {
            if (f.offset == offset) { f.value = val; f.byteWidth = width; return; }
        }
        frozen.push_back({offset, val, width});
    }

    void applyFrozen(uint8_t* ram, size_t ramSize) {
        std::lock_guard<std::mutex> lock(mtx);
        if (!ram) return;
        for (const auto& f : frozen) {
            if (f.offset + f.byteWidth <= ramSize) {
                writeVal(ram + f.offset, f.value, f.byteWidth);
            }
        }
    }

private:
    static uint32_t readVal(const uint8_t* p, int w) {
        if (w == 1) return p[0];
        if (w == 2) return p[0] | (p[1] << 8);
        return p[0] | (p[1] << 8) | (p[2] << 16) | (p[3] << 24);
    }
    static void writeVal(uint8_t* p, uint32_t v, int w) {
        p[0] = v & 0xFF;
        if (w >= 2) p[1] = (v >> 8) & 0xFF;
        if (w == 4) { p[2] = (v >> 16) & 0xFF; p[3] = (v >> 24) & 0xFF; }
    }
};

// 2. GRABADOR Y REPRODUCTOR TAS DETERMINISTA FRAME A FRAME (.PTAS)
#pragma pack(push, 1)
struct TasFrameInput {
    uint32_t buttonsMask;
    int16_t circleX;
    int16_t circleY;
    int16_t cstickX;
    int16_t cstickY;
    int16_t touchX;
    int16_t touchY;
    uint8_t touchDown;
};
#pragma pack(pop)

class PrettaTasEngine {
public:
    enum class Mode { IDLE, RECORDING, PLAYBACK };
    Mode mode = Mode::IDLE;
    std::vector<TasFrameInput> frames;
    size_t playbackIndex = 0;

    void startRecording() {
        frames.clear();
        playbackIndex = 0;
        mode = Mode::RECORDING;
    }

    void recordFrame(const TasFrameInput& in) {
        if (mode == Mode::RECORDING) frames.push_back(in);
    }

    bool startPlayback() {
        if (frames.empty()) return false;
        playbackIndex = 0;
        mode = Mode::PLAYBACK;
        return true;
    }

    bool nextPlaybackFrame(TasFrameInput& out) {
        if (mode != Mode::PLAYBACK || playbackIndex >= frames.size()) {
            mode = Mode::IDLE;
            return false;
        }
        out = frames[playbackIndex++];
        return true;
    }

    bool saveToFile(const std::string& path) const {
        std::ofstream f(path, std::ios::binary);
        if (!f.is_open()) return false;
        f.write("PTAS", 4);
        uint32_t count = static_cast<uint32_t>(frames.size());
        f.write(reinterpret_cast<const char*>(&count), sizeof(count));
        if (count > 0) {
            f.write(reinterpret_cast<const char*>(frames.data()), count * sizeof(TasFrameInput));
        }
        return true;
    }

    bool loadFromFile(const std::string& path) {
        std::ifstream f(path, std::ios::binary);
        if (!f.is_open()) return false;
        char magic[4]{};
        f.read(magic, 4);
        if (std::memcmp(magic, "PTAS", 4) != 0) return false;
        uint32_t count = 0;
        f.read(reinterpret_cast<char*>(&count), sizeof(count));
        frames.resize(count);
        if (count > 0) {
            f.read(reinterpret_cast<char*>(frames.data()), count * sizeof(TasFrameInput));
        }
        playbackIndex = 0;
        return true;
    }
};
