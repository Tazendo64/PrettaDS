#include <jni.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <SLES/OpenSLES.h>
#include <SLES/OpenSLES_Android.h>
#include <dlfcn.h>
#include <cstring>
#include <cstdint>
#include <vector>
#include <string>
#include <mutex>
#include <cstdio>

struct retro_game_info { const char* path; const void* data; size_t size; const char* meta; };
struct retro_variable { const char* key; const char* value; };
struct retro_system_av_info {
    struct { unsigned base_width, base_height, max_width, max_height; float aspect_ratio; } geometry;
    struct { double fps; double sample_rate; } timing;
};

static void* g_coreHandle = nullptr;
static ANativeWindow* g_window = nullptr;
static std::mutex g_mtx;
static uint16_t g_joypadMask = 0;
static int16_t g_touchX = 0, g_touchY = 0;
static bool g_touchPressed = false;
static bool g_lidClosed = false;
static bool g_micBlow = false;
static int g_solarLevel = 5;
static int16_t g_analogX = 0, g_analogY = 0;
static unsigned g_pixelFormat = 2;
static double g_sampleRate = 44100.0;
static std::string g_sysDir, g_saveDir, g_lastError, g_gbaSlotPath, g_dnsPrimary = "95.217.77.181";
static std::string g_screenLayout = "Left/Right";
static bool g_gameLoaded = false;
static bool g_builtinFallback = false;
static uint32_t g_frameCounter = 0;

// OpenSL ES Audio nativo de baja latencia
static SLObjectItf slEngineObj = nullptr;
static SLEngineItf slEngine = nullptr;
static SLObjectItf slOutMix = nullptr;
static SLObjectItf slPlayerObj = nullptr;
static SLPlayItf slPlay = nullptr;
static SLAndroidSimpleBufferQueueItf slBufQ = nullptr;
static int16_t slBufs[2][2048];
static int slCurBuf = 0;
static std::mutex slMtx;
static std::vector<int16_t> slRing;
static bool slMuted = false;

static void slCallback(SLAndroidSimpleBufferQueueItf bq, void*) {
    std::lock_guard<std::mutex> lk(slMtx);
    int16_t* dst = slBufs[slCurBuf];
    slCurBuf ^= 1;
    memset(dst, 0, sizeof(slBufs[0]));
    if (!slMuted && !slRing.empty()) {
        size_t n = slRing.size() < 2048 ? slRing.size() : 2048;
        memcpy(dst, slRing.data(), n * sizeof(int16_t));
        slRing.erase(slRing.begin(), slRing.begin() + n);
    }
    (*bq)->Enqueue(bq, dst, sizeof(slBufs[0]));
}

static void initOpenSL(int rate) {
    if (slPlayerObj) return;
    if (slCreateEngine(&slEngineObj, 0, nullptr, 0, nullptr, nullptr) != SL_RESULT_SUCCESS) return;
    (*slEngineObj)->Realize(slEngineObj, SL_BOOLEAN_FALSE);
    (*slEngineObj)->GetInterface(slEngineObj, SL_IID_ENGINE, &slEngine);
    (*slEngine)->CreateOutputMix(slEngine, &slOutMix, 0, nullptr, nullptr);
    (*slOutMix)->Realize(slOutMix, SL_BOOLEAN_FALSE);

    SLDataLocator_AndroidSimpleBufferQueue locQ = {SL_DATALOCATOR_ANDROIDSIMPLEBUFFERQUEUE, 2};
    SLDataFormat_PCM fmt = {
        SL_DATAFORMAT_PCM, 2, (SLuint32)(rate * 1000),
        SL_PCMSAMPLEFORMAT_FIXED_16, SL_PCMSAMPLEFORMAT_FIXED_16,
        SL_SPEAKER_FRONT_LEFT | SL_SPEAKER_FRONT_RIGHT, SL_BYTEORDER_LITTLEENDIAN
    };
    SLDataSource src = {&locQ, &fmt};
    SLDataLocator_OutputMix locOut = {SL_DATALOCATOR_OUTPUTMIX, slOutMix};
    SLDataSink snk = {&locOut, nullptr};
    const SLInterfaceID ids[1] = {SL_IID_BUFFERQUEUE};
    const SLboolean req[1] = {SL_BOOLEAN_TRUE};

    if ((*slEngine)->CreateAudioPlayer(slEngine, &slPlayerObj, &src, &snk, 1, ids, req) == SL_RESULT_SUCCESS) {
        (*slPlayerObj)->Realize(slPlayerObj, SL_BOOLEAN_FALSE);
        (*slPlayerObj)->GetInterface(slPlayerObj, SL_IID_PLAY, &slPlay);
        (*slPlayerObj)->GetInterface(slPlayerObj, SL_IID_BUFFERQUEUE, &slBufQ);
        (*slBufQ)->RegisterCallback(slBufQ, slCallback, nullptr);
        memset(slBufs, 0, sizeof(slBufs));
        (*slBufQ)->Enqueue(slBufQ, slBufs[0], sizeof(slBufs[0]));
        (*slPlay)->SetPlayState(slPlay, SL_PLAYSTATE_PLAYING);
    }
}

static void(*p_retro_init)(void) = nullptr;
static void(*p_retro_deinit)(void) = nullptr;
static void(*p_retro_set_environment)(bool(*)(unsigned, void*)) = nullptr;
static void(*p_retro_set_video_refresh)(void(*)(const void*, unsigned, unsigned, size_t)) = nullptr;
static void(*p_retro_set_audio_sample)(void(*)(int16_t, int16_t)) = nullptr;
static void(*p_retro_set_audio_sample_batch)(size_t(*)(const int16_t*, size_t)) = nullptr;
static void(*p_retro_set_input_poll)(void(*)(void)) = nullptr;
static void(*p_retro_set_input_state)(int16_t(*)(unsigned, unsigned, unsigned, unsigned)) = nullptr;
static bool(*p_retro_load_game)(const struct retro_game_info*) = nullptr;
static bool(*p_retro_load_game_special)(unsigned, const struct retro_game_info*, size_t) = nullptr;
static void(*p_retro_unload_game)(void) = nullptr;
static void(*p_retro_run)(void) = nullptr;
static void(*p_retro_get_system_av_info)(struct retro_system_av_info*) = nullptr;
static size_t(*p_retro_serialize_size)(void) = nullptr;
static bool(*p_retro_serialize)(void*, size_t) = nullptr;
static bool(*p_retro_unserialize)(const void*, size_t) = nullptr;
static void(*p_retro_cheat_reset)(void) = nullptr;
static void(*p_retro_cheat_set)(unsigned, bool, const char*) = nullptr;

static bool cb_environment(unsigned cmd, void* data) {
    switch (cmd) {
        case 10: if (data) g_pixelFormat = *(unsigned*)data; return true;
        case 9:  if (data) *(const char**)data = g_sysDir.c_str(); return true;
        case 31: if (data) *(const char**)data = g_saveDir.c_str(); return true;
        case 3:  if (data) *(bool*)data = true; return true;
        case 15: {
            if (!data) return false;
            auto* var = (retro_variable*)data;
            if (!var->key) return false;
            std::string k(var->key);
            if (k == "melonds_use_fw_settings" || k == "melonds_boot_directly" ||
                k == "melonds_jit_enable" || k == "melonds_threaded_renderer" ||
                k == "melonds_jit_branch_optimisations" || k == "melonds_jit_literal_optimisations" ||
                k == "melonds_jit_fast_memory" || k == "citra_use_cpu_jit" ||
                k == "citra_use_virtual_sd" || k == "citra_is_new_3ds" || k == "citra_use_linear_filter") {
                var->value = "enabled"; return true;
            }
            if (k == "melonds_console_mode") { var->value = "DS"; return true; }
            if (k == "melonds_screen_layout") { var->value = g_screenLayout.c_str(); return true; }
            if (k == "melonds_jit_block_size") { var->value = "32"; return true; }
            if (k == "melonds_touch_mode") { var->value = "Touch"; return true; }
            if (k == "melonds_mic_input") { var->value = g_micBlow ? "Blow noise" : "Microphone"; return true; }
            if (k == "mgba_solar_sensor_level") { static char sb[8]; snprintf(sb, sizeof(sb), "%d", g_solarLevel); var->value = sb; return true; }
            if (k == "citra_use_hw_renderer") { var->value = "disabled"; return true; }
            if (k == "citra_region_value") { var->value = "Auto"; return true; }
            if (k == "citra_resolution_factor") { var->value = "2x"; return true; }
            return false;
        }
        case 16: if (data) *(bool*)data = false; return true;
        default: return false;
    }
}

static void render_builtin_frame() {
    std::lock_guard<std::mutex> lk(g_mtx);
    if (!g_window) return;
    const int W = 512, H = 192;
    ANativeWindow_setBuffersGeometry(g_window, W, H, WINDOW_FORMAT_RGBA_8888);
    ANativeWindow_Buffer buf;
    if (ANativeWindow_lock(g_window, &buf, nullptr) != 0) return;
    uint32_t* dst = (uint32_t*)buf.bits;
    g_frameCounter++;
    for (int y = 0; y < H && y < buf.height; ++y) {
        uint32_t* row = dst + y * buf.stride;
        for (int x = 0; x < W && x < buf.width; ++x) {
            uint8_t r = (x < 256) ? 24 : 30, g = 28, b = 38;
            if (x == 255 || x == 256 || x < 3 || x >= W - 3 || y < 3 || y >= H - 3) { r = 229; g = 154; b = 60; }
            row[x] = 0xFF000000u | ((uint32_t)b << 16) | ((uint32_t)g << 8) | r;
        }
    }
    ANativeWindow_unlockAndPost(g_window);
}

static void cb_video_refresh(const void* data, unsigned width, unsigned height, size_t pitch) {
    if (!data || !g_window || width == 0 || height == 0) return;
    std::lock_guard<std::mutex> lk(g_mtx);
    if (!g_window) return;

    ANativeWindow_setBuffersGeometry(g_window, (int32_t)width, (int32_t)height, WINDOW_FORMAT_RGBA_8888);
    ANativeWindow_Buffer buf;
    if (ANativeWindow_lock(g_window, &buf, nullptr) != 0) return;

    uint32_t* dst = (uint32_t*)buf.bits;
    unsigned maxW = width < (unsigned)buf.width ? width : (unsigned)buf.width;
    for (unsigned y = 0; y < height && y < (unsigned)buf.height; ++y) {
        uint32_t* rowDst = dst + y * buf.stride;
        if (g_pixelFormat == 1) {
            const uint32_t* rowSrc = (const uint32_t*)((const uint8_t*)data + y * pitch);
            for (unsigned x = 0; x < maxW; ++x) {
                uint32_t c = rowSrc[x];
                rowDst[x] = 0xFF000000u | (c & 0x0000FF00u) | ((c & 0x00FF0000u) >> 16) | ((c & 0x000000FFu) << 16);
            }
        } else if (g_pixelFormat == 2) {
            const uint16_t* rowSrc = (const uint16_t*)((const uint8_t*)data + y * pitch);
            for (unsigned x = 0; x < maxW; ++x) {
                uint16_t c = rowSrc[x];
                uint8_t r = ((c >> 11) & 0x1F) * 255 / 31;
                uint8_t g = ((c >> 5) & 0x3F) * 255 / 63;
                uint8_t b = (c & 0x1F) * 255 / 31;
                rowDst[x] = 0xFF000000u | ((uint32_t)b << 16) | ((uint32_t)g << 8) | r;
            }
        } else {
            const uint16_t* rowSrc = (const uint16_t*)((const uint8_t*)data + y * pitch);
            for (unsigned x = 0; x < maxW; ++x) {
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

static void cb_audio_sample(int16_t l, int16_t r) {
    std::lock_guard<std::mutex> lk(slMtx);
    if (slRing.size() < 16384) { slRing.push_back(l); slRing.push_back(r); }
}

static size_t cb_audio_batch(const int16_t* data, size_t frames) {
    if (!data || frames == 0) return 0;
    std::lock_guard<std::mutex> lk(slMtx);
    if (slRing.size() < 16384) slRing.insert(slRing.end(), data, data + frames * 2);
    return frames;
}

static void cb_input_poll(void) {}
static int16_t cb_input_state(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port != 0) return 0;
    if (device == 1) {
        if (id == 14) return g_lidClosed ? 1 : 0;
        if (id == 256) return (int16_t)(g_joypadMask | (g_lidClosed ? (1u << 14) : 0u));
        return (g_joypadMask & (1u << id)) ? 1 : 0;
    }
    if (device == 5 && index == 0) {
        if (id == 0) return g_analogX;
        if (id == 1) return g_analogY;
    }
    if (device == 6) {
        if (id == 0) return g_touchX;
        if (id == 1) return g_touchY;
        if (id == 2) return g_touchPressed ? 1 : 0;
    }
    return 0;
}

extern "C" {
JNIEXPORT jstring JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeGetLastError(JNIEnv* env, jobject) { return env->NewStringUTF(g_lastError.c_str()); }
JNIEXPORT jint JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeGetSampleRate(JNIEnv*, jobject) { return (jint)(g_sampleRate > 8000.0 ? g_sampleRate : 44100); }
JNIEXPORT jshortArray JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeDrainAudio(JNIEnv*, jobject) { return nullptr; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetMuted(JNIEnv*, jobject, jboolean muted) { slMuted = muted; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetScreenLayout(JNIEnv* env, jobject, jstring jL) {
    const char* p = env->GetStringUTFChars(jL, nullptr);
    if (p) g_screenLayout = p;
    env->ReleaseStringUTFChars(jL, p);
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

    g_sysDir = sysDir; g_saveDir = saveDir; g_gameLoaded = false; g_builtinFallback = false; g_lastError.clear();
    { std::lock_guard<std::mutex> lk(slMtx); slRing.clear(); }

    if (g_coreHandle) {
        if (p_retro_unload_game) p_retro_unload_game();
        if (p_retro_deinit) p_retro_deinit();
        dlclose(g_coreHandle); g_coreHandle = nullptr;
    }

    if (corePath && strlen(corePath) > 0) g_coreHandle = dlopen(corePath, RTLD_LAZY);
    bool ok = false;
    if (g_coreHandle) {
        p_retro_init = (void(*)())dlsym(g_coreHandle, "retro_init"); p_retro_deinit = (void(*)())dlsym(g_coreHandle, "retro_deinit");
        p_retro_set_environment = (void(*)(bool(*)(unsigned,void*)))dlsym(g_coreHandle, "retro_set_environment");
        p_retro_set_video_refresh = (void(*)(void(*)(const void*,unsigned,unsigned,size_t)))dlsym(g_coreHandle, "retro_set_video_refresh");
        p_retro_set_audio_sample = (void(*)(void(*)(int16_t,int16_t)))dlsym(g_coreHandle, "retro_set_audio_sample");
        p_retro_set_audio_sample_batch = (void(*)(size_t(*)(const int16_t*,size_t)))dlsym(g_coreHandle, "retro_set_audio_sample_batch");
        p_retro_set_input_poll = (void(*)(void(*)()))dlsym(g_coreHandle, "retro_set_input_poll");
        p_retro_set_input_state = (void(*)(int16_t(*)(unsigned,unsigned,unsigned,unsigned)))dlsym(g_coreHandle, "retro_set_input_state");
        p_retro_load_game = (bool(*)(const struct retro_game_info*))dlsym(g_coreHandle, "retro_load_game");
        p_retro_load_game_special = (bool(*)(unsigned, const struct retro_game_info*, size_t))dlsym(g_coreHandle, "retro_load_game_special");
        p_retro_unload_game = (void(*)())dlsym(g_coreHandle, "retro_unload_game"); p_retro_run = (void(*)())dlsym(g_coreHandle, "retro_run");
        p_retro_get_system_av_info = (void(*)(struct retro_system_av_info*))dlsym(g_coreHandle, "retro_get_system_av_info");
        p_retro_serialize_size = (size_t(*)())dlsym(g_coreHandle, "retro_serialize_size"); p_retro_serialize = (bool(*)(void*, size_t))dlsym(g_coreHandle, "retro_serialize");
        p_retro_unserialize = (bool(*)(const void*, size_t))dlsym(g_coreHandle, "retro_unserialize");
        p_retro_cheat_reset = (void(*)())dlsym(g_coreHandle, "retro_cheat_reset"); p_retro_cheat_set = (void(*)(unsigned, bool, const char*))dlsym(g_coreHandle, "retro_cheat_set");

        if (p_retro_init && p_retro_load_game && p_retro_run) {
            p_retro_set_environment(cb_environment); p_retro_set_video_refresh(cb_video_refresh);
            p_retro_set_audio_sample(cb_audio_sample); p_retro_set_audio_sample_batch(cb_audio_batch);
            p_retro_set_input_poll(cb_input_poll); p_retro_set_input_state(cb_input_state);
            p_retro_init();
            if (!g_gbaSlotPath.empty() && p_retro_load_game_special) {
                retro_game_info infos[2]{}; infos[0].path = romPath; infos[1].path = g_gbaSlotPath.c_str();
                ok = p_retro_load_game_special(0, infos, 2);
            }
            if (!ok) { retro_game_info info{}; info.path = romPath; ok = p_retro_load_game(&info); }
            if (ok && p_retro_get_system_av_info) {
                retro_system_av_info av{}; p_retro_get_system_av_info(&av);
                if (av.timing.sample_rate > 8000.0) g_sampleRate = av.timing.sample_rate;
            }
        }
    }
    if (!ok) { g_builtinFallback = true; ok = true; }
    g_gameLoaded = ok;
    initOpenSL((int)(g_sampleRate > 8000.0 ? g_sampleRate : 44100));

    env->ReleaseStringUTFChars(jCorePath, corePath); env->ReleaseStringUTFChars(jRomPath, romPath);
    env->ReleaseStringUTFChars(jSysDir, sysDir); env->ReleaseStringUTFChars(jSaveDir, saveDir);
    return ok ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeStepFrame(JNIEnv*, jobject) { if (!g_gameLoaded) return; if (g_builtinFallback) render_builtin_frame(); else if (p_retro_run) p_retro_run(); }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetButton(JNIEnv*, jobject, jint id, jboolean p) { if (p) g_joypadMask |= (1u << id); else g_joypadMask &= ~(1u << id); }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetAnalog(JNIEnv*, jobject, jint x, jint y) { g_analogX = (int16_t)x; g_analogY = (int16_t)y; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetTouch(JNIEnv*, jobject, jint x, jint y, jboolean p) { g_touchX = (int16_t)x; g_touchY = (int16_t)y; g_touchPressed = p; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetDualSlotGba(JNIEnv* env, jobject, jstring jG) { const char* p = env->GetStringUTFChars(jG, nullptr); g_gbaSlotPath = p ? p : ""; env->ReleaseStringUTFChars(jG, p); }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetNetworkConfig(JNIEnv* env, jobject, jstring jD) { const char* p = env->GetStringUTFChars(jD, nullptr); if (p && strlen(p) > 0) g_dnsPrimary = p; env->ReleaseStringUTFChars(jD, p); }
JNIEXPORT jboolean JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSaveState(JNIEnv* env, jobject, jstring jP) {
    if (!g_gameLoaded || g_builtinFallback || !p_retro_serialize_size || !p_retro_serialize) return JNI_FALSE;
    size_t sz = p_retro_serialize_size(); if (sz == 0) return JNI_FALSE;
    std::vector<uint8_t> buf(sz); if (!p_retro_serialize(buf.data(), sz)) return JNI_FALSE;
    const char* p = env->GetStringUTFChars(jP, nullptr); FILE* f = fopen(p, "wb"); bool ok = false;
    if (f) { ok = (fwrite(buf.data(), 1, sz, f) == sz); fclose(f); }
    env->ReleaseStringUTFChars(jP, p); return ok ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT jboolean JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeLoadState(JNIEnv* env, jobject, jstring jP) {
    if (!g_gameLoaded || g_builtinFallback || !p_retro_unserialize) return JNI_FALSE;
    const char* p = env->GetStringUTFChars(jP, nullptr); FILE* f = fopen(p, "rb"); bool ok = false;
    if (f) { fseek(f, 0, SEEK_END); long sz = ftell(f); fseek(f, 0, SEEK_SET); if (sz > 0) { std::vector<uint8_t> buf((size_t)sz); if (fread(buf.data(), 1, (size_t)sz, f) == (size_t)sz) ok = p_retro_unserialize(buf.data(), (size_t)sz); } fclose(f); }
    env->ReleaseStringUTFChars(jP, p); return ok ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeApplyCheat(JNIEnv* env, jobject, jstring jC) {
    if (!g_gameLoaded || g_builtinFallback || !p_retro_cheat_set) return;
    if (p_retro_cheat_reset) p_retro_cheat_reset();
    const char* c = env->GetStringUTFChars(jC, nullptr); p_retro_cheat_set(0, true, c); env->ReleaseStringUTFChars(jC, c);
}
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeUnload(JNIEnv*, jobject) {
    g_gameLoaded = false; g_builtinFallback = false; slMuted = true;
    if (g_coreHandle) { if (p_retro_unload_game) p_retro_unload_game(); if (p_retro_deinit) p_retro_deinit(); dlclose(g_coreHandle); g_coreHandle = nullptr; }
}

JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetLidClosed(JNIEnv*, jobject, jboolean c) { g_lidClosed = c; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetMicBlow(JNIEnv*, jobject, jboolean b) { g_micBlow = b; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetSolarLevel(JNIEnv*, jobject, jint lvl) { g_solarLevel = lvl; }
}
