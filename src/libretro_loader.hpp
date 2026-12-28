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
#include <iostream>

namespace fs = std::filesystem;

struct retro_variable { const char* key; const char* value; };
struct retro_game_info { const char* path; const void* data; size_t size; const char* meta; };
struct retro_system_av_info { struct { unsigned base_width, base_height, max_width, max_height; float aspect_ratio; } geometry; struct { double fps, sample_rate; } timing; };
struct retro_hw_render_callback { unsigned context_type; void (*context_reset)(void); uintptr_t (*get_current_framebuffer)(void); uintptr_t (*get_proc_address)(const char*); void (*context_destroy)(void); bool debug_context; };

typedef bool (*retro_environment_t)(unsigned cmd, void* data);
typedef void (*retro_video_refresh_t)(const void* data, unsigned width, unsigned height, size_t pitch);
typedef void (*retro_audio_sample_t)(int16_t left, int16_t right);
typedef size_t (*retro_audio_sample_batch_t)(const int16_t* data, size_t frames);
typedef void (*retro_input_poll_t)(void);
typedef int16_t (*retro_input_state_t)(unsigned port, unsigned device, unsigned index, unsigned id);

class LibretroCore {
public:
    enum class BiosMode { HLE, REAL, MIXED };

    void* handle = nullptr;
    bool loaded = false, gameRunning = false;
    void Reset() { if (handle && gameRunning) { auto fn = (void(*)())dlsym(handle, "retro_reset"); if (fn) fn(); } }
    std::string currentRomStem;
    std::vector<uint8_t> romBuffer;
    std::vector<uint8_t> gbaRomBuffer;
    std::string currentDsRomPath;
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

    static inline bool wifiEnabled = false;
    static inline std::string g_regionStr;
    static inline std::string dsProtocol;
    static inline bool useDsiMode = false;
    static inline bool bootIntoBiosMenu = false;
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

    static inline SDL_AudioDeviceID audioDev = 0;
    static inline double audioSampleRate = 32768.0;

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
    void (*retro_set_audio_sample_batch)(retro_audio_sample_batch_t) = nullptr;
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
    static inline unsigned pixelFormat = 0; // 0: 0RGB1555, 1: XRGB8888, 2: RGB565

    static bool EnvironmentCallback(unsigned cmd, void* data) {
        switch (cmd) {
            case 3: // RETRO_ENVIRONMENT_GET_CAN_DUPE
                *(bool*)data = true;
                return true;
            case 52: // RETRO_ENVIRONMENT_GET_CORE_OPTIONS_VERSION
                *(unsigned*)data = 2;
                return true;
            case 53: // RETRO_ENVIRONMENT_SET_CORE_OPTIONS
            case 65: // RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2
            case 67: // RETRO_ENVIRONMENT_SET_CORE_OPTIONS_DISPLAY
                return true;
            case 9: // RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY
            {
                static std::string absSystemDir = "/data/data/com.termux/files/home/PrettaDS/system";
                *(const char**)data = absSystemDir.c_str();
                return true;
            }
            case 10: // RETRO_ENVIRONMENT_SET_PIXEL_FORMAT
                pixelFormat = *(unsigned*)data;
                return true;
            case 14: // RETRO_ENVIRONMENT_SET_HW_RENDER
            {
                auto* hw = (struct retro_hw_render_callback*)data;
                hw->context_type = 3; // RETRO_HW_CONTEXT_OPENGLES3
                hw->get_current_framebuffer = []() -> uintptr_t { return 0; };
                hw->get_proc_address = [](const char* sym) -> uintptr_t { return (uintptr_t)SDL_GL_GetProcAddress(sym); };
                return true;
            }
            case 15: // RETRO_ENVIRONMENT_GET_VARIABLE
            {
                struct retro_variable* var = (struct retro_variable*)data;
        if (var && var->key) {
            std::string k(var->key);
            if (k == "melonds_boot_mode") { var->value = bootIntoBiosMenu ? "native" : "direct"; return true; }
            if (k == "melonds_sysfile_mode") { var->value = "native"; return true; }
            if (k == "melonds_render_mode") { var->value = "software"; return true; }
            if (k == "citra_use_gles") { var->value = "enabled"; return true; }
            if (k == "citra_cpu_jit" || k == "citra_use_hw_shaders" || k == "citra_use_shader_jit" || k == "citra_is_new_3ds" || k == "citra_use_virtual_sd" || k == "citra_skip_slow_draw") { var->value = "enabled"; return true; }
            if (k == "citra_use_acc_mul") { var->value = "disabled"; return true; }
            if (k == "melonds_jit_enable" || k == "melonds_jit_fastmem" || k == "melonds_jit_branch_optimisations" || k == "melonds_jit_literal_optimisations") { var->value = "enabled"; return true; }
            if (k == "melonds_net_mode") { var->value = "slirp"; return true; }
            if (k == "melonds_console_mode") {
                var->value = useDsiMode ? "dsi" : "ds";
                return true;
            }
            if (k == "melonds_boot_directly") {
                var->value = bootIntoBiosMenu ? "disabled" : "enabled";
                return true;
            }
            if (k == "mgba_use_bios") { var->value = "ON"; return true; }
            if (k == "mgba_skip_bios") { var->value = "ON"; return true; }
            if (k == "melonds_firmware_nds_path") {
                if (fs::exists("/data/data/com.termux/files/home/PrettaDS/system/firmware.bin")) {
                    var->value = "firmware.bin";
                    return true;
                }
            }
            if (k == "melonds_firmware_dsi_path") {
                if (fs::exists("/data/data/com.termux/files/home/PrettaDS/system/dsi_firmware.bin")) {
                    var->value = "dsi_firmware.bin";
                    return true;
                }
            }
            if (k == "melonds_dsi_nand_path") {
                static std::string nandFullPath = "/data/data/com.termux/files/home/PrettaDS/system/dsi_nand.bin";
                if (fs::exists(nandFullPath)) { var->value = "dsi_nand.bin"; return true; }
            }
            if (k == "mgba_interframe_blending") { var->value = "smart"; return true; }
            if (k == "mgba_audio_low_pass_filter") { var->value = "enabled"; return true; }
        }
                if (std::string(var->key) == "melonds_console_mode") { var->value = useDsiMode ? "dsi" : "ds"; return true; }
                
                if (std::string(var->key) == "melonds_use_hle_bios") { var->value = "disabled"; return true; }
                else if (std::string(var->key) == "mgba_use_bios") var->value = "ON";
                else return false;
                return true;
            }
            case 31: // RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY
                *(const char**)data = saveDir.c_str();
                return true;
            default:
                return false;
        }
    }

    static void VideoRefreshCallback(const void* data, unsigned width, unsigned height, size_t pitch) {
        if (!data || width == 0 || height == 0) return;
        texW = width; texH = height;
        frameBuffer.resize(width * height);

        const uint8_t* src = (const uint8_t*)data;
        for (unsigned y = 0; y < height; ++y) {
            const uint8_t* srcRow = src + (y * pitch);
            uint32_t* dstRow = frameBuffer.data() + (y * width);
            if (pixelFormat == 2) { // RGB565 to XRGB8888
                const uint16_t* src16 = (const uint16_t*)srcRow;
                for (unsigned x = 0; x < width; ++x) {
                    uint16_t p = src16[x];
                    uint8_t r = ((p >> 11) & 0x1F) << 3;
                    uint8_t g = ((p >> 5) & 0x3F) << 2;
                    uint8_t b = (p & 0x1F) << 3;
                    dstRow[x] = (0xFF << 24) | (r << 16) | (g << 8) | b;
                }
            } else {
                const uint32_t* src32 = (const uint32_t*)srcRow;
            for (unsigned x = 0; x < width; ++x) dstRow[x] = src32[x] | 0xFF000000u;
            }
        }

        if (videoTex == 0) {
            glGenTextures(1, &videoTex);
            glBindTexture(GL_TEXTURE_2D, videoTex);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        } else {
            glBindTexture(GL_TEXTURE_2D, videoTex);
        }
        glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, width, height, 0, GL_BGRA, GL_UNSIGNED_BYTE, frameBuffer.data());
    }

    static void AudioSampleCallback(int16_t left, int16_t right) {}
    static void InputPollCallback(void) {}
    static int16_t InputStateCallback(unsigned port, unsigned device, unsigned index, unsigned id) { return 0; }

    static size_t AudioSampleBatchCallback(const int16_t* data, size_t frames) {
        if (!data || frames == 0 || frames >= 65536) return 0;
        
        static bool audioInitAttempted = false;
        if (!audioInitAttempted) {
            audioInitAttempted = true;
            if (!(SDL_WasInit(SDL_INIT_AUDIO) & SDL_INIT_AUDIO)) {
                SDL_InitSubSystem(SDL_INIT_AUDIO);
            }
            SDL_AudioSpec want;
            SDL_zero(want);
            want.freq = (int)audioSampleRate;
            want.format = AUDIO_S16SYS;
            want.channels = 2;
            audioDev = SDL_OpenAudioDevice(nullptr, 0, &want, nullptr, 0);
            if (audioDev) SDL_PauseAudioDevice(audioDev, 0);
        }

        if (audioDev && SDL_GetQueuedAudioSize(audioDev) < 8192) {
            std::vector<int16_t> buf(frames * 2);
            for (size_t i = 0; i < frames * 2; ++i) {
                buf[i] = static_cast<int16_t>(data[i] * 0.7f);
            }
            SDL_QueueAudio(audioDev, buf.data(), buf.size() * sizeof(int16_t));
        }
        return frames;
    }

    bool ValidateBios(const std::string& sysDir) {
        fs::create_directories(sysDir);
        bool allPresent = true;
        for (auto const& [name, size] : config.requiredBios) {
            fs::path p = fs::path(sysDir) / name;
            if (!(fs::exists(p) && fs::file_size(p) == size)) {
                allPresent = false;
            }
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
        if (!handle) {
            std::cerr << "Failed to load core: " << DynErr() << std::endl;
            return false;
        }

        void* syms[] = { (void**)&retro_init, (void**)&retro_load_game, (void**)&retro_load_game_special, (void**)&retro_run, (void**)&retro_get_memory_data, (void**)&retro_get_memory_size, (void**)&retro_unload_game, (void**)&retro_deinit, (void**)&retro_set_environment, (void**)&retro_set_video_refresh, (void**)&retro_set_audio_sample, (void**)&retro_set_audio_sample_batch, (void**)&retro_set_input_poll, (void**)&retro_set_input_state, (void**)&retro_get_system_av_info };
        const char* names[] = { "retro_init", "retro_load_game", "retro_load_game_special", "retro_run", "retro_get_memory_data", "retro_get_memory_size", "retro_unload_game", "retro_deinit", "retro_set_environment", "retro_set_video_refresh", "retro_set_audio_sample", "retro_set_audio_sample_batch", "retro_set_input_poll", "retro_set_input_state", "retro_get_system_av_info" };
        for(int i=0; i<15; ++i) *(void**)syms[i] = DynSym(handle, names[i]);

        if (!retro_init || !retro_load_game || !retro_run) return false;
        
        if (retro_set_environment) retro_set_environment(EnvironmentCallback);
        if (retro_set_video_refresh) retro_set_video_refresh(VideoRefreshCallback);
        if (retro_set_audio_sample) retro_set_audio_sample(AudioSampleCallback);
        if (retro_set_audio_sample_batch) retro_set_audio_sample_batch(AudioSampleBatchCallback);
        if (retro_set_input_poll) retro_set_input_poll(InputPollCallback);
        if (retro_set_input_state) retro_set_input_state(InputStateCallback);
        
        if (!romPath.empty()) {
            std::string extLow = fs::path(romPath).extension().string();
            for (auto& ch : extLow) ch = std::tolower(static_cast<unsigned char>(ch));
            if (extLow == ".dsi") {
                useDsiMode = true;
            } else if (extLow == ".nds") {
                std::ifstream hdr(romPath, std::ios::binary);
                uint8_t unitcode = 0;
                if (hdr.is_open() && hdr.seekg(0x12, std::ios::beg) && hdr.read(reinterpret_cast<char*>(&unitcode), 1)) {
                    if (unitcode == 0x02 || unitcode == 0x03) useDsiMode = true;
                }
            }
        }
        retro_init();
        if (!romPath.empty()) {
            std::string ext = fs::path(romPath).extension().string();
            uintmax_t fileSize = fs::exists(romPath) ? fs::file_size(romPath) : 0;
            bool is3ds = (ext == ".3ds" || ext == ".cci");
            bool tooLarge = (fileSize > 512 * 1024 * 1024);

            if (is3ds || tooLarge) {
                retro_game_info info = { romPath.c_str(), nullptr, 0, nullptr };
                if (!retro_load_game(&info)) return false;
            } else {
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
        }

        if (retro_get_system_av_info) {
            retro_system_av_info av;
            retro_get_system_av_info(&av);
            audioSampleRate = (av.timing.sample_rate > 8000.0) ? av.timing.sample_rate : 32768.0;
        }

        gameRunning = true;
        return true;
    }

    bool LoadGameSpecial(const std::string& dsRom, const std::string& gbaRom) {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        Unload();

        currentDsRomPath = dsRom;
        slot2GbaPath = gbaRom;
        slot2SavPath = gbaRom.empty() ? "" : (saveDir + "/" + fs::path(gbaRom).stem().string() + ".sav");
        useDsiMode = false;

        std::string err;
        std::vector<std::string> candidates = {
            coresDir + "/libmelondsds_libretro_android.so",
            coresDir + "/melondsds_libretro_android.so",
            "/data/data/com.termux/files/home/PrettaDS/cores/melonds_src/build_termux/src/libretro/melondsds_libretro_android.so",
            "/data/data/com.termux/files/home/PrettaDS/cores/libmelondsds_libretro_android.so",
            "/data/data/com.termux/files/home/PrettaDS/cores/melondsds_libretro_android.so"
        };
        std::string corePath;
        for (const auto& c : candidates) {
            if (fs::exists(c)) { corePath = c; break; }
        }
        if (corePath.empty()) {
            std::cerr << "[PrettaDS] Core melonDS DS no encontrado en " << coresDir << std::endl;
            return false;
        }

        if (gbaRom.empty()) {
            return LoadCoreAndRom(corePath, dsRom, err);
        }

        if (!LoadCoreAndRom(corePath, "", err)) {
            std::cerr << "[PrettaDS] LoadCoreAndRom err: " << err << std::endl;
            return false;
        }

        bootIntoBiosMenu = dsRom.empty();
        if (retro_load_game_special) {
            romBuffer.clear();
            gbaRomBuffer.clear();

            if (!dsRom.empty()) {
                std::ifstream file(dsRom, std::ios::binary | std::ios::ate);
                if (file.is_open()) {
                    std::streamsize size = file.tellg();
                    if (size > 0) {
                        romBuffer.resize(size);
                        file.seekg(0, std::ios::beg);
                        file.read(reinterpret_cast<char*>(romBuffer.data()), size);
                    }
                }
            }

            std::ifstream gfile(gbaRom, std::ios::binary | std::ios::ate);
            if (gfile.is_open()) {
                std::streamsize gsize = gfile.tellg();
                if (gsize > 0) {
                    gbaRomBuffer.resize(gsize);
                    gfile.seekg(0, std::ios::beg);
                    gfile.read(reinterpret_cast<char*>(gbaRomBuffer.data()), gsize);
                }
            }

            retro_game_info info[2] = {
                { dsRom.empty() ? nullptr : dsRom.c_str(), romBuffer.empty() ? nullptr : romBuffer.data(), romBuffer.size(), nullptr },
                { gbaRom.c_str(), gbaRomBuffer.empty() ? nullptr : gbaRomBuffer.data(), gbaRomBuffer.size(), nullptr }
            };
            bool ok = retro_load_game_special(2, info, 2);
            if (ok) {
                gameRunning = true;
            } else {
                Unload();
            }
            return ok;
        }
        return false;
    }

    bool BootBiosMenu(bool dsiMode) {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        Unload();
        currentDsRomPath.clear();
        useDsiMode = dsiMode;
        bootIntoBiosMenu = true;

        std::string err;
        std::vector<std::string> candidates = {
            coresDir + "/libmelondsds_libretro_android.so",
            coresDir + "/melondsds_libretro_android.so",
            "/data/data/com.termux/files/home/PrettaDS/cores/melonds_src/build_termux/src/libretro/melondsds_libretro_android.so",
            "/data/data/com.termux/files/home/PrettaDS/cores/libmelondsds_libretro_android.so"
        };
        std::string corePath;
        for (const auto& c : candidates) {
            if (fs::exists(c)) { corePath = c; break; }
        }
        if (corePath.empty()) return false;

        if (!LoadCoreAndRom(corePath, "", err)) return false;
        bool ok = retro_load_game ? retro_load_game(nullptr) : false;
        if (ok) {
            gameRunning = true;
        } else {
            Unload();
        }
        return ok;
    }

    bool BootGbaBios() {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        Unload();
        useDsiMode = false;
        bootIntoBiosMenu = false;
        currentDsRomPath.clear();

        std::string err;
        std::vector<std::string> candidates = {
            coresDir + "/libmgba_libretro_android.so",
            coresDir + "/mgba_libretro_android.so",
            "/data/data/com.termux/files/home/PrettaDS/cores/libmgba_libretro_android.so",
            "/data/data/com.termux/files/home/PrettaDS/cores/mgba_libretro_android.so"
        };
        std::string corePath;
        for (const auto& c : candidates) {
            if (fs::exists(c)) { corePath = c; break; }
        }
        if (corePath.empty()) return false;

        std::string dummyGba = "/data/data/com.termux/files/usr/tmp/prettads_bios.gba";
        {
            std::vector<uint8_t> hdr(0xC0, 0);
            for (const char* rdir : { "/sdcard/GBA Games", "/data/data/com.termux/files/home/PrettaDS/roms" }) {
                if (!fs::exists(rdir)) continue;
                for (const auto& e : fs::directory_iterator(rdir)) {
                    if (e.path().extension() == ".gba") {
                        std::ifstream rf(e.path(), std::ios::binary);
                        if (rf.is_open()) { rf.read(reinterpret_cast<char*>(hdr.data()), 0xC0); break; }
                    }
                }
                if (hdr[0xB2] == 0x96) break;
            }
            // Instruccion ARM de salto infinito al inicio
            hdr[0] = 0xFE; hdr[1] = 0xFF; hdr[2] = 0xFF; hdr[3] = 0xEA;
            // Titulo y codigo de cartucho Homebrew
            const char* title = "PRETTADSBIOS";
            for (int i = 0; i < 12; ++i) hdr[0xA0 + i] = title[i];
            hdr[0xB2] = 0x96; // Valor fijo requerido en cabecera GBA
            // Calculo de checksum de cabecera (bytes 0xA0 a 0xBC)
            uint8_t chk = 0;
            for (int i = 0xA0; i <= 0xBC; ++i) chk -= hdr[i];
            hdr[0xBD] = chk - 0x19;
            std::ofstream out(dummyGba, std::ios::binary);
            out.write(reinterpret_cast<const char*>(hdr.data()), hdr.size());
        }
        return LoadCoreAndRom(corePath, dummyGba, err);
    }

    bool Boot3dsHome(std::string& outErr) {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        Unload();
        useDsiMode = false;
        bootIntoBiosMenu = false;

        std::vector<std::string> titleIds = { "00008f02", "00009802", "00008202" }; // USA, EUR, JPN
        std::string homeApp;
        for (const auto& tid : titleIds) {
            fs::path dir = "/data/data/com.termux/files/home/PrettaDS/system/Citra/nand/0000000000000000/title/00040030/" + tid + "/content";
            if (fs::exists(dir)) {
                for (const auto& entry : fs::directory_iterator(dir)) {
                    if (entry.path().extension() == ".app") {
                        homeApp = entry.path().string();
                        break;
                    }
                }
            }
            if (!homeApp.empty()) break;
        }
        if (homeApp.empty()) {
            std::vector<std::string> fallbacks = {
                "/data/data/com.termux/files/home/PrettaDS/system/Citra/boot.3dsx",
                "/sdcard/3ds-hbmenu-v2.4.4/boot.3dsx"
            };
            for (const auto& fb : fallbacks) {
                if (fs::exists(fb)) { homeApp = fb; break; }
            }
        }
        if (homeApp.empty()) {
            outErr = "Falta NAND HOME 3DS en ~/PrettaDS/system/Citra/nand/0000000000000000/title/00040030/";
            return false;
        }

        std::vector<std::string> candidates = {
            coresDir + "/libcitra_libretro.so",
            coresDir + "/citra_libretro.so",
            coresDir + "/libazahar_libretro.so",
            "/data/data/com.termux/files/home/PrettaDS/cores/libcitra_libretro.so",
            "/data/data/com.termux/files/home/PrettaDS/cores/libazahar_libretro.so"
#ifdef __ANDROID__
            , coresDir + "/libcitra_libretro_android.so",
            coresDir + "/libazahar_libretro_android.so"
#endif
        };
        std::string corePath;
        for (const auto& c : candidates) {
            if (fs::exists(c)) { corePath = c; break; }
        }
        if (corePath.empty()) {
            outErr = "3DS requiere APK Android o nucleo Linux/Termux (libazahar_libretro.so)";
            return false;
        }
        currentDsRomPath = homeApp;
        return LoadCoreAndRom(corePath, homeApp, outErr);
    }

    bool LaunchGbaNative(const std::string& gbaRom) {
        if (gbaRom.empty() || !fs::exists(gbaRom)) return false;
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        Unload();
        useDsiMode = false;
        bootIntoBiosMenu = false;
        currentDsRomPath = gbaRom;

        std::string err;
        std::vector<std::string> candidates = {
            coresDir + "/libmgba_libretro_android.so",
            coresDir + "/mgba_libretro_android.so",
            "/data/data/com.termux/files/home/PrettaDS/cores/libmgba_libretro_android.so",
            "/data/data/com.termux/files/home/PrettaDS/cores/mgba_libretro_android.so"
        };
        std::string corePath;
        for (const auto& c : candidates) {
            if (fs::exists(c)) { corePath = c; break; }
        }
        if (corePath.empty()) return false;
        return LoadCoreAndRom(corePath, gbaRom, err);
    }

    bool HotSwapSlot2Gba(const std::string& newGbaRom) {
        if (gameRunning) SaveSRAM();
        return LoadGameSpecial(currentDsRomPath, newGbaRom);
    }

    void Unload() {
        std::lock_guard<std::recursive_mutex> lock(coreMtx);
        if (gameRunning && retro_unload_game) retro_unload_game();
        if (loaded && retro_deinit) retro_deinit();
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
