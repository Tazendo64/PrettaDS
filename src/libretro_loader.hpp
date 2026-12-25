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

class LibretroCore {
public:
    void* handle = nullptr;
    bool loaded = false, gameRunning = false;
    std::string currentRomStem;
    std::recursive_mutex coreMtx;
    std::atomic<bool> transitioning{false};
    
    void (*retro_init)(void) = nullptr;
    void (*retro_deinit)(void) = nullptr;
    void (*retro_set_environment)(retro_environment_t) = nullptr;
    void (*retro_set_video_refresh)(retro_video_refresh_t) = nullptr;
    void (*retro_set_audio_sample)(retro_audio_sample_t) = nullptr;
    void (*retro_set_audio_sample_batch)(retro_audio_sample_batch_t) = nullptr;
    void (*retro_set_input_poll)(retro_input_poll_t) = nullptr;
    void (*retro_set_input_state)(retro_input_state_t) = nullptr;
    void (*retro_get_system_av_info)(struct retro_system_av_info*) = nullptr;
    bool (*retro_load_game)(const struct retro_game_info*) = nullptr;
    void (*retro_unload_game)(void) = nullptr;
    void (*retro_run)(void) = nullptr;
    void* (*retro_get_memory_data)(unsigned) = nullptr;
    size_t (*retro_get_memory_size)(unsigned) = nullptr;
    bool (*retro_serialize)(void*, size_t) = nullptr;
    bool (*retro_unserialize)(const void*, size_t) = nullptr;

    void ClearCoreSymbols() {
        retro_init = nullptr; retro_deinit = nullptr; retro_set_environment = nullptr;
        retro_set_video_refresh = nullptr; retro_set_audio_sample = nullptr;
        retro_set_audio_sample_batch = nullptr; retro_set_input_poll = nullptr;
        retro_set_input_state = nullptr; retro_get_system_av_info = nullptr;
        retro_load_game = nullptr; retro_unload_game = nullptr; retro_run = nullptr;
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

        #define SYM(n) *(void**)(&n) = DynSym(handle, #n)
        SYM(retro_init); SYM(retro_load_game); SYM(retro_run); SYM(retro_get_memory_data);
        // ... (other symbols)
        #undef SYM

        if (!retro_init || !retro_load_game || !retro_run) return false;
        
        retro_init();
        if (!romPath.empty()) {
            if (!fs::exists(romPath)) return false;
            // ... (load game logic)
        }
        gameRunning = true;
        return true;
    }

    void Unload() {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        if (gameRunning && retro_unload_game) retro_unload_game();
        if (loaded && retro_deinit) retro_deinit();
        ClearCoreSymbols();
        if (handle) DynClose(handle);
        handle = nullptr;
        loaded = false;
        gameRunning = false;
    }

    static inline std::string saveDir;
};
