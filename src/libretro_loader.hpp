#pragma once
#include <array>
#include "platform_compat.hpp"
#include <SDL.h>
#include <SDL_opengl.h>
#include <atomic>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>
#include <fstream>
#include <filesystem>
#include <map>

namespace fs = std::filesystem;

struct retro_variable { const char* key; const char* value; };
struct retro_game_info { const char* path; const void* data; size_t size; const char* meta; };
struct retro_system_av_info { struct { unsigned base_width, base_height, max_width, max_height; float aspect_ratio; } geometry; struct { double fps, sample_rate; } timing; };

typedef bool (*retro_environment_t)(unsigned cmd, void* data);
typedef void (*retro_video_refresh_t)(const void* data, unsigned width, unsigned height, size_t pitch);
typedef void (*retro_audio_sample_t)(int16_t left, int16_t right);
typedef size_t (*retro_audio_sample_batch_t)(const int16_t* data, size_t frames);
typedef void (*retro_input_poll_t)(void);
typedef int16_t (*retro_input_state_t)(unsigned port, unsigned device, unsigned index, unsigned id);
typedef void (*retro_set_audio_sample_batch_t)(retro_audio_sample_batch_t);

class LibretroCore {
public:
    enum class BiosMode { HLE, REAL, MIXED };

    void* handle = nullptr;
    bool loaded = false, gameRunning = false;
    std::string currentRomStem;
    std::vector<uint8_t> romBuffer;
    std::recursive_mutex coreMtx;
    std::atomic<bool> transitioning{false};
    
    static inline float hdScaleFactor = 1.0f;
    static inline std::map<int, int> keyMap;
    static inline bool virtualButtons[16] = {false};
    static inline bool touchPressed = false;
    static inline int16_t touchX = 0, touchY = 0;
    static inline std::vector<uint32_t> frameBuffer;
    static inline int texW = 0, texH = 0;
    static inline GLuint videoTex = 0;

    static inline SDL_AudioStream* audioStream = nullptr;
    static inline SDL_AudioDeviceID audioDev = 0;

    static inline bool wifiEnabled = false;
    static inline std::string g_regionStr;
    static inline std::string dsProtocol;
    static inline bool useDsiMode = false;
    static inline std::string n3dsNetwork;
    static inline std::string gbaProtocol;
    static inline bool shutdownRevival = false;
    static inline bool crossConsoleBridge = false;
    static inline std::string linkedDsRomPath;
    static inline bool dualSlotMultiplayer = false;
    static inline std::string slot2GbaPath;
    static inline std::string slot2SavPath;
    
    static inline bool spotPassActive = false;
    static inline bool amiiboServiceActive = false;
    static inline std::string dnsProfile;

    struct SystemConfig {
        std::string biosPath;
        std::string slot2Path;
        bool useHLE = true;
        BiosMode mode = BiosMode::HLE;
        std::map<std::string, size_t> requiredBios = {
            {"bios7.bin", 16384}, {"bios9.bin", 4096}, {"firmware.bin", 524288}, {"gba_bios.bin", 16384}
        };
    } config;

    void (*retro_init)(void) = nullptr;
    void (*retro_deinit)(void) = nullptr;
    void (*retro_set_environment)(retro_environment_t) = nullptr;
    void (*retro_set_video_refresh)(retro_video_refresh_t) = nullptr;
    void (*retro_set_audio_sample)(retro_audio_sample_t) = nullptr;
    retro_set_audio_sample_batch_t retro_set_audio_sample_batch = nullptr;
    void (*retro_set_input_poll)(retro_input_poll_t) = nullptr;
    void (*retro_set_input_state)(retro_input_state_t) = nullptr;
    void (*retro_get_system_av_info)(struct retro_system_av_info*) = nullptr;
    bool (*retro_load_game)(const struct retro_game_info*) = nullptr;
    bool (*retro_load_game_special)(unsigned, const struct retro_game_info*, size_t) = nullptr;
    void (*retro_unload_game)(void) = nullptr;
    void (*retro_run)(void) = nullptr;
    void* (*retro_get_memory_data)(unsigned) = nullptr;
    size_t (*retro_get_memory_size)(unsigned) = nullptr;
    bool (*retro_serialize)(void*, size_t) = nullptr;
    bool (*retro_unserialize)(const void*, size_t) = nullptr;

    static inline std::string systemDir = "sysdata";
    static inline unsigned pixelFormat = 0;

    static bool EnvironmentCallback(unsigned cmd, void* data) {
        switch (cmd) {
            case 3: *(bool*)data = true; return true;
            case 9: *(const char**)data = systemDir.c_str(); return true;
            case 10: pixelFormat = *(unsigned*)data; return true;
            case 15: {
                struct retro_variable* var = (struct retro_variable*)data;
                std::string key(var->key);
                if (key == "melonds_use_hle_bios") var->value = "enabled";
                else if (key == "melonds_threaded_rendering") var->value = "enabled";
                else if (key == "citra_use_hw_renderer") var->value = "enabled";
                else if (key == "citra_use_cpu_jit") var->value = "enabled";
                else return false;
                return true;
            }
            case 31: *(const char**)data = saveDir.c_str(); return true;
            default: return false;
        }
    }

    static void VideoRefreshCallback(const void* data, unsigned width, unsigned height, size_t pitch) {
        if (!data || width == 0 || height == 0 || pitch < width * 2) return;
        if (width != (unsigned)texW || height != (unsigned)texH) {
            texW = width; texH = height;
            frameBuffer.resize(width * height);
        }

        const uint8_t* src = (const uint8_t*)data;
        for (unsigned y = 0; y < height; ++y) {
            const uint16_t* row = (const uint16_t*)(src + y * pitch);
            for (unsigned x = 0; x < width; ++x) {
                uint16_t p = row[x];
                uint8_t r = ((p >> 11) & 0x1F) << 3;
                uint8_t g = ((p >> 5) & 0x3F) << 2;
                uint8_t b = (p & 0x1F) << 3;
                frameBuffer[y * width + x] = (0xFF << 24) | (r << 16) | (g << 8) | b;
            }
        }

        if (videoTex == 0) glGenTextures(1, &videoTex);
        glBindTexture(GL_TEXTURE_2D, videoTex);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, width, height, 0, GL_BGRA, GL_UNSIGNED_BYTE, frameBuffer.data());
    }

    static size_t AudioSampleBatchCallback(const int16_t* data, size_t frames) {
        if (!audioStream) return 0;
        SDL_AudioStreamPut(audioStream, data, frames * 4);
        return frames;
    }

    static void InputPollCallback() {}
    static int16_t InputStateCallback(unsigned port, unsigned device, unsigned index, unsigned id) { return 0; }

    bool ValidateBios(const std::string& sysDir) {
        fs::create_directories(sysDir);
        bool allPresent = true;
        for (auto const& [name, size] : config.requiredBios) {
            fs::path p = fs::path(sysDir) / name;
            if (!(fs::exists(p) && fs::file_size(p) == size)) allPresent = false;
        }
        config.mode = allPresent ? BiosMode::REAL : BiosMode::HLE;
        return true;
    }

    bool SaveState(int slot) { return false; }
    bool LoadState(int slot) { return false; }
    bool RunFrameSafe() { if (retro_run) { retro_run(); return true; } return false; }
    bool CaptureRawState(std::vector<uint8_t>& st) { return false; }

    void ClearCoreSymbols() {
        retro_init = nullptr; retro_deinit = nullptr; retro_set_environment = nullptr;
        retro_set_video_refresh = nullptr; retro_set_audio_sample = nullptr;
        retro_set_audio_sample_batch = nullptr; retro_set_input_poll = nullptr;
        retro_set_input_state = nullptr; retro_get_system_av_info = nullptr;
        retro_load_game = nullptr; retro_load_game_special = nullptr;
        retro_unload_game = nullptr; retro_run = nullptr;
        retro_get_memory_data = nullptr; retro_get_memory_size = nullptr;
        retro_serialize = nullptr; retro_unserialize = nullptr;
    }

    bool SaveSRAM() {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        if (!gameRunning || !retro_get_memory_data || !retro_get_memory_size) return false;
        void* d = retro_get_memory_data(0);
        size_t sz = retro_get_memory_size(0);
        if (!d || sz == 0) return false;
        try {
            std::ofstream o(saveDir + "/" + currentRomStem + ".sav", std::ios::binary);
            return o.is_open() && (o.write((const char*)d, sz), true);
        } catch (...) { return false; }
    }

    bool LoadCoreAndRom(const std::string& corePath, const std::string& romPath, std::string& err) {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        Unload();
        if (!fs::exists(corePath)) { err = "Core file not found"; return false; }
        
        handle = DynOpen(corePath.c_str());
        if (!handle) return false;

        void* syms[] = { (void**)&retro_init, (void**)&retro_load_game, (void**)&retro_load_game_special, (void**)&retro_run, (void**)&retro_get_memory_data, (void**)&retro_get_memory_size, (void**)&retro_unload_game, (void**)&retro_deinit, (void**)&retro_set_environment, (void**)&retro_set_video_refresh, (void**)&retro_set_audio_sample_batch, (void**)&retro_get_system_av_info, (void**)&retro_set_input_poll, (void**)&retro_set_input_state };
        const char* names[] = { "retro_init", "retro_load_game", "retro_load_game_special", "retro_run", "retro_get_memory_data", "retro_get_memory_size", "retro_unload_game", "retro_deinit", "retro_set_environment", "retro_set_video_refresh", "retro_set_audio_sample_batch", "retro_get_system_av_info", "retro_set_input_poll", "retro_set_input_state" };
        for(int i=0; i<14; ++i) *(void**)syms[i] = DynSym(handle, names[i]);

        if (!retro_init || !retro_load_game || !retro_run) return false;
        if (retro_set_environment) retro_set_environment(EnvironmentCallback);
        if (retro_set_video_refresh) retro_set_video_refresh(VideoRefreshCallback);
        if (retro_set_audio_sample_batch) retro_set_audio_sample_batch(AudioSampleBatchCallback);
        if (retro_set_input_poll) retro_set_input_poll(InputPollCallback);
        if (retro_set_input_state) retro_set_input_state(InputStateCallback);
        
        retro_init();
        
        if (!romPath.empty()) {
            std::ifstream file(romPath, std::ios::binary | std::ios::ate);
            if (file.is_open()) {
                std::streamsize size = file.tellg();
                romBuffer.resize(size);
                file.seekg(0, std::ios::beg);
                file.read(reinterpret_cast<char*>(romBuffer.data()), size);
            }
            retro_game_info info = { romPath.c_str(), romBuffer.data(), romBuffer.size(), nullptr };
            if (!retro_load_game(&info)) return false;
        }

        retro_system_av_info av;
        if (retro_get_system_av_info) retro_get_system_av_info(&av);
        audioStream = SDL_NewAudioStream(AUDIO_S16SYS, 2, (int)av.timing.sample_rate, AUDIO_S16SYS, 2, 48000);
        SDL_AudioSpec want;
        SDL_zero(want);
        want.freq = 48000;
        want.format = AUDIO_S16SYS;
        want.channels = 2;
        audioDev = SDL_OpenAudioDevice(nullptr, 0, &want, nullptr, 0);
        if (audioDev != 0) {
            SDL_PauseAudioDevice(audioDev, 0);
        }

        gameRunning = true;
        return true;
    }

    void Unload() {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        if (gameRunning && retro_unload_game) retro_unload_game();
        if (loaded && retro_deinit) retro_deinit();
        if (audioDev != 0) { SDL_CloseAudioDevice(audioDev); audioDev = 0; }
        if (audioStream) { SDL_FreeAudioStream(audioStream); audioStream = nullptr; }
        ClearCoreSymbols();
        romBuffer.clear();
        if (handle) DynClose(handle);
        handle = nullptr;
        loaded = false;
        gameRunning = false;
    }

    static inline std::string saveDir;
    static inline std::string coresDir;
};
