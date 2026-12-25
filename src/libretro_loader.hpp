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
struct retro_game_geometry { unsigned base_width, base_height, max_width, max_height; float aspect_ratio; };
struct retro_system_timing { double fps, sample_rate; };
struct retro_system_av_info { struct retro_game_geometry geometry; struct retro_system_timing timing; };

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
    std::string lastLoadError;
    static inline bool verifiedMode = false;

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
    bool (*retro_load_game_special)(unsigned, const struct retro_game_info*, size_t) = nullptr;
    void (*retro_unload_game)(void) = nullptr;
    void (*retro_run)(void) = nullptr;
    void (*retro_reset)(void) = nullptr;
    size_t (*retro_serialize_size)(void) = nullptr;
    bool (*retro_serialize)(void*, size_t) = nullptr;
    bool (*retro_unserialize)(const void*, size_t) = nullptr;
    void* (*retro_get_memory_data)(unsigned) = nullptr;
    size_t (*retro_get_memory_size)(unsigned) = nullptr;
    void (*retro_cheat_reset)(void) = nullptr;
    void (*retro_cheat_set)(unsigned, bool, const char*) = nullptr;

    static inline GLuint videoTex = 0;
    static inline unsigned texW = 256, texH = 384, pixelFormat = 2;
    static inline std::vector<uint32_t> frameBuffer;
    static inline SDL_AudioDeviceID audioDev = 0;
    static inline std::string sysDir, saveDir, customDns = "167.86.108.126";
    static inline bool useDsiMode = false, bootToBios = false, wifiEnabled = true;
    static inline std::array<uint16_t, 4> multiPadMasks = {0, 0, 0, 0};
    static inline std::string gbaProtocol = "cable"; 
    static inline std::string dsProtocol = "wifi";   
    static inline std::string n3dsNetwork = "pretendo"; 
    static inline std::string activeDlcPath = "";
    static inline std::string slot2GbaPath = "";
    static inline std::string slot2SavPath = "";
    static inline bool crossConsoleBridge = true;
    static inline bool dualSlotMultiplayer = true;
    static inline bool shutdownRevival = true;
    static inline bool jitEnabled = true, micBlowActive = false;
    static inline int16_t analogAxes[4] = {0, 0, 0, 0};
    static inline int hdScaleFactor = 2;
    static inline bool customTexturesOn = true, audioMute = false, audioBassBoost = false;
    static inline float g_masterVol = 1.0f;
    static inline int16_t lowPassPrevL = 0, lowPassPrevR = 0;
    static inline std::string macAddress = "00:09:BF:4A:7C:12";
    static inline std::string userName = "Jugador";
    static inline std::string userBio = "Jugando en PrettaDS";
    static inline std::string sysLang = "Spanish";
    static inline int favColor = 2, birthDay = 15, birthMonth = 6;
    static inline std::string activeOnlineSuite = "all";
    static inline std::string linkedDsRomPath = "";
    static inline int g_solarLevel = 5;
    static inline bool g_cameraOn = false, g_nfcPresent = false;
    static inline std::string g_regionStr = "Auto";
    static inline bool virtualButtons[16] = {false}, touchPressed = false;
    static inline SDL_Scancode keyMap[16] = {
        SDL_SCANCODE_Z, SDL_SCANCODE_A, SDL_SCANCODE_RSHIFT, SDL_SCANCODE_RETURN,
        SDL_SCANCODE_UP, SDL_SCANCODE_DOWN, SDL_SCANCODE_LEFT, SDL_SCANCODE_RIGHT,
        SDL_SCANCODE_X, SDL_SCANCODE_S, SDL_SCANCODE_Q, SDL_SCANCODE_W,
        SDL_SCANCODE_UNKNOWN, SDL_SCANCODE_UNKNOWN, SDL_SCANCODE_UNKNOWN, SDL_SCANCODE_UNKNOWN
    };
    static inline int16_t touchX = 0, touchY = 0;

    static bool EnvironmentCallback(unsigned cmd, void* data) {
        if (cmd == 10) { pixelFormat = *(unsigned*)data; return true; }
        if (cmd == 9)  { *(const char**)data = sysDir.c_str(); return true; }
        if (cmd == 31) { *(const char**)data = saveDir.c_str(); return true; }
        if (cmd == 3)  { *(bool*)data = true; return true; }
        if (cmd == 15 && data) { 
            auto* var = (retro_variable*)data;
            if (!var->key) return false;
            std::string k(var->key);
            if (k.find("dns") != std::string::npos) { var->value = customDns.c_str(); return true; }
            if (k.find("console_mode") != std::string::npos) { var->value = useDsiMode ? "dsi" : "ds"; return true; }
            if (k.find("boot_directly") != std::string::npos) { var->value = bootToBios ? "disabled" : "enabled"; return true; }
            if (k.find("wifi") != std::string::npos) { var->value = wifiEnabled ? "enabled" : "disabled"; return true; }
            if (k.find("use_bios") != std::string::npos) { var->value = bootToBios ? "ON" : "OFF"; return true; }
            if (k.find("gba_link") != std::string::npos || k.find("sio") != std::string::npos) { var->value = gbaProtocol.c_str(); return true; }
            if (k.find("wireless") != std::string::npos) { var->value = (gbaProtocol == "wireless") ? "ON" : "OFF"; return true; }
            if (k.find("nifi") != std::string::npos) { var->value = (dsProtocol == "nifi") ? "enabled" : "disabled"; return true; }
            if (k.find("is_new_3ds") != std::string::npos) { var->value = "New 3DS"; return true; }
            if (k.find("enable_network") != std::string::npos) { var->value = (n3dsNetwork != "local") ? "enabled" : "disabled"; return true; }
            if (k.find("dsi_wifi") != std::string::npos || k.find("wfc") != std::string::npos) { var->value = "enabled"; return true; }
            if (k.find("spotpass") != std::string::npos || k.find("boss") != std::string::npos) { var->value = "enabled"; return true; }
            if (k.find("miiverse") != std::string::npos) { var->value = "pretendo"; return true; }
            if (k.find("slot2_path") != std::string::npos) { var->value = slot2GbaPath.c_str(); return true; }
            if (k.find("slot2_sav") != std::string::npos) { var->value = slot2SavPath.c_str(); return true; }
            if (shutdownRevival) {
                if (k.find("ssl") != std::string::npos || k.find("cert") != std::string::npos) { var->value = "disabled"; return true; }
                if (k.find("nas") != std::string::npos || k.find("wfc_bypass") != std::string::npos) { var->value = "enabled"; return true; }
                if (k.find("friends") != std::string::npos || k.find("nimbus") != std::string::npos) { var->value = "pretendo"; return true; }
            if (k.find("jit") != std::string::npos || k.find("dynarec") != std::string::npos) { var->value = jitEnabled ? "enabled" : "disabled"; return true; }
            if (k.find("resolution_factor") != std::string::npos || k.find("internal_resolution") != std::string::npos) {
                static char resBuf[8]; std::snprintf(resBuf, 8, "%d", hdScaleFactor); var->value = resBuf; return true;
            }
            if (k.find("mic_input") != std::string::npos) { var->value = micBlowActive ? "blow" : "silence"; return true; }
            if (k.find("custom_textures") != std::string::npos) { var->value = customTexturesOn ? "enabled" : "disabled"; return true; }
            if (k.find("mac") != std::string::npos) { var->value = macAddress.c_str(); return true; }
            if (k.find("username") != std::string::npos || k.find("nickname") != std::string::npos) { var->value = userName.c_str(); return true; }
            if (k.find("language") != std::string::npos) { var->value = sysLang.c_str(); return true; }
            }
            if (k.find("region") != std::string::npos) { var->value = g_regionStr.c_str(); return true; }
            if (k.find("solar") != std::string::npos || k.find("solar_sensor") != std::string::npos) { static char sBuf[8]; std::snprintf(sBuf, 8, "%d", g_solarLevel); var->value = sBuf; return true; }
        }
        return false;
    }

    static void VideoRefreshCallback(const void* data, unsigned width, unsigned height, size_t pitch) {
        if (!data || !width || !height) return;
        texW = width; texH = height; frameBuffer.resize(width * height);
        const uint8_t* src = (const uint8_t*)data;
        for (unsigned y = 0; y < height; ++y) {
            if (pixelFormat == 1) {
                const uint32_t* row = (const uint32_t*)(src + y * pitch);
                for (unsigned x = 0; x < width; ++x) {
                    uint32_t c = row[x];
                    frameBuffer[y * width + x] = (0xFF << 24) | ((c & 0xFF) << 16) | (c & 0xFF00) | ((c >> 16) & 0xFF);
                }
            } else {
                const uint16_t* row = (const uint16_t*)(src + y * pitch);
                for (unsigned x = 0; x < width; ++x) {
                    uint16_t c = row[x];
                    uint8_t r = ((c >> 11) & 0x1F) * 255 / 31, g = ((c >> 5) & 0x3F) * 255 / 63, b = (c & 0x1F) * 255 / 31;
                    frameBuffer[y * width + x] = (0xFF << 24) | (b << 16) | (g << 8) | r;
                }
            }
        }
        if (!videoTex) glGenTextures(1, &videoTex);
        glBindTexture(GL_TEXTURE_2D, videoTex);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, frameBuffer.data());
    }

    static void AudioSampleCallback(int16_t l, int16_t r) {
        if (audioDev) { int16_t s[2] = {l, r}; SDL_QueueAudio(audioDev, s, 4); }
    }
    static size_t AudioBatchCallback(const int16_t* d, size_t f) {
        if (!audioDev || f == 0 || audioMute) return f;
        if (SDL_GetQueuedAudioSize(audioDev) >= 16384) return f;
        static std::vector<int16_t> mixBuf;
        mixBuf.resize(f * 2);
        for (size_t i = 0; i < f; ++i) {
            float l = (float)d[i * 2];
            float r = (float)d[i * 2 + 1];
            if (audioBassBoost) {
                lowPassPrevL = (int16_t)(lowPassPrevL * 0.75f + l * 0.25f);
                lowPassPrevR = (int16_t)(lowPassPrevR * 0.75f + r * 0.25f);
                l += lowPassPrevL * 0.45f;
                r += lowPassPrevR * 0.45f;
            }
            l *= g_masterVol;
            r *= g_masterVol;
            if (l > 32767.0f) l = 32767.0f; else if (l < -32768.0f) l = -32768.0f;
            if (r > 32767.0f) r = 32767.0f; else if (r < -32768.0f) r = -32768.0f;
            mixBuf[i * 2] = (int16_t)l;
            mixBuf[i * 2 + 1] = (int16_t)r;
        }
        SDL_QueueAudio(audioDev, mixBuf.data(), f * 4);
        return f;
    }
    static void InputPollCallback(void) {}

    static int16_t InputStateCallback(unsigned port, unsigned device, unsigned index, unsigned id) {
        if (port >= 1 && port < 4 && (device == 1 || device == 5) && id < 16) return (multiPadMasks[port] & (1 << id)) ? 1 : 0;
        if (port != 0) return 0;
        if (device == 6) return id == 0 ? touchX : (id == 1 ? touchY : (id == 2 && touchPressed ? 1 : 0));
        if (device == 5) { 
            if (index == 0 && id == 0) return analogAxes[0];
            if (index == 0 && id == 1) return analogAxes[1];
            if (index == 1 && id == 0) return analogAxes[2];
            if (index == 1 && id == 1) return analogAxes[3];
            return 0;
        }
        if (device != 1 || id >= 16) return 0;
        const Uint8* k = SDL_GetKeyboardState(nullptr);
        bool p = false;
        if (id < 12 && keyMap[id] != SDL_SCANCODE_UNKNOWN) {
            p = k[keyMap[id]] != 0;
        }
        return (p || virtualButtons[id]) ? 1 : 0;
    }

    bool SaveSRAM() {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        if (!gameRunning || !retro_get_memory_data || !retro_get_memory_size || currentRomStem.empty()) return false;
        size_t sz = retro_get_memory_size(0); void* d = retro_get_memory_data(0);
        if (!d || !sz) return false;
        std::ofstream o(saveDir + "/" + currentRomStem + ".sav", std::ios::binary);
        return o && o.write((const char*)d, sz);
    }
    bool LoadSRAM() {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        if (!gameRunning || !retro_get_memory_data || !retro_get_memory_size || currentRomStem.empty()) return false;
        size_t sz = retro_get_memory_size(0); void* d = retro_get_memory_data(0);
        std::string p = saveDir + "/" + currentRomStem + ".sav";
        if (!d || !sz || !fs::exists(p)) return false;
        std::ifstream i(p, std::ios::binary);
        return i && i.read((char*)d, sz);
    }
    void ApplyCheat(unsigned idx, bool enabled, const char* code) {
        if (verifiedMode) return;
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        if (gameRunning && retro_cheat_set) retro_cheat_set(idx, enabled, code);
    }
    void ClearCheats() {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        if (gameRunning && retro_cheat_reset) retro_cheat_reset();
    }
    bool CaptureRawState(std::vector<uint8_t>& outBuf) {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        if (!gameRunning || !retro_serialize_size || !retro_serialize) return false;
        size_t sz = retro_serialize_size(); if (!sz) return false;
        outBuf.resize(sz);
        return retro_serialize(outBuf.data(), sz);
    }
    bool RestoreRawState(const std::vector<uint8_t>& inBuf) {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        if (!gameRunning || !retro_unserialize || inBuf.empty()) return false;
        return retro_unserialize(inBuf.data(), inBuf.size());
    }
    bool SaveState(int slot) {
        if (verifiedMode) return false;
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        if (!gameRunning || !retro_serialize_size || !retro_serialize) return false;
        size_t sz = retro_serialize_size(); if (!sz) return false;
        std::vector<uint8_t> b(sz); if (!retro_serialize(b.data(), sz)) return false;
        std::ofstream o(saveDir + "/" + currentRomStem + ".state" + std::to_string(slot), std::ios::binary);
        return o && o.write((const char*)b.data(), sz);
    }
    bool LoadState(int slot) {
        if (verifiedMode) return false;
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        if (!gameRunning || !retro_unserialize) return false;
        std::string p = saveDir + "/" + currentRomStem + ".state" + std::to_string(slot);
        if (!fs::exists(p)) return false;
        std::ifstream i(p, std::ios::binary | std::ios::ate); if (!i) return false;
        size_t sz = i.tellg(); i.seekg(0); std::vector<uint8_t> b(sz); i.read((char*)b.data(), sz);
        return retro_unserialize(b.data(), sz);
    }
    void ClearCoreSymbols() {
        retro_init = nullptr; retro_deinit = nullptr; retro_set_environment = nullptr; retro_set_video_refresh = nullptr;
        retro_set_audio_sample = nullptr; retro_set_audio_sample_batch = nullptr; retro_set_input_poll = nullptr;
        retro_set_input_state = nullptr; retro_get_system_av_info = nullptr; retro_load_game = nullptr; retro_load_game_special = nullptr;
        retro_unload_game = nullptr; retro_run = nullptr; retro_reset = nullptr; retro_serialize_size = nullptr;
        retro_serialize = nullptr; retro_unserialize = nullptr; retro_get_memory_data = nullptr; retro_get_memory_size = nullptr;
        retro_cheat_reset = nullptr; retro_cheat_set = nullptr;
    }

    void StopAudioLocked() {
        if (audioDev) {
            SDL_PauseAudioDevice(audioDev, 1);
            SDL_ClearQueuedAudio(audioDev);
            SDL_CloseAudioDevice(audioDev);
            audioDev = 0;
        }
    }

    void Unload() {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        transitioning.store(true);
        const bool wasRunning = gameRunning;
        const bool wasLoaded = loaded;
        gameRunning = false;
        if (wasRunning) {
            try { SaveSRAM(); } catch (...) {}
        }
        StopAudioLocked();
        if (retro_set_video_refresh) retro_set_video_refresh([](const void*, unsigned, unsigned, size_t) {});
        if (retro_set_audio_sample) retro_set_audio_sample([](int16_t, int16_t) {});
        if (retro_set_audio_sample_batch) retro_set_audio_sample_batch([](const int16_t*, size_t frames) -> size_t { return frames; });
        if (retro_set_input_poll) retro_set_input_poll([]() {});
        if (retro_set_input_state) retro_set_input_state([](unsigned, unsigned, unsigned, unsigned) -> int16_t { return 0; });
        if (wasRunning && retro_unload_game) retro_unload_game();
        if (wasLoaded && retro_deinit) retro_deinit();
        ClearCoreSymbols();
        if (handle) { DynClose(handle); handle = nullptr; }
        loaded = false;
        currentRomStem.clear();
        frameBuffer.clear();
        texW = 256; texH = 384; pixelFormat = 2;
        transitioning.store(false);
    }

    bool LoadCoreAndRom(const std::string& corePath, const std::string& romPath, std::string& err) {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        Unload();
        err.clear();
        lastLoadError.clear();
        sysDir = std::string(getenv("HOME")) + "/PrettaDS/system";
        saveDir = std::string(getenv("HOME")) + "/PrettaDS/saves";
        fs::create_directories(sysDir); fs::create_directories(saveDir);
        currentRomStem = romPath.empty() ? "BIOS_SYSTEM" : fs::path(romPath).stem().string();
        handle = DynOpen(corePath.c_str());
        if (!handle) { err = std::string("dlopen: ") + DynErr(); lastLoadError = err; return false; }
        #define SYM(n) *(void**)(&n) = DynSym(handle, #n)
        SYM(retro_init); SYM(retro_deinit); SYM(retro_set_environment); SYM(retro_set_video_refresh);
        SYM(retro_set_audio_sample); SYM(retro_set_audio_sample_batch); SYM(retro_set_input_poll);
        SYM(retro_set_input_state); SYM(retro_get_system_av_info); SYM(retro_load_game); SYM(retro_load_game_special);
        SYM(retro_unload_game); SYM(retro_run); SYM(retro_reset); SYM(retro_serialize_size);
        SYM(retro_serialize); SYM(retro_unserialize); SYM(retro_get_memory_data); SYM(retro_get_memory_size); SYM(retro_cheat_reset); SYM(retro_cheat_set);
        #undef SYM
        if (!retro_init || !retro_load_game || !retro_run) {
            err = "Nucleo invalido/incompleto (faltan simbolos libretro)";
            lastLoadError = err;
            ClearCoreSymbols(); if (handle) { DynClose(handle); handle = nullptr; }
            return false;
        }
        retro_set_environment(EnvironmentCallback); retro_set_video_refresh(VideoRefreshCallback);
        retro_set_audio_sample(AudioSampleCallback); retro_set_audio_sample_batch(AudioBatchCallback);
        retro_set_input_poll(InputPollCallback); retro_set_input_state(InputStateCallback);
        retro_init(); loaded = true;
        bool loadedOk = false;
        std::vector<char> romData;
        retro_game_info info{};
        if (romPath.empty()) {
            if (!bootToBios) { err = "Este nucleo requiere una ROM (boot BIOS desactivado)"; retro_deinit(); ClearCoreSymbols(); DynClose(handle); handle=nullptr; loaded=false; lastLoadError=err; return false; }
            loadedOk = retro_load_game(nullptr);
            if (!loadedOk) err = "El nucleo no pudo arrancar en modo BIOS (faltan BIOS/firmware en system/?)";
        } else {
            std::ifstream f(romPath, std::ios::binary | std::ios::ate);
            if (!f) { err = "No se pudo abrir la ROM: " + romPath; retro_deinit(); ClearCoreSymbols(); DynClose(handle); handle=nullptr; loaded=false; lastLoadError=err; return false; }
            std::streamsize sz = f.tellg(); f.seekg(0, std::ios::beg);
            if (sz <= 0) { err = "La ROM esta vacia o no se pudo leer"; retro_deinit(); ClearCoreSymbols(); DynClose(handle); handle=nullptr; loaded=false; lastLoadError=err; return false; }
            romData.assign((size_t)sz, 0); f.read(romData.data(), sz);
            info.path = romPath.c_str(); info.data = romData.data(); info.size = (size_t)sz; info.meta = nullptr;
            loadedOk = retro_load_game(&info);
            if (!loadedOk) err = "El nucleo rechazo la ROM (core/BIOS/archivo incompatible)";
        }
        if (!loadedOk) {
            lastLoadError = err;
            if (retro_deinit) retro_deinit();
            ClearCoreSymbols(); if (handle) { DynClose(handle); handle=nullptr; }
            loaded = false; gameRunning = false; return false;
        }
        retro_system_av_info av{};
        if (retro_get_system_av_info) {
            retro_get_system_av_info(&av);
            StopAudioLocked();
            SDL_AudioSpec w{}, h{}; w.freq = av.timing.sample_rate > 0 ? (int)av.timing.sample_rate : 44100;
            w.format = AUDIO_S16SYS; w.channels = 2; w.samples = 1024;
            audioDev = SDL_OpenAudioDevice(nullptr, 0, &w, &h, 0);
            if (audioDev) SDL_PauseAudioDevice(audioDev, 0);
        }
        gameRunning = true;
        transitioning.store(false);
        LoadSRAM();
        return true;
    }

    bool RunFrameSafe() {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        if (transitioning.load() || !gameRunning || !retro_run) return false;
        retro_run();
        return true;
    }
};
