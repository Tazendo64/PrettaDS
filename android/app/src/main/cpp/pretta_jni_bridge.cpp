#include <jni.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/log.h>
#include <dlfcn.h>
#include <cstring>
#include <cstdint>
#include <vector>
#include <string>
#include <mutex>
#include <cstdio>

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "PrettaCore", __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "PrettaCore", __VA_ARGS__)

struct retro_game_info {
    const char* path;
    const void* data;
    size_t size;
    const char* meta;
};

struct retro_variable {
    const char* key;
    const char* value;
};

static void* g_coreHandle = nullptr;
static ANativeWindow* g_window = nullptr;
static std::mutex g_mtx;
static uint16_t g_joypadMask = 0;
static int16_t g_touchX = 0, g_touchY = 0;
static bool g_touchPressed = false;
static unsigned g_pixelFormat = 2; // 0=0RGB1555, 1=XRGB8888, 2=RGB565
static std::string g_sysDir;
static std::string g_saveDir;
static std::string g_lastError;
static bool g_gameLoaded = false;
static bool g_hasCustomDsBios = false;

static void (*p_retro_init)(void) = nullptr;
static void (*p_retro_deinit)(void) = nullptr;
static void (*p_retro_set_environment)(bool (*)(unsigned, void*)) = nullptr;
static void (*p_retro_set_video_refresh)(void (*)(const void*, unsigned, unsigned, size_t)) = nullptr;
static void (*p_retro_set_audio_sample)(void (*)(int16_t, int16_t)) = nullptr;
static void (*p_retro_set_audio_sample_batch)(void (*)(const int16_t*, size_t)) = nullptr;
static void (*p_retro_set_input_poll)(void (*)(void)) = nullptr;
static void (*p_retro_set_input_state)(int16_t (*)(unsigned, unsigned, unsigned, unsigned)) = nullptr;
static bool (*p_retro_load_game)(const struct retro_game_info*) = nullptr;
static void (*p_retro_unload_game)(void) = nullptr;
static void (*p_retro_run)(void) = nullptr;

static bool file_exists(const std::string& p) {
    FILE* f = fopen(p.c_str(), "rb");
    if (f) { fclose(f); return true; }
    return false;
}

static bool cb_environment(unsigned cmd, void* data) {
    switch (cmd) {
        case 10: // RETRO_ENVIRONMENT_SET_PIXEL_FORMAT
            if (data) g_pixelFormat = *(unsigned*)data;
            return true;
        case 9:  // RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY
            if (data) *(const char**)data = g_sysDir.c_str();
            return true;
        case 31: // RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY
            if (data) *(const char**)data = g_saveDir.c_str();
            return true;
        case 3:  // RETRO_ENVIRONMENT_GET_CAN_DUPE
            if (data) *(bool*)data = true;
            return true;
        case 15: { // RETRO_ENVIRONMENT_GET_VARIABLE (Clave para melonDS / Citra / mGBA)
            if (!data) return false;
            auto* var = (retro_variable*)data;
            if (!var->key) return false;
            std::string k(var->key);
            if (k == "melonds_use_fw_settings" || k == "melonds_boot_directly") {
                var->value = g_hasCustomDsBios ? "enabled" : "enabled";
                return true;
            }
            if (k == "melonds_console_mode") {
                var->value = "DS";
                return true;
            }
            if (k == "melonds_jit_enable") {
                var->value = "enabled";
                return true;
            }
            if (k == "melonds_threaded_renderer") {
                var->value = "enabled";
                return true;
            }
            if (k == "melonds_touch_mode") {
                var->value = "Touch";
                return true;
            }
            if (k == "citra_use_hw_renderer") {
                var->value = "disabled";
                return true;
            }
            if (k == "citra_use_cpu_jit" || k == "citra_use_virtual_sd" || k == "citra_is_new_3ds" || k == "citra_use_linear_filter") {
                var->value = "enabled";
                return true;
            }
            if (k == "citra_region_value") {
                var->value = "Auto";
                return true;
            }
            if (k == "citra_resolution_factor") {
                var->value = "2x";
                return true;
            }
            return false;
        }
        case 16: { // RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE
            if (data) *(bool*)data = false;
            return true;
        }
        default:
            return false;
    }
}

static void cb_video_refresh(const void* data, unsigned width, unsigned height, size_t pitch) {
    if (!data || !g_window || width == 0 || height == 0) return;
    std::lock_guard<std::mutex> lk(g_mtx);
    if (!g_window) return;

    ANativeWindow_setBuffersGeometry(g_window, (int32_t)width, (int32_t)height, WINDOW_FORMAT_RGBA_8888);
    ANativeWindow_Buffer buf;
    if (ANativeWindow_lock(g_window, &buf, nullptr) != 0) return;

    uint32_t* dst = (uint32_t*)buf.bits;
    for (unsigned y = 0; y < height && y < (unsigned)buf.height; ++y) {
        uint32_t* rowDst = dst + y * buf.stride;
        if (g_pixelFormat == 1) { // XRGB8888 -> RGBA8888
            const uint32_t* rowSrc = (const uint32_t*)((const uint8_t*)data + y * pitch);
            for (unsigned x = 0; x < width && x < (unsigned)buf.width; ++x) {
                uint32_t c = rowSrc[x];
                uint8_t r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                rowDst[x] = 0xFF000000u | ((uint32_t)b << 16) | ((uint32_t)g << 8) | r;
            }
        } else if (g_pixelFormat == 2) { // RGB565 -> RGBA8888
            const uint16_t* rowSrc = (const uint16_t*)((const uint8_t*)data + y * pitch);
            for (unsigned x = 0; x < width && x < (unsigned)buf.width; ++x) {
                uint16_t c = rowSrc[x];
                uint8_t r = ((c >> 11) & 0x1F) * 255 / 31;
                uint8_t g = ((c >> 5) & 0x3F) * 255 / 63;
                uint8_t b = (c & 0x1F) * 255 / 31;
                rowDst[x] = 0xFF000000u | ((uint32_t)b << 16) | ((uint32_t)g << 8) | r;
            }
        } else { // 0RGB1555 -> RGBA8888
            const uint16_t* rowSrc = (const uint16_t*)((const uint8_t*)data + y * pitch);
            for (unsigned x = 0; x < width && x < (unsigned)buf.width; ++x) {
                uint16_t c = rowSrc[x];
                uint8_t r = ((c >> 10) & 0x1F) * 255 / 31;
                uint8_t g = ((c >> 5) & 0x1F) * 255 / 31;
                uint8_t b = (c & 0x1F) * 255 / 31;
                rowDst[x] = 0xFF000000u | ((uint32_t)b << 16) | ((uint32_t)g << 8) | r;
            }
        }
    }
    ANativeWindow_unlockAndPost(g_window);
}

static void cb_audio_sample(int16_t, int16_t) {}
static size_t cb_audio_batch(const int16_t*, size_t frames) { return frames; }
static void cb_input_poll(void) {}

static int16_t cb_input_state(unsigned port, unsigned device, unsigned, unsigned id) {
    if (port != 0) return 0;
    if (device == 1) {
        if (id == 256) return (int16_t)g_joypadMask;
        return (g_joypadMask & (1u << id)) ? 1 : 0;
    }
    if (device == 6) {
        if (id == 0) return g_touchX;
        if (id == 1) return g_touchY;
        if (id == 2) return g_touchPressed ? 1 : 0;
    }
    return 0;
}

extern "C" {

JNIEXPORT jstring JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeGetLastError(JNIEnv* env, jobject) {
    return env->NewStringUTF(g_lastError.c_str());
}

JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetSurface(JNIEnv* env, jobject, jobject surface) {
    std::lock_guard<std::mutex> lk(g_mtx);
    if (g_window) { ANativeWindow_release(g_window); g_window = nullptr; }
    if (surface) g_window = ANativeWindow_fromSurface(env, surface);
}

JNIEXPORT jboolean JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeLoadGame(
        JNIEnv* env, jobject, jstring jCorePath, jstring jRomPath, jstring jSysDir, jstring jSaveDir) {
    const char* corePath = env->GetStringUTFChars(jCorePath, nullptr);
    const char* romPath = env->GetStringUTFChars(jRomPath, nullptr);
    const char* sysDir = env->GetStringUTFChars(jSysDir, nullptr);
    const char* saveDir = env->GetStringUTFChars(jSaveDir, nullptr);

    g_sysDir = sysDir;
    g_saveDir = saveDir;
    g_gameLoaded = false;
    g_lastError.clear();

    g_hasCustomDsBios = file_exists(g_sysDir + "/bios7.bin") &&
                        file_exists(g_sysDir + "/bios9.bin") &&
                        file_exists(g_sysDir + "/firmware.bin");

    if (g_coreHandle) {
        if (p_retro_unload_game) p_retro_unload_game();
        if (p_retro_deinit) p_retro_deinit();
        dlclose(g_coreHandle);
        g_coreHandle = nullptr;
    }

    g_coreHandle = dlopen(corePath, RTLD_LAZY);
    bool ok = false;
    if (!g_coreHandle) {
        const char* err = dlerror();
        g_lastError = err ? err : "No se pudo abrir el núcleo .so";
        LOGE("dlopen failed: %s", g_lastError.c_str());
    } else {
        p_retro_init = (void(*)())dlsym(g_coreHandle, "retro_init");
        p_retro_deinit = (void(*)())dlsym(g_coreHandle, "retro_deinit");
        p_retro_set_environment = (void(*)(bool(*)(unsigned,void*)))dlsym(g_coreHandle, "retro_set_environment");
        p_retro_set_video_refresh = (void(*)(void(*)(const void*,unsigned,unsigned,size_t)))dlsym(g_coreHandle, "retro_set_video_refresh");
        p_retro_set_audio_sample = (void(*)(void(*)(int16_t,int16_t)))dlsym(g_coreHandle, "retro_set_audio_sample");
        p_retro_set_audio_sample_batch = (void(*)(void(*)(const int16_t*,size_t)))dlsym(g_coreHandle, "retro_set_audio_sample_batch");
        p_retro_set_input_poll = (void(*)(void(*)()))dlsym(g_coreHandle, "retro_set_input_poll");
        p_retro_set_input_state = (void(*)(int16_t(*)(unsigned,unsigned,unsigned,unsigned)))dlsym(g_coreHandle, "retro_set_input_state");
        p_retro_load_game = (bool(*)(const struct retro_game_info*))dlsym(g_coreHandle, "retro_load_game");
        p_retro_unload_game = (void(*)())dlsym(g_coreHandle, "retro_unload_game");
        p_retro_run = (void(*)())dlsym(g_coreHandle, "retro_run");

        if (p_retro_init && p_retro_load_game && p_retro_run) {
            p_retro_set_environment(cb_environment);
            p_retro_set_video_refresh(cb_video_refresh);
            p_retro_set_audio_sample(cb_audio_sample);
            p_retro_set_audio_sample_batch(cb_audio_batch);
            p_retro_set_input_poll(cb_input_poll);
            p_retro_set_input_state(cb_input_state);
            p_retro_init();

            retro_game_info info{};
            info.path = romPath;
            ok = p_retro_load_game(&info);
            g_gameLoaded = ok;
            if (!ok) g_lastError = "El núcleo rechazó la ROM (verifica formato o BIOS/AES Keys)";
            LOGI("PrettaCore load (%s) -> %d", romPath, ok ? 1 : 0);
        } else {
            g_lastError = "Símbolos Libretro incompletos en el núcleo";
        }
    }

    env->ReleaseStringUTFChars(jCorePath, corePath);
    env->ReleaseStringUTFChars(jRomPath, romPath);
    env->ReleaseStringUTFChars(jSysDir, sysDir);
    env->ReleaseStringUTFChars(jSaveDir, saveDir);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeStepFrame(JNIEnv*, jobject) {
    if (g_gameLoaded && p_retro_run) p_retro_run();
}

JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetButton(JNIEnv*, jobject, jint retroId, jboolean pressed) {
    if (pressed) g_joypadMask |= (1u << retroId);
    else g_joypadMask &= ~(1u << retroId);
}

JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetTouch(JNIEnv*, jobject, jint x, jint y, jboolean pressed) {
    g_touchX = (int16_t)x;
    g_touchY = (int16_t)y;
    g_touchPressed = pressed;
}

JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeUnload(JNIEnv*, jobject) {
    g_gameLoaded = false;
    if (g_coreHandle) {
        if (p_retro_unload_game) p_retro_unload_game();
        if (p_retro_deinit) p_retro_deinit();
        dlclose(g_coreHandle);
        g_coreHandle = nullptr;
    }
}
}
