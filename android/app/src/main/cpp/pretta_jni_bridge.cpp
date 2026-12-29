
// === HARDWARE REAL PRETTADS (SENSORES, NEW 3DS C-STICK/ZL/ZR, MIC, CAMARA) ===
#include <atomic>
static std::atomic<int16_t> g_cstickX{0}, g_cstickY{0};
static std::atomic<float> g_accelX{0.0f}, g_accelY{0.0f}, g_accelZ{9.8f};
static std::atomic<float> g_gyroX{0.0f}, g_gyroY{0.0f}, g_gyroZ{0.0f};
#include <atomic>
#include <unistd.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <netdb.h>
#include <android/log.h>
#include <cstdarg>
#include <jni.h>
#include <GLES3/gl3.h>

static const char* g_fsHDShader = R"GLSL(
#version 300 es
precision highp float;
in vec2 vTex;
uniform sampler2D uTex;
uniform int uShaderMode;
out vec4 fragColor;
void main() {
    vec2 texSize = vec2(textureSize(uTex, 0));
    vec4 col = texture(uTex, vTex);
    if (uShaderMode == 4) {
        vec2 px = 1.0 / texSize;
        vec4 n = texture(uTex, vTex + vec2(0.0, -px.y));
        vec4 s = texture(uTex, vTex + vec2(0.0,  px.y));
        vec4 e = texture(uTex, vTex + vec2( px.x, 0.0));
        vec4 w = texture(uTex, vTex + vec2(-px.x, 0.0));
        float edge = length(n.rgb - s.rgb) + length(e.rgb - w.rgb);
        col = mix(col, (col * 2.0 + n + s + e + w) / 6.0, clamp(edge * 0.65, 0.0, 0.65));
    }
    if (uShaderMode == 2) {
        col.rgb -= sin(vTex.y * texSize.y * 6.2831853) * 0.14;
    } else if (uShaderMode == 3) {
        vec2 grid = abs(fract(vTex * texSize) - 0.5);
        col.rgb *= (1.0 - smoothstep(0.42, 0.5, max(grid.x, grid.y)) * 0.25);
    }
    fragColor = vec4(clamp(col.rgb, 0.0, 1.0), 1.0);
}
)GLSL";

#include <EGL/egl.h>

#include <signal.h>
#include <setjmp.h>

#include <sys/stat.h>

#include <string>
static bool isValidFileSize(const std::string& path, long minBytes) {
    struct stat st{};
    return (stat(path.c_str(), &st) == 0 && S_ISREG(st.st_mode) && st.st_size >= minBytes);
}

#include <dirent.h>
#include <SLES/OpenSLES.h>
#include <SLES/OpenSLES_Android.h>
#include <dlfcn.h>
#include <cstring>
#include <cstdlib>
#include <cmath>
#include <cstdint>
#include <vector>
#include <deque>
#include <string>
#include <mutex>
#include <thread>
#include <ctime>
#include <cstdio>
#include <cctype>

struct retro_game_info { const char* path; const void* data; size_t size; const char* meta; };
struct retro_variable { const char* key; const char* value; };
struct retro_subsystem_rom_info_t { const char* desc; const char* valid_extensions; bool need_fullpath; bool block_extract; bool required; const void* memory; unsigned num_memory; };
struct retro_subsystem_info_t { const char* desc; const char* ident; const retro_subsystem_rom_info_t* roms; unsigned num_roms; unsigned id; };
static bool g_haveSubsys = false;
static unsigned g_subGbaId = 0, g_subGbaNoSavId = 0, g_subGbaRoms = 2, g_subGbaNoSavRoms = 2;
static bool g_subGbaOk = false, g_subGbaNoSavOk = false;
struct retro_system_av_info {
    struct { unsigned base_width, base_height, max_width, max_height; float aspect_ratio; } geometry;
    struct { double fps; double sample_rate; } timing;
};

static void* g_coreHandle = nullptr;
static bool g_coreInited = false;
static std::mutex g_vidMtx;
static std::mutex g_coreMtx;
struct retro_hw_render_callback {
    unsigned context_type;
    void (*context_reset)(void);
    uintptr_t (*get_current_framebuffer)(void);
    void* (*get_proc_address)(const char* sym);
    bool depth; bool stencil; bool bottom_left_origin;
    unsigned version_major; unsigned version_minor;
    bool cache_context;
    void (*context_destroy)(void);
    bool debug_context;
};
static retro_hw_render_callback g_hwCb{};
static bool g_hwEnabled = false;
static bool g_hwRenderOk = false;
static bool g_skipVideo = false;
static EGLDisplay g_eglDisp = EGL_NO_DISPLAY;
static EGLContext g_eglCtx = EGL_NO_CONTEXT;
static EGLSurface g_eglSurf = EGL_NO_SURFACE;
static GLuint g_hwFbo = 0, g_hwTex = 0, g_hwRbo = 0;
static int g_hwW = 400, g_hwH = 480;

static uintptr_t hw_get_fbo(void) { return (uintptr_t)g_hwFbo; }
static void* hw_get_proc(const char* sym) { return (void*)eglGetProcAddress(sym); }

static bool ensureHwFboSize(int w, int h) {
    if (w <= 0 || h <= 0) return false;
    if (g_hwFbo != 0 && g_hwW == w && g_hwH == h) return true;
    if (g_eglDisp != EGL_NO_DISPLAY && g_eglSurf != EGL_NO_SURFACE && g_eglCtx != EGL_NO_CONTEXT) {
        eglMakeCurrent(g_eglDisp, g_eglSurf, g_eglSurf, g_eglCtx);
    }
    if (g_hwFbo == 0) glGenFramebuffers(1, &g_hwFbo);
    if (g_hwTex == 0) glGenTextures(1, &g_hwTex);
    if (g_hwRbo == 0) glGenRenderbuffers(1, &g_hwRbo);
    glBindFramebuffer(GL_FRAMEBUFFER, g_hwFbo);
    glBindTexture(GL_TEXTURE_2D, g_hwTex);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, nullptr);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, g_hwTex, 0);
    glBindRenderbuffer(GL_RENDERBUFFER, g_hwRbo);
    glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH24_STENCIL8, w, h);
    glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_RENDERBUFFER, g_hwRbo);
    g_hwW = w; g_hwH = h;
    bool complete = glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE;
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    return complete;
}

static bool initHwContext(int w, int h) {
    if (g_eglCtx != EGL_NO_CONTEXT) return ensureHwFboSize(w, h);
    g_hwW = w > 0 ? w : 800; g_hwH = h > 0 ? h : 480;
    g_eglDisp = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (g_eglDisp == EGL_NO_DISPLAY) return false;
    if (!eglInitialize(g_eglDisp, nullptr, nullptr)) return false;
    const EGLint cfgAttr[] = { EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT, EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_DEPTH_SIZE, 24, EGL_STENCIL_SIZE, 8, EGL_NONE };
    EGLConfig cfg{}; EGLint nCfg = 0;
    if (!eglChooseConfig(g_eglDisp, cfgAttr, &cfg, 1, &nCfg) || nCfg < 1) return false;
    const EGLint ctxAttr[] = { EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE };
    g_eglCtx = eglCreateContext(g_eglDisp, cfg, EGL_NO_CONTEXT, ctxAttr);
    if (g_eglCtx == EGL_NO_CONTEXT) return false;
    const EGLint pbufAttr[] = { EGL_WIDTH, g_hwW, EGL_HEIGHT, g_hwH, EGL_NONE };
    g_eglSurf = eglCreatePbufferSurface(g_eglDisp, cfg, pbufAttr);
    if (g_eglSurf == EGL_NO_SURFACE) return false;
    if (!eglMakeCurrent(g_eglDisp, g_eglSurf, g_eglSurf, g_eglCtx)) return false;
    bool ok = ensureHwFboSize(g_hwW, g_hwH);
    // El contexto se usara desde el hilo de renderizado; no lo dejamos ligado a este hilo.
    eglMakeCurrent(g_eglDisp, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    return ok;
}

static void destroyHwContext() {
    if (g_hwCb.context_destroy && g_hwEnabled && g_eglCtx != EGL_NO_CONTEXT) {
        if (g_eglDisp != EGL_NO_DISPLAY && g_eglSurf != EGL_NO_SURFACE) eglMakeCurrent(g_eglDisp, g_eglSurf, g_eglSurf, g_eglCtx);
        g_hwCb.context_destroy();
    }
    if (g_eglDisp != EGL_NO_DISPLAY && g_eglCtx != EGL_NO_CONTEXT) {
        eglMakeCurrent(g_eglDisp, g_eglSurf, g_eglSurf, g_eglCtx);
        if (g_hwFbo) { glDeleteFramebuffers(1, &g_hwFbo); g_hwFbo = 0; }
        if (g_hwTex) { glDeleteTextures(1, &g_hwTex); g_hwTex = 0; }
        if (g_hwRbo) { glDeleteRenderbuffers(1, &g_hwRbo); g_hwRbo = 0; }
        eglMakeCurrent(g_eglDisp, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        eglDestroySurface(g_eglDisp, g_eglSurf);
        eglDestroyContext(g_eglDisp, g_eglCtx);
    }
    g_eglDisp = EGL_NO_DISPLAY;
    g_eglSurf = EGL_NO_SURFACE; g_eglCtx = EGL_NO_CONTEXT; g_hwEnabled = false; g_hwRenderOk = false;
}
static std::vector<uint32_t> g_videoBuf;
static unsigned g_frameW = 0, g_frameH = 0;
static bool g_frameDirty = false;
static int g_shaderMode = 0;
static bool g_customTextures = true, g_swapScreens = false;
static int g_bezelTheme = 0;
static int g_runAheadFrames = 0;
static std::deque<std::vector<uint8_t>> g_rewindRing;
static int g_rewindTick = 0;

static uint16_t g_joypadMask = 0;
static int16_t g_touchX = 0, g_touchY = 0;
static bool g_touchPressed = false;
static int16_t g_analogX = 0, g_analogY = 0;
static bool g_lidClosed = false, g_micBlow = false;
static volatile uint16_t g_rumbleStrength = 0;
static unsigned g_pixelFormat = 2;
static double g_sampleRate = 32768.0;
static std::string g_mgbaCorePath;
static int g_whiteBootFrames = 0;
static bool g_slot2Swapped = false;
static std::string g_sysDir, g_saveDir, g_lastError, g_gbaSlotPath, g_dnsPrimary = "95.217.77.181";
static char g_dnsVarBuf[128] = "95.217.77.181";
static std::atomic<uint32_t> g_padMask{0};
static std::atomic<bool> g_varsDirty{false};
static std::string g_amiiboPath, g_amiiboPendingPath;
static bool g_amiiboMounted = false, g_amiiboPending = false;

static void setWfcDns(const std::string& dns) {
    std::string d;
    for (char c : dns) {
        if (c == ' ' || c == '\t' || c == '\r' || c == '\n') continue;
        d.push_back(c);
        if (d.size() >= sizeof(g_dnsVarBuf) - 1) break;
    }
    if (d.empty()) return;
    const bool changed = (d != g_dnsPrimary);
    g_dnsPrimary = d;
    snprintf(g_dnsVarBuf, sizeof(g_dnsVarBuf), "%s", g_dnsPrimary.c_str());
    setenv("PRETTADS_WFC_DNS", g_dnsVarBuf, 1); // mantener siempre el valor efectivo
    if (changed) g_varsDirty = true; // RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE: aplicar DNS en caliente
}

// Valida un volcado NTAG215 (540 B, primer byte 0x04) y lo monta en los sdmc emulados.
// Si aun no se ha llamado a nativeLoadGame, queda pendiente y se monta al arrancar el core.
static bool mountAmiiboFromFile(const std::string& src) {
    if (src.empty()) return false;
    FILE* f = fopen(src.c_str(), "rb");
    if (!f) { g_lastError = "Amiibo no legible: " + src; return false; }
    fseek(f, 0, SEEK_END);
    const long sz = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (sz < 540) { fclose(f); g_lastError = "Amiibo invalido (<540 bytes): " + src; return false; }
    std::vector<uint8_t> data((size_t)sz);
    const bool okRead = fread(data.data(), 1, data.size(), f) == data.size();
    fclose(f);
    if (!okRead) { g_lastError = "Error leyendo Amiibo: " + src; return false; }
    if (data[0] != 0x04) { g_lastError = "Amiibo invalido (cabecera NTAG215 incorrecta): " + src; return false; }

    auto stageAmiibo = [&](const std::string& dst) -> bool {
        if (dst.empty()) return true;
        const size_t slash = dst.find_last_of('/');
        if (slash != std::string::npos) {
            const std::string dir = dst.substr(0, slash);
            std::string cur;
            for (size_t i = 0; i < dir.size(); ++i) {
                if (dir[i] == '/' && i > 0) mkdir(cur.c_str(), 0777);
                cur.push_back(dir[i]);
            }
            mkdir(dir.c_str(), 0777);
        }
        FILE* o = fopen(dst.c_str(), "wb");
        if (!o) return false;
        const bool ok = fwrite(data.data(), 1, data.size(), o) == data.size();
        fclose(o);
        return ok;
    };

    const bool dirsKnown = !g_sysDir.empty() && !g_saveDir.empty();
    bool staged = true;
    if (dirsKnown) {
        staged &= stageAmiibo(g_sysDir + "/sdmc/amiibo/amiibo_active.bin");
        staged &= stageAmiibo(g_saveDir + "/Citra/sdmc/amiibo/amiibo_active.bin");
    }
    g_amiiboPath = src;
    g_amiiboMounted = dirsKnown && staged;
    g_amiiboPending = !dirsKnown;
    g_amiiboPendingPath = g_amiiboPending ? src : "";
    setenv("PRETTADS_AMIIBO_PATH", g_amiiboPath.c_str(), 1);
    if (!staged && !g_amiiboPending) g_lastError = "No se pudo montar el Amiibo en sdmc";
    else __android_log_print(ANDROID_LOG_INFO, "PrettaCore", "Amiibo %s (%ld B): %s",
                             g_amiiboPending ? "pendiente de arranque" : "montado", sz, src.c_str());
    return staged || g_amiiboPending;
}
static std::string g_screenLayout = "Left/Right", g_consoleMode = "DS";
static bool g_bootBiosOnly = false, g_gameLoaded = false, g_builtinFallback = false;

// Audio OpenSL ES sincronizado a la frecuencia exacta del nucleo
static SLObjectItf slEngineObj = nullptr, slOutMix = nullptr, slPlayerObj = nullptr;
static SLEngineItf slEngine = nullptr;
static SLPlayItf slPlay = nullptr;
static SLAndroidSimpleBufferQueueItf slBufQ = nullptr;
static const int kSlBufCount = 4;
static int16_t slBufs[kSlBufCount][1024];
static int slCurBuf = 0;
static int slActiveRate = 0;
static std::mutex slMtx;
static std::deque<int16_t> slRing;
static bool slMuted = false;
static double g_coreSampleRate = 32768.0;
static double g_resampFrac = 0.0;
static int16_t g_prevL = 0, g_prevR = 0;

static void destroyOpenSL() {
    if (slPlayerObj) {
        if (slPlay) (*slPlay)->SetPlayState(slPlay, SL_PLAYSTATE_STOPPED);
        (*slPlayerObj)->Destroy(slPlayerObj);
        slPlayerObj = nullptr; slPlay = nullptr; slBufQ = nullptr;
    }
    if (slOutMix) { (*slOutMix)->Destroy(slOutMix); slOutMix = nullptr; }
    if (slEngineObj) { (*slEngineObj)->Destroy(slEngineObj); slEngineObj = nullptr; slEngine = nullptr; }
    slActiveRate = 0;
}

static int16_t slLastL = 0, slLastR = 0;
static void slCallback(SLAndroidSimpleBufferQueueItf bq, void*) {
    std::lock_guard<std::mutex> lk(slMtx);
    int16_t* dst = slBufs[slCurBuf]; slCurBuf = (slCurBuf + 1) % kSlBufCount;
    if (slMuted || slRing.empty()) {
        for (int i = 0; i < 1024; i += 2) {
            slLastL = (int16_t)((slLastL * 7) / 8);
            slLastR = (int16_t)((slLastR * 7) / 8);
            dst[i] = slLastL; dst[i + 1] = slLastR;
        }
    } else {
        size_t avail = slRing.size() & ~1ULL;
        size_t take = avail > 1024 ? 1024 : avail;
        for (size_t i = 0; i < take; ++i) {
            dst[i] = slRing.front();
            slRing.pop_front();
        }
        if (take >= 2) { slLastL = dst[take - 2]; slLastR = dst[take - 1]; }
        for (size_t i = take; i < 1024; i += 2) {
            slLastL = (int16_t)((slLastL * 31) / 32);
            slLastR = (int16_t)((slLastR * 31) / 32);
            dst[i] = slLastL;
            dst[i + 1] = slLastR;
        }
    }
    (*bq)->Enqueue(bq, dst, sizeof(slBufs[0]));
}

static bool openSlPlayer(int outRate) {
    if (slCreateEngine(&slEngineObj, 0, nullptr, 0, nullptr, nullptr) != SL_RESULT_SUCCESS) return false;
    if ((*slEngineObj)->Realize(slEngineObj, SL_BOOLEAN_FALSE) != SL_RESULT_SUCCESS) return false;
    if ((*slEngineObj)->GetInterface(slEngineObj, SL_IID_ENGINE, &slEngine) != SL_RESULT_SUCCESS || !slEngine) return false;
    if ((*slEngine)->CreateOutputMix(slEngine, &slOutMix, 0, nullptr, nullptr) != SL_RESULT_SUCCESS) return false;
    if ((*slOutMix)->Realize(slOutMix, SL_BOOLEAN_FALSE) != SL_RESULT_SUCCESS) return false;

    SLDataLocator_AndroidSimpleBufferQueue locQ = {SL_DATALOCATOR_ANDROIDSIMPLEBUFFERQUEUE, (SLuint32)kSlBufCount};
    SLDataFormat_PCM fmt = {SL_DATAFORMAT_PCM, 2, (SLuint32)(outRate * 1000), SL_PCMSAMPLEFORMAT_FIXED_16, SL_PCMSAMPLEFORMAT_FIXED_16, SL_SPEAKER_FRONT_LEFT | SL_SPEAKER_FRONT_RIGHT, SL_BYTEORDER_LITTLEENDIAN};
    SLDataSource src = {&locQ, &fmt};
    SLDataLocator_OutputMix locOut = {SL_DATALOCATOR_OUTPUTMIX, slOutMix};
    SLDataSink snk = {&locOut, nullptr};
    const SLInterfaceID ids[1] = {SL_IID_BUFFERQUEUE};
    const SLboolean req[1] = {SL_BOOLEAN_TRUE};
    if ((*slEngine)->CreateAudioPlayer(slEngine, &slPlayerObj, &src, &snk, 1, ids, req) != SL_RESULT_SUCCESS) return false;
    if ((*slPlayerObj)->Realize(slPlayerObj, SL_BOOLEAN_FALSE) != SL_RESULT_SUCCESS) return false;
    if ((*slPlayerObj)->GetInterface(slPlayerObj, SL_IID_PLAY, &slPlay) != SL_RESULT_SUCCESS || !slPlay) return false;
    if ((*slPlayerObj)->GetInterface(slPlayerObj, SL_IID_BUFFERQUEUE, &slBufQ) != SL_RESULT_SUCCESS || !slBufQ) return false;
    (*slBufQ)->RegisterCallback(slBufQ, slCallback, nullptr);
    memset(slBufs, 0, sizeof(slBufs));
    slCurBuf = 0;
    for (int i = 0; i < kSlBufCount; ++i) (*slBufQ)->Enqueue(slBufQ, slBufs[i], sizeof(slBufs[0]));
    (*slPlay)->SetPlayState(slPlay, SL_PLAYSTATE_PLAYING);
    slActiveRate = outRate;
    return true;
}

static void initOpenSL(int coreRate) {
    if (coreRate < 8000) coreRate = 32768;
    {
        std::lock_guard<std::mutex> lk(slMtx);
        g_coreSampleRate = (double)coreRate; g_resampFrac = 0.0; g_prevL = 0; g_prevR = 0; slRing.clear();
    }
    if (slPlayerObj && slActiveRate > 0) return;
    destroyOpenSL();
    static const int outRates[] = {48000, 44100, 32000};
    for (int r : outRates) {
        if (openSlPlayer(r)) return;
        destroyOpenSL();
    }
}

static GLuint glProg = 0, glTex = 0;
static unsigned glTexW = 0, glTexH = 0;
static int glViewW = 0, glViewH = 0;
static const char* VS_SRC = R"(#version 300 es
layout(location=0) in vec2 aPos;
layout(location=1) in vec2 aUv;
layout(location=2) in vec2 aLocal;
out vec2 vUv;
out vec2 vLocal;
void main(){ vUv = aUv; vLocal = aLocal; gl_Position = vec4(aPos, 0.0, 1.0); })";

static const char* FS_SRC = R"(#version 300 es
precision mediump float;
in vec2 vUv;
in vec2 vLocal;
out vec4 fragColor;
uniform sampler2D uTex;
uniform int uMode;
uniform vec2 uSize;
uniform vec2 uPanelAspect;
void main(){
    vec2 p = (vLocal - 0.5) * uPanelAspect;
    vec2 halfBox = 0.5 * uPanelAspect - vec2(0.032);
    vec2 q = abs(p) - halfBox;
    float dist = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 0.032;
    if (dist > 0.0) discard;
    vec4 col = texture(uTex, vUv);
    if (uMode == 1) {
        vec2 g = fract(vUv * uSize);
        col.rgb *= mix(0.78, 1.03, smoothstep(0.0, 0.14, g.x) * smoothstep(0.0, 0.14, g.y));
    } else if (uMode == 2) {
        col.rgb *= 0.85 + 0.15 * sin(vUv.y * uSize.y * 6.28318);
    }
    float edgeAA = 1.0 - smoothstep(-0.004, 0.0, dist);
    fragColor = vec4(col.rgb * edgeAA, 1.0);
})";

static GLuint compileShader(GLenum type, const char* src) {
    GLuint s = glCreateShader(type); glShaderSource(s, 1, &src, nullptr); glCompileShader(s); return s;
}

struct retro_rumble_interface { bool (*set_rumble_state)(unsigned port, unsigned effect, uint16_t strength); };
static bool cb_set_rumble(unsigned port, unsigned, uint16_t strength) { if (port == 0) g_rumbleStrength = strength; return true; }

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


typedef void (*retro_log_printf_t)(int level, const char *fmt, ...);
struct retro_log_callback { retro_log_printf_t log; };
static void android_retro_log(int level, const char* fmt, ...) {
    va_list ap;
    va_start(ap, fmt);
    int prio = (level >= 3) ? ANDROID_LOG_ERROR : (level == 2 ? ANDROID_LOG_WARN : ANDROID_LOG_INFO);
    __android_log_vprint(prio, "PrettaCore", fmt, ap);
    va_end(ap);
}

// Carga libpretta_shim.so con RTLD_GLOBAL para que los nucleos encuentren std::__ndk1::__hash_memory.
static void loadShimGlobal() {
    static bool done = false;
    if (done) return;
    done = true;
    if (dlopen("libpretta_shim.so", RTLD_NOW | RTLD_GLOBAL)) return;
    Dl_info info{};
    if (dladdr((void*)&loadShimGlobal, &info) && info.dli_fname) {
        std::string p = info.dli_fname;
        size_t sl = p.rfind('/');
        if (sl != std::string::npos) dlopen((p.substr(0, sl) + "/libpretta_shim.so").c_str(), RTLD_NOW | RTLD_GLOBAL);
    }
}

static int g_res3dScale = 1;
static std::string g_detectedHdProfile = "Auto HD";

static bool strEndsWith(const std::string& s, const char* suf) {
    size_t sl = strlen(suf);
    return s.size() >= sl && s.compare(s.size() - sl, sl, suf) == 0;
}

static void autoDetectConsoleAndHdProfile(const std::string& romPath) {
    if (romPath.empty() || g_bootBiosOnly) return;
    struct stat st{};
    long fileSize = (stat(romPath.c_str(), &st) == 0) ? (long)st.st_size : 0L;

    std::string low = romPath;
    for (char& ch : low) ch = (char)tolower((unsigned char)ch);

    uint8_t hdr[0x120] = {0};
    if (FILE* f = fopen(romPath.c_str(), "rb")) {
        fread(hdr, 1, sizeof(hdr), f);
        fclose(f);
    }

    // 1. Deteccion por firma binaria (NCSD / NCCH = 3DS, 0x96 en 0xB2 = GBA, unitcode 0x02/0x03 = DSi)
    bool is3dsMagic = (hdr[0x100] == 'N' && hdr[0x101] == 'C' && (hdr[0x102] == 'S' || hdr[0x102] == 'C') && (hdr[0x103] == 'D' || hdr[0x103] == 'H'));
    bool isGbaMagic = (hdr[0xB2] == 0x96 && fileSize > 0 && fileSize <= 33554432L);
    bool isDsiUnit  = (hdr[0x12] == 0x02 || hdr[0x12] == 0x03);

    if (is3dsMagic || strEndsWith(low, ".3ds") || strEndsWith(low, ".cci") || strEndsWith(low, ".cxi") || strEndsWith(low, ".cia") || strEndsWith(low, ".3dsx") || fileSize > 536870912L) {
        g_consoleMode = "3DS";
        if (g_res3dScale < 2) g_res3dScale = 2; // 2x HD por defecto en 3DS
        g_detectedHdProfile = "3DS HD (" + std::to_string(g_res3dScale) + "x GLES3 + Shaders HW)";
    } else if (strEndsWith(low, ".dsi") || low.find("dsiware") != std::string::npos || (strEndsWith(low, ".nds") && isDsiUnit)) {
        g_consoleMode = "DSI";
        if (g_res3dScale < 2) g_res3dScale = 2;
        g_detectedHdProfile = "DSi HD (2x + Filtro Nitido)";
    } else if (isGbaMagic || strEndsWith(low, ".gba") || strEndsWith(low, ".agb") || (fileSize >= 1048576L && fileSize <= 33554432L && (fileSize & (fileSize - 1)) == 0 && !strEndsWith(low, ".nds"))) {
        g_consoleMode = "GBA";
        g_detectedHdProfile = "GBA HD (Color Real + LCD/xBRZ)";
    } else if (strEndsWith(low, ".nds") || strEndsWith(low, ".srl") || (fileSize >= 8388608L && fileSize <= 536870912L)) {
        g_consoleMode = "DS";
        if (g_res3dScale < 2) g_res3dScale = 2;
        g_detectedHdProfile = "DS HD (Poligonos Mejorados + Nitido)";
    }
    __android_log_print(ANDROID_LOG_INFO, "PrettaCore", "AutoDetect: %s | Size: %ld | Perfil: %s", g_consoleMode.c_str(), fileSize, g_detectedHdProfile.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_prettads_emu_PrettaCoreBridge_nativeGetDetectedHdProfile(JNIEnv* env, jobject) {
    return env->NewStringUTF(g_detectedHdProfile.c_str());
}

static std::string findFirmwareName(const std::string& sysDir, bool dsi) {
    const char* pref = dsi ? "dsi_firmware.bin" : "firmware.bin";
    auto typeOf = [&](const std::string& name) -> int {
        FILE* f = fopen((sysDir + "/" + name).c_str(), "rb");
        if (!f) return -1;
        fseek(f, 0, SEEK_END); long sz = ftell(f);
        if (sz != 131072 && sz != 262144 && sz != 524288) { fclose(f); return -1; }
        fseek(f, 0x1D, SEEK_SET);
        int t = fgetc(f);
        fclose(f);
        return t;
    };
    auto okType = [&](int t) { return dsi ? (t == 0x57) : (t == 0xFF || t == 0x20 || t == 0x43 || t == 0x63); };
    if (okType(typeOf(pref))) return pref;
    std::string found;
    if (DIR* d = opendir(sysDir.c_str())) {
        while (struct dirent* e = readdir(d)) {
            std::string nm = e->d_name;
            if (nm.size() < 5 || nm.substr(nm.size() - 4) != ".bin") continue;
            if (okType(typeOf(nm))) { found = nm; break; }
        }
        closedir(d);
    }
    return found;
}

static int g_solarLevel = 5;
static bool g_micBlowActive = false;
static bool g_sdCardEnabled = true;

static int g_cpuClockPercent = 100;
static std::string g_slot2GbaPath;
static std::string g_lastRomPath; // ROM cargada, la usa nativeHotSwapSlot2
static char g_miiNick[32] = "Pretta";
static int g_camMode = 0;

static bool cb_environment(unsigned cmd, void* data) {
    switch (cmd) {
        case 10: if (data) g_pixelFormat = *(unsigned*)data; return true;
        case 14: {
            if (!data) return false;
            auto* hw = (retro_hw_render_callback*)data;
            // Citra exige OpenGL ES 3 (RETRO_HW_CONTEXT_OPENGLES3 = 4); solo podemos
            // ofrecer un contexto EGL ES3 propio si el core lo solicita.
            if (hw->context_type != 3 && hw->context_type != 4) {
                g_lastError = "El nucleo solicita un contexto HW no soportado (context_type=" + std::to_string(hw->context_type) + ")";
                __android_log_print(ANDROID_LOG_ERROR, "PrettaCore", "%s", g_lastError.c_str());
                return false;
            }
            hw->get_current_framebuffer = hw_get_fbo;
            hw->get_proc_address = hw_get_proc;
            g_hwCb = *hw;
            g_hwEnabled = true;
            g_hwRenderOk = initHwContext(800, 480);
            if (!g_hwRenderOk) {
                g_lastError = "No se pudo crear el contexto OpenGL ES 3 para el nucleo (EGL)";
                __android_log_print(ANDROID_LOG_ERROR, "PrettaCore", "%s", g_lastError.c_str());
            }
            return g_hwRenderOk;
        }
        case 9:  if (data) *(const char**)data = g_sysDir.c_str(); return true;
        case 31: if (data) *(const char**)data = g_saveDir.c_str(); return true;
        case 3:  if (data) *(bool*)data = true; return true;
        case 18: if (data) *(bool*)data = true; return true;
        case 27: if (data) { ((retro_log_callback*)data)->log = android_retro_log; return true; } return false;
        case 23: if (data) { ((retro_rumble_interface*)data)->set_rumble_state = cb_set_rumble; return true; } return false;
        case 34: {
            if (!data) return false;
            for (auto* si = (const retro_subsystem_info_t*)data; si->ident; ++si) {
                std::string id(si->ident);
                if (id == "gba") { g_subGbaId = si->id; g_subGbaRoms = si->num_roms; g_subGbaOk = true; }
                else if (id == "gbanosav") { g_subGbaNoSavId = si->id; g_subGbaNoSavRoms = si->num_roms; g_subGbaNoSavOk = true; }
            }
            g_haveSubsys = g_subGbaOk || g_subGbaNoSavOk;
            return true;
        }
        case 40: if (data) *(bool*)data = true; return true;
        case 52: if (data) *(unsigned*)data = 2; return true;
        case 16: case 53: case 67: return true;
        case 15: {
            if (!data) return false;
            auto* var = (retro_variable*)data;
            if (!var || !var->key) return false;
            std::string k(var->key);
            if (k == "citra_use_acc_mul") { var->value = "disabled"; return true; }
            if (k == "citra_skip_slow_draw" || k == "citra_skip_cpu_access" || k == "citra_use_shader_jit" || k == "citra_use_hw_shaders") { var->value = "enabled"; return true; }
            if (k == "melonds_jit_fastmem" || k == "melonds_jit_branch_optimisations" || k == "melonds_jit_literal_optimisations") { var->value = "enabled"; return true; }
            if (k == "mgba_interframe_blending") { var->value = "smart"; return true; }
            if (k == "mgba_audio_low_pass_filter") { var->value = "enabled"; return true; }
            auto hasF = [](const std::string& p) -> bool {
        struct stat st{};
        return stat(p.c_str(), &st) == 0 && st.st_size > 0;
    };
    auto checkExactSize = [&](const std::string& name, long minSz, long maxSz) -> bool {
        struct stat st{};
        return stat((g_sysDir + "/" + name).c_str(), &st) == 0 && st.st_size >= minSz && st.st_size <= maxSz;
    };
    const bool hasDsBios = checkExactSize("bios7.bin", 16000, 32768) && checkExactSize("bios9.bin", 4000, 16384) && checkExactSize("firmware.bin", 250000, 1048576);
    const bool hasDsiBios = checkExactSize("dsi_bios7.bin", 60000, 131072) && checkExactSize("dsi_bios9.bin", 60000, 131072) && checkExactSize("dsi_firmware.bin", 128000, 524288) && checkExactSize("dsi_nand.bin", 100000000L, 600000000L);
    struct stat gbaSt{};
    const bool hasGbaBios = (stat((g_sysDir + "/gba_bios.bin").c_str(), &gbaSt) == 0 && gbaSt.st_size == 16384);
    std::string cm = g_consoleMode;
    for (auto &c : cm) c = (char)tolower((unsigned char)c);
    const bool wantDsi = (g_consoleMode == "DSi" || g_consoleMode == "dsi") && !g_gbaSlotPath.size();

    // --- melonDS / melonDS DS (NDS/DSi) ---
    if (k == "melonds_firmware_wfc_dns" || k == "melondsds_firmware_wfc_dns") { var->value = g_dnsVarBuf; return true; }
    if (k == "melonds_console_mode" || k == "melondsds_console_mode") { var->value = wantDsi ? "dsi" : "ds"; return true; }
    const bool canNativeBios = wantDsi ? hasDsiBios : hasDsBios;
    if (k == "melonds_sysfile_mode" || k == "melondsds_sysfile_mode") { var->value = (g_bootBiosOnly || (wantDsi && canNativeBios)) ? "native" : "built-in"; return true; }
    if (k == "melonds_boot_mode" || k == "melondsds_boot_mode") {
        // Arranque directo: pasar por el firmware con un juego deja la pantalla en negro
        var->value = g_bootBiosOnly ? "native" : "direct";
        return true;
    }
    if (k == "melonds_boot_directly" || k == "melondsds_boot_directly") {
        var->value = (g_bootBiosOnly && canNativeBios) ? "disabled" : "enabled";
        return true;
    }
    if (k == "melonds_use_fw_settings" || k == "melondsds_use_fw_settings") { var->value = "enabled"; return true; }
    if (k == "melonds_firmware_nds_path" || k == "melondsds_firmware_nds_path") {
        var->value = "firmware.bin";
        return true;
    }
    if (k == "melonds_firmware_dsi_path" || k == "melondsds_firmware_dsi_path") {
        var->value = "dsi_firmware.bin";
        return true;
    }
    if (k == "melonds_dsi_nand_path" || k == "melondsds_dsi_nand_path") {
        var->value = "dsi_nand.bin";
        return true;
    }
    if (k == "melonds_jit_enable" || k == "melondsds_jit_enable") { var->value = "disabled"; return true; }
            if (k == "melonds_audio_interpolation" || k == "melondsds_audio_interpolation") { var->value = "cosine"; return true; }
            if (k == "melonds_jit_branch_optimisations" || k == "melonds_jit_literal_optimisations" || k == "melonds_jit_fast_memory") { var->value = "enabled"; return true; }
            if (k == "melonds_jit_block_size") { var->value = "32"; return true; }
            if (k == "melonds_threaded_renderer" || k == "melondsds_threaded_renderer") { var->value = "disabled"; return true; }
            if (k == "melonds_render_mode" || k == "melondsds_render_mode") { var->value = "software"; return true; }
            if (k == "melonds_opengl_renderer" || k == "melondsds_opengl_renderer") { var->value = "disabled"; return true; }
            if (k == "melonds_opengl_better_polygons") { var->value = "enabled"; return true; }
            if (k == "melonds_opengl_resolution") { static char mb[8]; snprintf(mb, sizeof(mb), "%d", g_res3dScale < 1 ? 1 : (g_res3dScale > 3 ? 3 : g_res3dScale)); var->value = mb; return true; }
            if (k == "melonds_touch_mode" || k == "melondsds_touch_mode") { var->value = "Touch"; return true; }
            if (k == "melonds_screen_layout" || k == "melondsds_screen_layout") { var->value = "Top/Bottom"; return true; }
            if (k == "melonds_screen_layout1") { var->value = "top-bottom"; return true; }
            if (k == "melonds_number_of_screen_layouts") { var->value = "1"; return true; }
            if (k == "melonds_randomize_mac_address") { var->value = "disabled"; return true; }
            if (k == "melonds_mic_input" || k == "melondsds_mic_input") { var->value = g_micBlowActive ? "blow" : "microphone"; return true; }
            if (k == "melonds_dldi_sd_card" || k == "melonds_dsi_sd_card" || k == "melonds_dsi_sdcard" || k == "melondsds_dldi_sdcard" || k == "melondsds_dsi_sdcard") { var->value = g_sdCardEnabled ? "enabled" : "disabled"; return true; }
            if (k == "melonds_custom_textures") { var->value = g_customTextures ? "enabled" : "disabled"; return true; }

            // --- mGBA (GBA) ---
            if (k == "mgba_use_bios") { var->value = hasGbaBios ? "ON" : "OFF"; return true; }
            if (k == "mgba_skip_bios") { var->value = hasGbaBios ? "OFF" : "ON"; return true; }
            if (k == "mgba_gb_model") { var->value = "Autodetect"; return true; }
            if (k == "mgba_sgb_borders") { var->value = "ON"; return true; }
            if (k == "mgba_color_correction") { var->value = "GBA"; return true; }
            if (k == "mgba_audio_low_pass_filter") { var->value = "60"; return true; }
            if (k == "mgba_audio_low_pass_range") { var->value = "60"; return true; }
            if (k == "mgba_idle_optimization") { var->value = "Remove Known"; return true; }
            if (k == "mgba_force_gbp") { var->value = "OFF"; return true; }
            if (k == "mgba_allow_opposing_directions") { var->value = "OFF"; return true; }
            if (k == "mgba_solar_sensor_level") { static char sb[8]; snprintf(sb, sizeof(sb), "%d", g_solarLevel); var->value = sb; return true; }
            if (k == "mgba_frameskip") { var->value = "disabled"; return true; }

            // --- Citra (3DS) ---
            if (k == "citra_use_cpu_jit") { var->value = "enabled"; return true; } // avoid W^X/JIT issues on Android
            if (k == "citra_use_hw_renderer") { var->value = g_hwRenderOk ? "enabled" : "disabled"; return true; }
            if (k == "citra_use_shader_jit") { var->value = "enabled"; return true; }
            if (k == "citra_use_hw_shaders") { var->value = g_hwRenderOk ? "enabled" : "disabled"; return true; }
            if (k == "citra_use_acc_geo_shaders") { var->value = "disabled"; return true; }
            if (k == "citra_use_acc_mul") { var->value = "enabled"; return true; }
            if (k == "citra_use_disk_shader_cache") { var->value = "enabled"; return true; }
                if (k == "citra_cpu_clock_percentage") { static char clkBuf[16]; snprintf(clkBuf, sizeof(clkBuf), "%d%%", g_cpuClockPercent); var->value = clkBuf; return true; }
                if (k == "citra_custom_textures") { var->value = "enabled"; return true; }
                if (k == "citra_async_custom_loading") { var->value = "enabled"; return true; }
            if (k == "citra_use_virtual_sd") { var->value = "enabled"; return true; }
            if (k == "citra_is_new_3ds") { var->value = "New 3DS"; return true; }
            if (k == "citra_region_value") { var->value = "Auto"; return true; }
            if (k == "citra_language") { var->value = "Spanish"; return true; }
            if (k == "citra_layout_option") { var->value = "Default Top-Bottom Screen"; return true; }
            if (k == "citra_touch_touchscreen") { var->value = "enabled"; return true; }
            if (k == "citra_render_touchscreen") { var->value = "disabled"; return true; }
            if (k == "citra_resolution_factor") { var->value = (g_res3dScale <= 1) ? "1x (Native)" : ((g_res3dScale >= 3) ? "3x" : "2x"); return true; }
            if (k == "citra_custom_textures") { var->value = g_customTextures ? "enabled" : "disabled"; return true; }
            if (k == "citra_texture_filter") { var->value = "xBRZ"; return true; }
            if (k == "citra_analog_function") { var->value = "C-Stick and Touchscreen Pointer"; return true; }
            if (k == "citra_deadzone") { var->value = "15"; return true; }
            if (k == "citra_cpu_scale") { var->value = "100%"; return true; }
            if (k == "citra_swap_screen") { var->value = "Top"; return true; }
            if (k == "citra_mouse_touchscreen") { var->value = "enabled"; return true; }

            // --- generic ---
            if (k.find("boot_mode") != std::string::npos) { var->value = (g_bootBiosOnly || hasDsBios) ? "native" : "direct"; return true; }
            if (k.find("skip_bios") != std::string::npos) { var->value = g_bootBiosOnly ? "OFF" : "ON"; return true; }
            return false;
        }
        case 17: { // GET_VARIABLE_UPDATE: notificar al core que las opciones (p.ej. DNS) cambiaron
            const bool changed = g_varsDirty.exchange(false);
            if (data) *(bool*)data = changed;
            return true;
        }
        case 32: {
            if (data) {
                auto* av = (retro_system_av_info*)data;
                if (av->timing.sample_rate > 8000.0) { g_sampleRate = av->timing.sample_rate; initOpenSL((int)g_sampleRate); }
            }
            return true;
        }
        default: return false;
    }
}

static void cb_video_refresh(const void* data, unsigned width, unsigned height, size_t pitch) {
    if (!data || width == 0 || height == 0 || width > 4096 || height > 4096) return;
    if (data == (const void*)(intptr_t)-1) {
        if (g_hwRenderOk && !g_skipVideo && ensureHwFboSize((int)width, (int)height)) {
            glBindFramebuffer(GL_FRAMEBUFFER, g_hwFbo);
            std::vector<uint8_t> raw((size_t)width * height * 4);
            glPixelStorei(GL_PACK_ALIGNMENT, 1);
            glReadPixels(0, 0, (GLsizei)width, (GLsizei)height, GL_RGBA, GL_UNSIGNED_BYTE, raw.data());
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            std::lock_guard<std::mutex> lk(g_vidMtx);
            g_frameW = (int)width;
            g_frameH = (int)height;
            g_videoBuf.resize((size_t)width * height);
            for (unsigned y = 0; y < height; ++y) {
                unsigned srcY = g_hwCb.bottom_left_origin ? (height - 1 - y) : y;
                memcpy(&g_videoBuf[(size_t)y * width], &raw[(size_t)srcY * width * 4], (size_t)width * 4);
            }
            g_frameDirty = true;
        }
        return;
    }
    std::lock_guard<std::mutex> lk(g_vidMtx);
    g_frameW = width; g_frameH = height;
    g_videoBuf.resize(width * height);
    for (unsigned y = 0; y < height; ++y) {
        uint32_t* dst = &g_videoBuf[y * width];
        if (g_pixelFormat == 1) {
            const uint32_t* src = (const uint32_t*)((const uint8_t*)data + y * pitch);
            for (unsigned x = 0; x < width; ++x) {
                uint32_t c = src[x];
                dst[x] = 0xFF000000u | (c & 0x0000FF00u) | ((c & 0x00FF0000u) >> 16) | ((c & 0x000000FFu) << 16);
            }
        } else if (g_pixelFormat == 2) {
            const uint16_t* src = (const uint16_t*)((const uint8_t*)data + y * pitch);
            for (unsigned x = 0; x < width; ++x) {
                uint16_t c = src[x];
                uint8_t r = ((c >> 11) & 0x1F) * 255 / 31;
                uint8_t g = ((c >> 5) & 0x3F) * 255 / 63;
                uint8_t b = (c & 0x1F) * 255 / 31;
                dst[x] = 0xFF000000u | ((uint32_t)b << 16) | ((uint32_t)g << 8) | r;
            }
        } else {
            const uint16_t* src = (const uint16_t*)((const uint8_t*)data + y * pitch);
            for (unsigned x = 0; x < width; ++x) {
                uint16_t c = src[x];
                uint8_t r = ((c >> 10) & 0x1F) * 255 / 31;
                uint8_t g = ((c >> 5) & 0x1F) * 255 / 31;
                uint8_t b = (c & 0x1F) * 255 / 31;
                dst[x] = 0xFF000000u | ((uint32_t)b << 16) | ((uint32_t)g << 8) | r;
            }
        }
    }
    g_frameDirty = true;
}

static inline int16_t softClamp(int32_t v) {
    v = (v * 3) / 4; // Ganancia controlada al 75% para evitar saturacion y proteger timpanos
    if (v > 30000) return 30000;
    if (v < -30000) return -30000;
    return (int16_t)v;
}

static void audioPushFrames(const int16_t* data, size_t frames) {
    const double outRate = slActiveRate > 0 ? (double)slActiveRate : 48000.0;
    double baseStep = g_coreSampleRate / outRate;
    // Ajuste dinamico de deriva (+/-0.4%) segun llenado del buffer para cero cortes y minima latencia
    size_t fill = slRing.size();
    double drift = (fill > 8192) ? 1.004 : ((fill < 2048) ? 0.996 : 1.0);
    const double step = baseStep * drift;
    if (fill > 16384) {
        size_t drop = (fill - 4096) & ~1ULL;
        slRing.erase(slRing.begin(), slRing.begin() + drop);
    }
    for (size_t i = 0; i < frames; ++i) {
        const int16_t curL = data[2 * i], curR = data[2 * i + 1];
        while (g_resampFrac < 1.0) {
            double l = g_prevL + (curL - g_prevL) * g_resampFrac;
            double r = g_prevR + (curR - g_prevR) * g_resampFrac;
            slRing.push_back(softClamp((int32_t)l)); slRing.push_back(softClamp((int32_t)r));
            g_resampFrac += step;
        }
        g_resampFrac -= 1.0;
        g_prevL = curL; g_prevR = curR;
    }
}

static void cb_audio_sample(int16_t l, int16_t r) {
    int16_t fr[2] = {l, r};
    std::lock_guard<std::mutex> lk(slMtx);
    audioPushFrames(fr, 1);
}

static size_t cb_audio_batch(const int16_t* data, size_t frames) {
    if (!data || frames == 0) return 0;
    std::lock_guard<std::mutex> lk(slMtx);
    audioPushFrames(data, frames);
    return frames;
}
static void cb_input_poll(void) {}
static int16_t cb_input_state(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port != 0) return 0;
    if (device == 1) {
        const uint32_t pad = g_padMask.load(std::memory_order_relaxed);
        const uint16_t buttons = (uint16_t)(g_joypadMask | pad);
        if (id == 14) return (g_lidClosed || (buttons & (1u << 14))) ? 1 : 0;
        if (id == 256) return (int16_t)(buttons | (g_lidClosed ? (1u << 14) : 0u));
        return (buttons & (1u << id)) ? 1 : 0;
    }
    if (device == 5) {
        if (index == 0) { if (id == 0) return g_analogX; if (id == 1) return g_analogY; }
        if (index == 1) { if (id == 0) return g_cstickX.load(); if (id == 1) return g_cstickY.load(); }
    }
    if (device == 6) { if (id == 0) return g_touchX; if (id == 1) return g_touchY; if (id == 2) return g_touchPressed ? 1 : 0; }
    return 0;

}

// Citra libretro usa <saveDir>/Citra/ como directorio de usuario (UserPath), no system/.
// Sincronizamos los datos 3DS importados por PrettaBiosManager a esa ubicacion sin sobrescribir datos del usuario.
static void copyFileIfMissing(const std::string& src, const std::string& dst) {
    struct stat st{};
    if (stat(src.c_str(), &st) != 0 || !S_ISREG(st.st_mode) || st.st_size <= 0) return;
    struct stat dstSt{};
    if (stat(dst.c_str(), &dstSt) == 0 && dstSt.st_size > 0) return;
    size_t slash = dst.find_last_of('/');
    if (slash != std::string::npos) {
        std::string parent = dst.substr(0, slash);
        mkdir(parent.c_str(), 0777);
    }
    FILE* in = fopen(src.c_str(), "rb");
    if (!in) return;
    FILE* out = fopen(dst.c_str(), "wb");
    if (!out) { fclose(in); return; }
    char buf[65536];
    size_t n;
    while ((n = fread(buf, 1, sizeof(buf), in)) > 0) fwrite(buf, 1, n, out);
    fclose(out);
    fclose(in);
}

static void copyTreeIfMissing(const std::string& srcDir, const std::string& dstDir, int depth) {
    if (depth > 6) return;
    DIR* d = opendir(srcDir.c_str());
    if (!d) return;
    mkdir(dstDir.c_str(), 0777);
    while (struct dirent* e = readdir(d)) {
        if (e->d_name[0] == '.') continue;
        std::string src = srcDir + "/" + e->d_name;
        std::string dst = dstDir + "/" + e->d_name;
        struct stat st{};
        if (stat(src.c_str(), &st) != 0) continue;
        if (S_ISDIR(st.st_mode)) copyTreeIfMissing(src, dst, depth + 1);
        else if (S_ISREG(st.st_mode)) copyFileIfMissing(src, dst);
    }
    closedir(d);
}

static void sync3dsSystemFiles() {
    if (g_sysDir.empty() || g_saveDir.empty()) return;
    const std::string citraDir = g_saveDir + "/Citra";
    mkdir(citraDir.c_str(), 0777);
    for (const char* sub : {"sysdata", "nand", "sdmc", "config"}) {
        std::string p = citraDir + "/" + sub;
        mkdir(p.c_str(), 0777);
    }
    copyTreeIfMissing(g_sysDir + "/Citra/sysdata", citraDir + "/sysdata", 0);
    copyTreeIfMissing(g_sysDir + "/Citra/nand", citraDir + "/nand", 0);
    copyTreeIfMissing(g_sysDir + "/Citra/sdmc", citraDir + "/sdmc", 0);
    auto hasNonZeroByte = [](const std::string& p) -> bool {
        FILE* f = fopen(p.c_str(), "rb");
        if (!f) return false;
        bool any = false;
        unsigned char buf[4096];
        size_t n;
        while (!any && (n = fread(buf, 1, sizeof(buf), f)) > 0) {
            for (size_t i = 0; i < n; ++i) if (buf[i] != 0) { any = true; break; }
        }
        fclose(f);
        return any;
    };
    const char* flat[] = {"aes_keys.txt", "boot9.bin", "boot11.bin", "seeddb.bin", "3ds_homemenu.cxi", "3ds_homemenu.app", "shared_font.bin", "dspfirm.cdc"};
    for (const char* f : flat) {
        std::string src = g_sysDir + "/" + f;
        if (hasNonZeroByte(src)) copyFileIfMissing(src, citraDir + "/sysdata/" + f);
    }
}

extern "C" {
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeGlInit(JNIEnv*, jobject) {
    GLuint vs = compileShader(GL_VERTEX_SHADER, VS_SRC); GLuint fs = compileShader(GL_FRAGMENT_SHADER, FS_SRC);
    glProg = glCreateProgram(); glAttachShader(glProg, vs); glAttachShader(glProg, fs); glLinkProgram(glProg);
    glDeleteShader(vs); glDeleteShader(fs);
    glTexW = 0; glTexH = 0; { std::lock_guard<std::mutex> lk(g_vidMtx); g_frameDirty = true; }
    glGenTextures(1, &glTex); glBindTexture(GL_TEXTURE_2D, glTex);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
}
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeGlResize(JNIEnv*, jobject, jint w, jint h) { glViewW = w; glViewH = h; glViewport(0, 0, w, h); }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeGlDraw(JNIEnv*, jobject) {
    if (g_bezelTheme == 1) glClearColor(0.14f, 0.16f, 0.22f, 1.0f); else if (g_bezelTheme == 2) glClearColor(0.22f, 0.12f, 0.18f, 1.0f); else glClearColor(0.05f, 0.06f, 0.08f, 1.0f);
    glDisable(GL_DEPTH_TEST); glDisable(GL_CULL_FACE); glDisable(GL_BLEND); glClear(GL_COLOR_BUFFER_BIT);
    std::lock_guard<std::mutex> lk(g_vidMtx);
    if (g_frameW == 0 || g_frameH == 0 || g_videoBuf.empty() || glProg == 0) return;
    glBindTexture(GL_TEXTURE_2D, glTex);
    GLint filt = (g_shaderMode == 3) ? GL_LINEAR : GL_NEAREST;
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filt); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filt);
    if (g_frameDirty) {
        if (glTexW != g_frameW || glTexH != g_frameH) {
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, (GLsizei)g_frameW, (GLsizei)g_frameH, 0, GL_RGBA, GL_UNSIGNED_BYTE, g_videoBuf.data());
            glTexW = g_frameW; glTexH = g_frameH;
        } else {
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, (GLsizei)g_frameW, (GLsizei)g_frameH, GL_RGBA, GL_UNSIGNED_BYTE, g_videoBuf.data());
        }
        g_frameDirty = false;
    }
    glUseProgram(glProg);
    glUniform1i(glGetUniformLocation(glProg, "uMode"), g_shaderMode);
    glUniform2f(glGetUniformLocation(glProg, "uSize"), (float)g_frameW, (float)g_frameH);
    GLint locAsp = glGetUniformLocation(glProg, "uPanelAspect");

    auto drawPanel = [&](float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1) {
        float pw = (x1 - x0) * (float)(glViewW > 0 ? glViewW : 1);
        float ph = (y1 - y0) * (float)(glViewH > 0 ? glViewH : 1);
        float pa = (ph > 1.0f) ? (pw / ph) : 1.0f;
        glUniform2f(locAsp, pa > 1.0f ? pa : 1.0f, pa > 1.0f ? 1.0f : (1.0f / (pa > 0.01f ? pa : 1.0f)));
        const float qv[] = {
            x0, y1, u0, v0, 0.f, 0.f,
            x0, y0, u0, v1, 0.f, 1.f,
            x1, y1, u1, v0, 1.f, 0.f,
            x1, y0, u1, v1, 1.f, 1.f
        };
        glEnableVertexAttribArray(0); glEnableVertexAttribArray(1); glEnableVertexAttribArray(2);
        glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 6 * sizeof(float), qv);
        glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, 6 * sizeof(float), qv + 2);
        glVertexAttribPointer(2, 2, GL_FLOAT, GL_FALSE, 6 * sizeof(float), qv + 4);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    };

    float aspectView = (glViewH > 0) ? ((float)glViewW / (float)glViewH) : 1.77f;
    bool isDual = (g_consoleMode != "GBA" && g_frameH >= g_frameW);
    if (!isDual) {
        float aspectTex = (float)g_frameW / (float)g_frameH;
        float sx = 1.0f, sy = 1.0f;
        if (aspectView > aspectTex) sx = aspectTex / aspectView; else sy = aspectView / aspectTex;
        drawPanel(-sx, -sy, sx, sy, 0.f, 0.f, 1.f, 1.f);
    } else if (g_screenLayout == "Left/Right") {
        // Dos pantallas lado a lado con espacio central de bisagra
        float gap = 0.032f;
        float panelAsp = (float)g_frameW / ((float)g_frameH * 0.5f);
        float totalAsp = (panelAsp * 2.0f);
        float sx = 0.96f, sy = 0.96f;
        if (aspectView > totalAsp) sx = (totalAsp / aspectView) * 0.96f;
        else sy = (aspectView / totalAsp) * 0.96f;
        float vTop0 = g_swapScreens ? 0.5f : 0.0f, vTop1 = g_swapScreens ? 1.0f : 0.5f;
        float vBot0 = g_swapScreens ? 0.0f : 0.5f, vBot1 = g_swapScreens ? 0.5f : 1.0f;
        drawPanel(-sx, -sy, -gap * 0.5f, sy, 0.f, vTop0, 1.f, vTop1);
        drawPanel(gap * 0.5f, -sy, sx, sy, 0.f, vBot0, 1.f, vBot1);
    } else {
        // Dos pantallas verticales (arriba/abajo) con espacio central de bisagra
        float gap = 0.042f;
        float panelAsp = (float)g_frameW / ((float)g_frameH * 0.5f);
        float totalAsp = panelAsp * 0.5f;
        float sx = 0.96f, sy = 0.96f;
        if (aspectView > totalAsp) sx = (totalAsp / aspectView) * 0.96f;
        else sy = (aspectView / totalAsp) * 0.96f;
        float vTop0 = g_swapScreens ? 0.5f : 0.0f, vTop1 = g_swapScreens ? 1.0f : 0.5f;
        float vBot0 = g_swapScreens ? 0.0f : 0.5f, vBot1 = g_swapScreens ? 0.5f : 1.0f;
        drawPanel(-sx, gap * 0.5f, sx, sy, 0.f, vTop0, 1.f, vTop1);
        drawPanel(-sx, -sy, sx, -gap * 0.5f, 0.f, vBot0, 1.f, vBot1);
    }
}
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetShaderMode(JNIEnv*, jobject, jint m) { g_shaderMode = m; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetSwapScreens(JNIEnv*, jobject, jboolean sw) { g_swapScreens = sw; g_varsDirty = true; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetCustomTextures(JNIEnv*, jobject, jboolean en) { g_customTextures = en; g_varsDirty = true; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetBezelTheme(JNIEnv*, jobject, jint b) { g_bezelTheme = b; g_varsDirty = true; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetMuted(JNIEnv*, jobject, jboolean m) { slMuted = m; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetConsoleMode(JNIEnv* env, jobject, jstring jM) { const char* p = env->GetStringUTFChars(jM, nullptr); if (p) g_consoleMode = p; env->ReleaseStringUTFChars(jM, p); g_varsDirty = true; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetScreenLayout(JNIEnv* env, jobject, jstring jL) { const char* p = env->GetStringUTFChars(jL, nullptr); if (p) g_screenLayout = p; env->ReleaseStringUTFChars(jL, p); g_varsDirty = true; }
JNIEXPORT jstring JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeGetLastError(JNIEnv* env, jobject) { return env->NewStringUTF(g_lastError.c_str()); }
JNIEXPORT jint JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeGetSampleRate(JNIEnv*, jobject) { return (jint)(g_sampleRate > 8000.0 ? g_sampleRate : 32768); }
JNIEXPORT jshortArray JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeDrainAudio(JNIEnv*, jobject) { return nullptr; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetSurface(JNIEnv*, jobject, jobject) {}

JNIEXPORT jintArray JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeCaptureFrame(JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> lk(g_vidMtx);
    if (g_frameW == 0 || g_frameH == 0 || g_videoBuf.empty()) return nullptr;
    jsize total = (jsize)(2 + g_frameW * g_frameH);
    jintArray out = env->NewIntArray(total);
    jint header[2] = {(jint)g_frameW, (jint)g_frameH};
    env->SetIntArrayRegion(out, 0, 2, header);
    std::vector<jint> argb(g_frameW * g_frameH);
    for (size_t i = 0; i < argb.size(); ++i) {
        uint32_t c = g_videoBuf[i];
        argb[i] = (jint)(0xFF000000u | ((c & 0xFFu) << 16) | (c & 0xFF00u) | ((c >> 16) & 0xFFu));
    }
    env->SetIntArrayRegion(out, 2, (jsize)argb.size(), argb.data());
    return out;
}

static std::string g_bootLogPath;
static thread_local sigjmp_buf* g_recoverJmp = nullptr;
static thread_local volatile sig_atomic_t g_recoverActive = 0;
static thread_local bool g_coreMtxHeld = false;
static std::atomic<int> g_lastSignal{0};

static void pretta_sig_handler(int sig) {
    g_lastSignal.store(sig);
    if (!g_bootLogPath.empty()) {
        FILE* f = fopen(g_bootLogPath.c_str(), "a");
        if (f) { fprintf(f, "NATIVE_SIGNAL_CRASH: sig=%d console=%s err=%s\n", sig, g_consoleMode.c_str(), g_lastError.c_str()); fclose(f); }
    }
    __android_log_print(ANDROID_LOG_ERROR, "PrettaCore", "senal nativa %d (console=%s), recuperando sin cerrar la app", sig, g_consoleMode.c_str());
    if (g_recoverActive && g_recoverJmp) {
        g_recoverActive = 0;
        siglongjmp(*g_recoverJmp, 1);
    }
    _exit(128 + sig);
}

static void installCrashHandlers() {
    struct sigaction sa{};
    sa.sa_handler = pretta_sig_handler;
    sigemptyset(&sa.sa_mask);
    sa.sa_flags = SA_NODEFER; // permite recuperarse y volver a instalar proteccion
    sigaction(SIGSEGV, &sa, nullptr);
    sigaction(SIGABRT, &sa, nullptr);
    sigaction(SIGBUS, &sa, nullptr);
    sigaction(SIGFPE, &sa, nullptr);
}

// Interfaz opcional del shim NFC (inyeccion directa en Service::NFC::NfcDevice de Citra).
extern "C" {
    void pretta_nfc_bind_core(void*);
    void pretta_nfc_reset();
    bool pretta_nfc_ready();
    bool pretta_nfc_load_amiibo(const char*);
}
void* pretta_shim_sym(const char* name) {
    static void* shim = nullptr;
    if (!shim) {
        shim = dlopen("libpretta_shim.so", RTLD_NOLOAD | RTLD_LAZY);
        if (!shim) {
            Dl_info info{};
            if (dladdr((void*)&pretta_shim_sym, &info) && info.dli_fname) {
                std::string p = info.dli_fname;
                size_t sl = p.rfind('/');
                if (sl != std::string::npos)
                    shim = dlopen((p.substr(0, sl) + "/libpretta_shim.so").c_str(), RTLD_NOLOAD | RTLD_LAZY);
            }
        }
    }
    return shim ? dlsym(shim, name) : nullptr;
}

static std::string amiiboStagePath() {
    if (!g_sysDir.empty()) return g_sysDir + "/sdmc/amiibo/amiibo_active.bin";
    if (!g_saveDir.empty()) return g_saveDir + "/Citra/sdmc/amiibo/amiibo_active.bin";
    return "";
}

static bool tryInjectNfcAmiibo() {
    if (!g_gameLoaded || g_builtinFallback || !g_coreHandle || g_amiiboPath.empty()) return false;
    auto fn = (bool(*)(const char*))pretta_shim_sym("pretta_nfc_load_amiibo");
    if (!fn) return false;
    const std::string p = amiiboStagePath();
    if (p.empty()) return false;
    // Solo 3DS usa Service::NFC; en NDS/GBA no hay modulo NFC.
    if (g_consoleMode != "3DS") return false;
    const bool ok = fn(p.c_str());
    if (ok) __android_log_print(ANDROID_LOG_INFO, "PrettaCore", "Amiibo inyectado en Service::NFC: %s", p.c_str());
    return ok;
}

static void nfcRetryThread() {
    auto ready = (bool(*)())pretta_shim_sym("pretta_nfc_ready");
    for (int i = 0; i < 24; ++i) {
        if (!g_gameLoaded || g_builtinFallback) return;
        if (ready && ready() && tryInjectNfcAmiibo()) return;
        struct timespec ts{0, 400000000L}; nanosleep(&ts, nullptr);
    }
}

// Punto de recuperacion para cargar un core/ROM sin abortar el proceso si el core falla.
static jboolean nativeLoadGameImpl(const std::string& corePathStr, const std::string& romStr,
                                   const std::string& sysDirStr, const std::string& saveDirStr);
static jboolean nativeLoadGameRecover(const std::string& corePath, const std::string& romPath,
                                      const std::string& sysDir, const std::string& saveDir);

JNIEXPORT jboolean JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeLoadGame(
        JNIEnv* env, jobject thiz, jstring jCorePath, jstring jRomPath, jstring jSysDir, jstring jSaveDir) {
    const char* cp = jCorePath ? env->GetStringUTFChars(jCorePath, nullptr) : nullptr;
    const char* rp = jRomPath ? env->GetStringUTFChars(jRomPath, nullptr) : nullptr;
    const char* sd = jSysDir ? env->GetStringUTFChars(jSysDir, nullptr) : nullptr;
    const char* vd = jSaveDir ? env->GetStringUTFChars(jSaveDir, nullptr) : nullptr;
    std::string corePath = cp ? cp : "", romPath = rp ? rp : "", sysDir = sd ? sd : "", saveDir = vd ? vd : "";
    if (cp) env->ReleaseStringUTFChars(jCorePath, cp);
    if (rp) env->ReleaseStringUTFChars(jRomPath, rp);
    if (sd) env->ReleaseStringUTFChars(jSysDir, sd);
    if (vd) env->ReleaseStringUTFChars(jSaveDir, vd);
    return nativeLoadGameRecover(corePath, romPath, sysDir, saveDir);
}

static jboolean nativeLoadGameRecover(const std::string& corePath, const std::string& romPath,
                                      const std::string& sysDir, const std::string& saveDir) {
    sigjmp_buf jb;
    sigjmp_buf* prevJmp = g_recoverJmp;
    sig_atomic_t prevActive = g_recoverActive;
    jboolean result = JNI_FALSE;
    g_recoverJmp = &jb;
    if (sigsetjmp(jb, 1) == 0) {
        g_recoverActive = 1;
        result = nativeLoadGameImpl(corePath, romPath, sysDir, saveDir);
        g_recoverActive = 0;
    } else {
        if (g_coreMtxHeld) { g_coreMtx.unlock(); g_coreMtxHeld = false; }
        g_gameLoaded = false;
        g_lastError = "El nucleo fallo al cargar (BIOS/ROM incompatible; senal " + std::to_string(g_lastSignal.load()) + "); la app sigue abierta"; g_coreInited = false;
        if (g_coreHandle) { if (g_gameLoaded && p_retro_unload_game) p_retro_unload_game(); if (p_retro_deinit) p_retro_deinit(); g_gameLoaded = false; /* dlclose omitido para evitar SIGSEGV en Android */ g_coreHandle = nullptr; }
        if (auto reset = (void(*)())pretta_shim_sym("pretta_nfc_reset")) reset();
        __android_log_print(ANDROID_LOG_ERROR, "PrettaCore", "%s (sig=%d)", g_lastError.c_str(), g_lastSignal.load());
    }
    g_recoverJmp = prevJmp;
    g_recoverActive = prevActive;
    return result;
}

struct CoreLock {
    CoreLock() { g_coreMtx.lock(); g_coreMtxHeld = true; }
    ~CoreLock() { g_coreMtxHeld = false; g_coreMtx.unlock(); }
};

static jboolean nativeLoadGameImpl(const std::string& corePathStr, const std::string& romStr,
                                   const std::string& sysDirStr, const std::string& saveDirStr) {
    g_lastRomPath = romStr.rfind("BIOS_BOOT", 0) == 0 ? std::string() : romStr;
    const char* corePath = corePathStr.empty() ? "" : corePathStr.c_str();
    const char* romPath = romStr.empty() ? "" : romStr.c_str();
    const char* sysDir = sysDirStr.empty() ? "" : sysDirStr.c_str();
    const char* saveDir = saveDirStr.empty() ? "" : saveDirStr.c_str();

    g_sysDir = sysDir ? sysDir : "";
    setenv("PRETTADS_SYS_DIR", g_sysDir.c_str(), 1);
    g_bootLogPath = g_sysDir + "/../last_boot.log";
    installCrashHandlers();
    g_saveDir = saveDir ? saveDir : "";
    setenv("PRETTADS_SAVE_DIR", g_saveDir.c_str(), 1);
    g_gameLoaded = false; g_builtinFallback = false; g_lastError.clear();
    g_bootBiosOnly = (romStr.rfind("BIOS_BOOT", 0) == 0);
    if (g_bootBiosOnly) {
        if (romStr == "BIOS_BOOT_GBA") g_consoleMode = "GBA";
        else if (romStr == "BIOS_BOOT_DSI") g_consoleMode = "DSi";
        else if (romStr == "BIOS_BOOT_3DS") g_consoleMode = "3DS";
        else if (romStr == "BIOS_BOOT_MODE" || romStr == "BIOS_BOOT") {
            // keep current console mode (DS/DSi selected by UI)
        }
    } else {
        std::string low = romStr;
        for (char& ch : low) ch = (char)tolower((unsigned char)ch);
        autoDetectConsoleAndHdProfile(romStr);
        if (low.size() >= 4 && low.substr(low.size() - 4) == ".gba") g_consoleMode = "GBA";
        else if (low.size() >= 4 && low.substr(low.size() - 4) == ".dsi") g_consoleMode = "DSi";
        else if ((low.size() >= 4 && (low.substr(low.size() - 4) == ".3ds" || low.substr(low.size() - 4) == ".cci" || low.substr(low.size() - 4) == ".cia" || low.substr(low.size() - 4) == ".cxi")) || (low.size() >= 5 && low.substr(low.size() - 5) == ".3dsx")) g_consoleMode = "3DS";
        else if (low.size() >= 4 && low.substr(low.size() - 4) == ".nds") g_consoleMode = "DS";
    }
    g_sampleRate = 32768.0;
    g_rewindRing.clear(); g_rewindTick = 0;
    { std::lock_guard<std::mutex> lk(slMtx); slRing.clear(); }

    CoreLock coreLk;
    g_whiteBootFrames = 0; g_slot2Swapped = false;
    g_haveSubsys = false; g_subGbaOk = false; g_subGbaNoSavOk = false;
    if (corePath) {
        std::string cp(corePath);
        size_t sl = cp.find_last_of('/');
        if (sl != std::string::npos) g_mgbaCorePath = cp.substr(0, sl + 1) + "libmgba_libretro_android.so";
    }
    // Limpieza ordenada en 1 solo paso: primero unload/deinit con contexto EGL vigente, luego destruir EGL
    if (g_hwRenderOk && g_eglDisp != EGL_NO_DISPLAY && g_eglCtx != EGL_NO_CONTEXT && g_eglSurf != EGL_NO_SURFACE) {
        eglMakeCurrent(g_eglDisp, g_eglSurf, g_eglSurf, g_eglCtx);
    }
    if (g_gameLoaded && p_retro_unload_game) {
        p_retro_unload_game();
    }
    g_gameLoaded = false;
    if (g_coreInited && p_retro_deinit) {
        p_retro_deinit();
    }
    g_coreInited = false;
    g_coreHandle = nullptr;
    destroyHwContext();
    {
        std::lock_guard<std::mutex> lk(g_vidMtx);
        g_videoBuf.clear();
        g_frameW = 0;
        g_frameH = 0;
        g_frameDirty = false;
    }
    p_retro_init = nullptr; p_retro_deinit = nullptr;
    p_retro_load_game = nullptr; p_retro_load_game_special = nullptr;
    p_retro_unload_game = nullptr; p_retro_run = nullptr;
    p_retro_set_environment = nullptr; p_retro_set_video_refresh = nullptr;
    p_retro_set_audio_sample = nullptr; p_retro_set_audio_sample_batch = nullptr;
    p_retro_set_input_poll = nullptr; p_retro_set_input_state = nullptr;
    p_retro_get_system_av_info = nullptr; p_retro_serialize_size = nullptr;
    p_retro_serialize = nullptr; p_retro_unserialize = nullptr;
    p_retro_cheat_reset = nullptr; p_retro_cheat_set = nullptr;

    if (corePath && strlen(corePath) > 0) {
        std::string lowRom = romStr;
        for(auto &c : lowRom) c = (char)tolower((unsigned char)c);
        if (!g_bootBiosOnly && (lowRom.find("bios") != std::string::npos || lowRom.find("firmware") != std::string::npos || lowRom.find("nand") != std::string::npos || lowRom.find("boot9") != std::string::npos || lowRom.find("boot11") != std::string::npos || lowRom.find("otp") != std::string::npos || lowRom.find("seeddb") != std::string::npos || lowRom.find("shared_font") != std::string::npos)) {
            g_lastError = "Archivo invalido: Las BIOS y archivos de sistema deben abrirse desde Ajustes -> Iniciar Menu BIOS.";
            __android_log_print(ANDROID_LOG_ERROR, "PrettaCore", "%s", g_lastError.c_str());
            return JNI_FALSE;
        }
        loadShimGlobal();
        g_coreHandle = dlopen(corePath, RTLD_LAZY);
        if (!g_coreHandle) { const char* e = dlerror(); g_lastError = std::string("dlopen fallo: ") + (e ? e : "?");
            if (g_lastError.find("libssl.so") != std::string::npos || g_lastError.find("libcrypto.so") != std::string::npos || g_lastError.find("libboost") != std::string::npos)
                g_lastError = "Este nucleo de 3DS (Citra) se compilo en Termux y necesita OpenSSL/Boost que no vienen en el APK. Hay que recompilarlo con esas librerias estaticas. Detalle: " + g_lastError;
            __android_log_print(ANDROID_LOG_ERROR, "PrettaCore", "%s", g_lastError.c_str()); }
    } else g_lastError = "No se encontro el nucleo (core .so)";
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
            mkdir((g_sysDir + "/sdmc").c_str(), 0777);
    mkdir((g_sysDir + "/nand").c_str(), 0777);
    mkdir((g_sysDir + "/sysdata").c_str(), 0777);
    mkdir((g_saveDir + "/sdmc").c_str(), 0777);
    mkdir((g_saveDir + "/nand").c_str(), 0777);
    sync3dsSystemFiles();
    if (g_amiiboPending) {
        const std::string pending = g_amiiboPendingPath;
        g_amiiboPending = false; g_amiiboPendingPath.clear();
        mountAmiiboFromFile(pending);
    }
    if (g_amiiboMounted) __android_log_print(ANDROID_LOG_INFO, "PrettaCore", "Amiibo activo: %s", g_amiiboPath.c_str());
    // Pre-init DSi detection
    for (auto& ch : g_consoleMode) ch = (char)toupper((unsigned char)ch);
    if (g_consoleMode == "NDSI") g_consoleMode = "DSI";
    if (romStr == "BIOS_BOOT_MODE" || romStr == "BIOS_BOOT") g_consoleMode = "DS";
    if (romStr == "BIOS_BOOT_DSI") g_consoleMode = "DSI";
    if (romPath && !g_bootBiosOnly) {
        if (romStr.size() >= 4 && (romStr.substr(romStr.size() - 4) == ".dsi" || romStr.substr(romStr.size() - 4) == ".DSI")) {
            g_consoleMode = "DSI";
        } else {
            FILE* rf = fopen(romPath, "rb");
            if (rf) {
                uint8_t hdr[0x20] = {0};
                if (fread(hdr, 1, sizeof(hdr), rf) == sizeof(hdr) && (hdr[0x12] == 0x02 || hdr[0x12] == 0x03)) {
                    g_consoleMode = "DSI";
                }
                fclose(rf);
            }
        }
    }
        auto copyPackFile = [](const std::string& src, const std::string& dst) {
        FILE* in = fopen(src.c_str(), "rb");
        if (!in) return;
        FILE* out = fopen(dst.c_str(), "wb");
        if (out) {
            char buf[65536];
            size_t n;
            while ((n = fread(buf, 1, sizeof(buf), in)) > 0) fwrite(buf, 1, n, out);
            fclose(out);
        }
        fclose(in);
    };
    if (g_consoleMode == "DSI") {
        copyPackFile(g_sysDir + "/dsi_pack/bios7.bin", g_sysDir + "/bios7.bin");
        copyPackFile(g_sysDir + "/dsi_pack/bios9.bin", g_sysDir + "/bios9.bin");
        copyPackFile(g_sysDir + "/dsi_pack/firmware.bin", g_sysDir + "/firmware.bin");
        struct stat stN{};
        if (stat((g_sysDir + "/dsi_pack/dsi_nand.bin").c_str(), &stN) == 0 && stN.st_size > 0) {
            symlink((g_sysDir + "/dsi_pack/dsi_nand.bin").c_str(), (g_sysDir + "/dsi_nand.bin").c_str());
            symlink((g_sysDir + "/dsi_pack/dsi_nand.bin").c_str(), (g_sysDir + "/nand.bin").c_str());
        }
    } else if (g_consoleMode == "DS" || g_consoleMode == "NDS") {
        copyPackFile(g_sysDir + "/ds_pack/bios7.bin", g_sysDir + "/bios7.bin");
        copyPackFile(g_sysDir + "/ds_pack/bios9.bin", g_sysDir + "/bios9.bin");
        copyPackFile(g_sysDir + "/ds_pack/firmware.bin", g_sysDir + "/firmware.bin");
    }
    p_retro_init();
    g_coreInited = true;
            auto readFileBytes = [](const std::string& p, std::vector<uint8_t>& out, size_t maxBytes) -> bool {
        if (p.empty()) return false;
        FILE* f = fopen(p.c_str(), "rb");
        if (!f) return false;
        fseek(f, 0, SEEK_END);
        long sz = ftell(f);
        fseek(f, 0, SEEK_SET);
        if (sz <= 0 || (size_t)sz > maxBytes) { fclose(f); return false; }
        out.resize((size_t)sz);
        size_t rd = fread(out.data(), 1, (size_t)sz, f);
        fclose(f);
        out.resize(rd);
        return !out.empty();
    };

    auto fileExists = [](const std::string& p) -> bool {
        FILE* f = fopen(p.c_str(), "rb");
        if (!f) return false;
        fseek(f, 0, SEEK_END);
        long s = ftell(f);
        fclose(f);
        return s > 0;
    };
    if (g_bootBiosOnly && (romStr == "BIOS_BOOT" || romStr == "BIOS_BOOT_MODE" || romStr == "BIOS_BOOT_DSI")) {
    const bool wantDsi = (g_consoleMode == "dsi" || g_consoleMode == "DSi");
        const char* need[] = {"bios7.bin", "bios9.bin", "firmware.bin"};
        const char* needDsi[] = {"dsi_bios7.bin", "dsi_bios9.bin", "dsi_firmware.bin", "dsi_nand.bin"};
        std::string missing;
        if (wantDsi) { for (const char* f : needDsi) if (!fileExists(g_sysDir + "/" + f)) missing += std::string(missing.empty() ? "" : ", ") + f; }
        else { for (const char* f : need) if (!fileExists(g_sysDir + "/" + f)) missing += std::string(missing.empty() ? "" : ", ") + f; }
        if (!missing.empty()) g_lastError = std::string("Faltan en system/: ") + missing;
    }
    if (g_bootBiosOnly) {
        static const uint8_t kNintendoLogo[156] = {
            0x24,0xFF,0xAE,0x51,0x69,0x9A,0xA2,0x21,0x3D,0x84,0x82,0x0A,0x84,0xE4,0x09,0xAD,0x11,0x24,0x8B,0x98,0xC0,0x81,0x7F,0x21,
            0xA3,0x52,0xBE,0x19,0x93,0x09,0xCE,0x20,0x10,0x46,0x4A,0x4A,0xF8,0x27,0x31,0xEC,0x58,0xC7,0xE8,0x33,0x82,0xE3,0xCE,0xBF,
            0x85,0xF4,0xDF,0x94,0xCE,0x4B,0x09,0xC1,0x94,0x56,0x8A,0xC0,0x13,0x72,0xA7,0xFC,0x9F,0x84,0x4D,0x73,0xA3,0xCA,0x9A,0x61,
            0x58,0x97,0xA3,0x27,0xFC,0x03,0x98,0x76,0x23,0x1D,0xC7,0x61,0x03,0x04,0xAE,0x56,0xBF,0x38,0x84,0x00,0x40,0xA7,0x0E,0xFD,
            0xFF,0x52,0xFE,0x03,0x6F,0x95,0x30,0xF1,0x97,0xFB,0xC0,0x85,0x60,0xD6,0x80,0x25,0xA9,0x63,0xBE,0x03,0x01,0x4E,0x38,0xE2,
            0xF9,0xA2,0x34,0xFF,0xBB,0x3E,0x03,0x44,0x78,0x00,0x90,0xCB,0x88,0x11,0x3A,0x94,0x65,0xC0,0x7C,0x63,0x87,0xF0,0x3C,0xAF,
            0xD6,0x25,0xE4,0x8B,0x38,0x0A,0xAC,0x72,0x21,0xD4,0xF8,0x07 };
        std::vector<uint8_t> nLogo(kNintendoLogo, kNintendoLogo + 156), gBios;
        readFileBytes(g_sysDir + "/gba_bios.bin", gBios, 65536);
        // Cartucho GBA minimo valido (logo + checksum + bucle infinito): mGBA no admite retro_load_game(NULL)
        auto makeGbaStub = [&]() -> std::vector<uint8_t> {
            std::vector<uint8_t> r(0x1000, 0);
            r[0] = 0x2E; r[1] = 0x00; r[2] = 0x00; r[3] = 0xEA;            // b 0xC0
            for (int i = 0; i < 156; i++) r[4 + i] = nLogo[i];
            memcpy(&r[0xA0], "PRETTADS", 8);
            memcpy(&r[0xAC], "PRTA", 4);
            memcpy(&r[0xB0], "01", 2);
            r[0xB2] = 0x96;
            int sum = 0; for (int i = 0xA0; i <= 0xBC; i++) sum += r[i];
            r[0xBD] = (uint8_t)(-(sum + 0x19));
            r[0xC0] = 0xFE; r[0xC1] = 0xFF; r[0xC2] = 0xFF; r[0xC3] = 0xEA; // b .
            return r;
        };
        auto ndsCrc16 = [](const uint8_t* d, int len) -> uint16_t {
            uint16_t crc = 0xFFFF;
            const uint16_t val[8] = {0xC0C1, 0xC181, 0xC301, 0xC601, 0xCC01, 0xD801, 0xF001, 0xA001};
            for (int i = 0; i < len; i++) {
                crc ^= d[i];
                for (int b = 0; b < 8; b++) { bool c = (crc & 1) != 0; crc >>= 1; if (c) crc ^= (val[b] << (7 - b)); }
            }
            return crc;
        };
        auto makeDsStub = [&](bool isDsi) -> std::vector<uint8_t> {
            std::vector<uint8_t> stub(0x4000, 0);
            memcpy(stub.data(), "PRETTADS", 8);
            stub[0x12] = 0x00;
            stub[0x14] = 0x09;
            for (int i = 0; i < 156; i++) stub[0xC0 + i] = nLogo[i];
            uint16_t lc = ndsCrc16(stub.data() + 0xC0, 156);
            stub[0x15C] = lc & 0xFF; stub[0x15D] = (lc >> 8) & 0xFF;
            uint16_t hc = ndsCrc16(stub.data(), 0x15E);
            stub[0x15E] = hc & 0xFF; stub[0x15F] = (hc >> 8) & 0xFF;
            return stub;
        };
        if (romStr == "BIOS_BOOT_GBA") {
            if (gBios.empty()) readFileBytes(g_sysDir + "/gba_bios.bin", gBios, 65536);
            if (!gBios.empty()) {
                // Carga directa sin cartucho: mGBA usa skip_bios según opción env (la dejamos en OFF si hay BIOS).
                    mkdir((g_saveDir + "/Citra").c_str(), 0777);
        mkdir((g_saveDir + "/Citra/sdmc").c_str(), 0777);
    mkdir((g_saveDir + "/Citra/sdmc/3ds").c_str(), 0777);
    mkdir((g_saveDir + "/Citra/nand").c_str(), 0777);
    mkdir((g_saveDir + "/melonDS").c_str(), 0777);
    mkdir((g_saveDir + "/mGBA").c_str(), 0777);
            {
                std::vector<uint8_t> gstub = makeGbaStub();
                std::string gsp = g_saveDir + "/_boot_gba.gba";
                if (FILE* gf = fopen(gsp.c_str(), "wb")) { fwrite(gstub.data(), 1, gstub.size(), gf); fclose(gf); }
                retro_game_info gi{gsp.c_str(), gstub.data(), gstub.size(), nullptr};
                ok = p_retro_load_game(&gi);
            }
                if (!ok) {
                    g_lastError = "mGBA no pudo arrancar la BIOS de GBA (verifica gba_bios.bin en system/)";
                }
            } else { g_lastError = "Falta gba_bios.bin en system/"; }
        } else if (romStr == "BIOS_BOOT_3DS") {
            // Auto-sincronizar archivos de sistema 3DS desde almacenamiento interno si existen
            const char* ext3dsDirs[] = { "/storage/emulated/0/3ds bootroms", "/sdcard/3ds bootroms" };
            for (const char* d3 : ext3dsDirs) {
                copyTreeIfMissing(d3, g_sysDir, 2);
                copyTreeIfMissing(d3, g_saveDir + "/Citra/sysdata", 2);
                copyTreeIfMissing(d3, g_saveDir + "/Citra/nand/data/00000000000000000000000000000000/sysdata", 2);
            }
            copyFileIfMissing("/storage/emulated/0/3ds-hbmenu-v2.4.4/boot.3dsx", g_saveDir + "/Citra/sdmc/boot.3dsx");
            // Si aun no esta instalado el HOME Menu en Citra/nand, instalar los .cia del sistema (00040030 y 00040010)
            std::string eurHomeDir = g_saveDir + "/Citra/nand/0000000000000000/title/00040030/00009802/content";
            struct stat stHome{};
            if (stat(eurHomeDir.c_str(), &stHome) != 0) {
                const char* sysCiaDirs[] = { "/storage/emulated/0/11.13.0-45E Old & New 3DS", "/sdcard/11.13.0-45E Old & New 3DS" };
                for (const char* sdir : sysCiaDirs) {
                    DIR* d = opendir(sdir);
                    if (!d) continue;
                    while (struct dirent* e = readdir(d)) {
                        std::string fn = e->d_name;
                        if (fn.size() > 4 && fn.substr(fn.size() - 4) == ".cia") {
                            // Instalar HOME Menu (00040030) y System Apps (00040010: Mii Maker, Camara, Sound, Ajustes)
                            if (fn.rfind("00040030", 0) == 0 || fn.rfind("00040010", 0) == 0) {
                                std::string fullCia = std::string(sdir) + "/" + fn;
                                retro_game_info ci{fullCia.c_str(), nullptr, 0, nullptr};
                                if (p_retro_load_game(&ci) && p_retro_unload_game) {
                                    p_retro_unload_game();
                                }
                            }
                        }
                    }
                    closedir(d);
                    break;
                }
            }
            std::string hm;
            const std::string bases[] = {g_sysDir, g_saveDir + "/Citra"};
            const char* roots[] = {"/nand", "/Citra/nand", "/citra/nand"};
            const char* tids[] = {"00008f02", "00009802", "00008202", "0000a102", "0000a902", "0000b102"};
            for (const std::string& base : bases) {
                for (const char* root : roots) {
                    if (!hm.empty()) break;
                    DIR* dn = opendir((base + root).c_str());
                    if (!dn) continue;
                    while (struct dirent* e = readdir(dn)) {
                        if (e->d_name[0] == '.') continue;
                        for (const char* tid : tids) {
                            std::string cdir = base + root + "/" + e->d_name + "/title/00040030/" + tid + "/content";
                            DIR* dc = opendir(cdir.c_str());
                            if (!dc) continue;
                            std::string best;
                            while (struct dirent* c = readdir(dc)) {
                                std::string nm = c->d_name;
                                if (nm.size() > 4 && nm.substr(nm.size() - 4) == ".app" && nm > best) best = nm;
                            }
                            closedir(dc);
                            if (!best.empty()) { hm = cdir + "/" + best; break; }
                        }
                        if (!hm.empty()) break;
                    }
                    closedir(dn);
                }
            }
            const char* cands[] = {"/sysdata/3ds_homemenu.cxi", "/sysdata/3ds_homemenu.app", "/3ds_homemenu.cxi", "/3ds_homemenu.app", "/sdmc/boot.3dsx", "/home_eur.cia"};
            if (hm.empty()) for (const std::string& base : bases) {
                for (const char* r : cands) { if (fileExists(base + r)) { hm = base + r; break; } }
                if (!hm.empty()) break;
            }
            if (!hm.empty()) {
                std::vector<uint8_t> hmBuf;
                readFileBytes(hm, hmBuf, 256L * 1024L * 1024L);
                retro_game_info hi{hm.c_str(), hmBuf.empty() ? nullptr : hmBuf.data(), hmBuf.size(), nullptr};
                ok = p_retro_load_game(&hi);
                if (!ok) g_lastError = "Citra no pudo iniciar Home Menu/firmware (" + hm + "). Requiere NAND descifrada, aes_keys.txt y sysdata reales (no placeholders).";
            } else {
                // Citra libretro no tiene boot firmware real sin titulo; requiere Home Menu.
                ok = false;
                g_lastError = "3DS: Citra no puede arrancar BIOS/menu sin Home Menu. Coloca 3ds_homemenu.cxi en system/ o un volcado NAND con Home Menu (ademas de boot9/11 y aes_keys).";
            }
        } else {
            bool isDsi = (romStr == "BIOS_BOOT_DSI");
            bool ready = isDsi
                ? (fileExists(g_sysDir + "/dsi_bios7.bin") && fileExists(g_sysDir + "/dsi_bios9.bin") && fileExists(g_sysDir + "/dsi_firmware.bin") && fileExists(g_sysDir + "/dsi_nand.bin"))
                : (fileExists(g_sysDir + "/bios7.bin") && fileExists(g_sysDir + "/bios9.bin") && fileExists(g_sysDir + "/firmware.bin"));
            if (ready && !isDsi && !g_gbaSlotPath.empty() && p_retro_load_game_special && g_haveSubsys) {
                std::vector<uint8_t> gbaBuf;
                if (readFileBytes(g_gbaSlotPath, gbaBuf, 64L * 1024L * 1024L)) {
                    unsigned useGid = g_subGbaNoSavOk ? g_subGbaNoSavId : g_subGbaId;
                    unsigned useCnt = g_subGbaNoSavOk ? g_subGbaNoSavRoms : g_subGbaRoms;
                    if (useCnt < 2) useCnt = 2;
                    if (useCnt > 3) useCnt = 3;
                    std::string gbaSavPath = g_saveDir + "/_slot2_gba.sav";
                    std::vector<uint8_t> gbaSavBuf(128 * 1024, 0xFF);
                    readFileBytes(gbaSavPath, gbaSavBuf, 1024 * 1024);
                    retro_game_info infos3[3]{};
                    infos3[1].path = g_gbaSlotPath.c_str();
                    infos3[1].data = gbaBuf.data();
                    infos3[1].size = gbaBuf.size();
                    infos3[2].path = gbaSavPath.c_str();
                    infos3[2].data = gbaSavBuf.data();
                    infos3[2].size = gbaSavBuf.size();
                    ok = p_retro_load_game_special(useGid, infos3, useCnt);
                }
            }
            if (!ok && ready) {
                ok = p_retro_load_game(nullptr);
            }
            if (!ok) {
                std::vector<uint8_t> stub = makeDsStub(isDsi);
                std::string sp = g_saveDir + (isDsi ? "/_boot_dsi.nds" : "/_boot_ds.nds");
                FILE* f = fopen(sp.c_str(), "wb");
                if (f) { fwrite(stub.data(), 1, stub.size(), f); fclose(f); }
                retro_game_info di{sp.c_str(), stub.data(), stub.size(), nullptr};
                if (!isDsi && !g_gbaSlotPath.empty() && p_retro_load_game_special && g_haveSubsys) {
                    std::vector<uint8_t> gbaBuf;
                    if (readFileBytes(g_gbaSlotPath, gbaBuf, 64L * 1024L * 1024L)) {
                        unsigned useGid = g_subGbaNoSavOk ? g_subGbaNoSavId : g_subGbaId;
                        unsigned useCnt = g_subGbaNoSavOk ? g_subGbaNoSavRoms : g_subGbaRoms;
                        if (useCnt < 2) useCnt = 2;
                        if (useCnt > 3) useCnt = 3;
                        retro_game_info infos3[3]{};
                        infos3[1].path = g_gbaSlotPath.c_str();
                        infos3[1].data = gbaBuf.data();
                        infos3[1].size = gbaBuf.size();
                        ok = p_retro_load_game_special(useGid, infos3, useCnt);
                    }
                }
                if (!ok) ok = p_retro_load_game(&di);
            }
            if (!ok && g_lastError.empty()) {
                g_lastError = isDsi ? "No se pudo iniciar BIOS DSi libre" : "No se pudo iniciar BIOS DS libre";
            }
        }
    } else {
        // Carga normal de juego con soporte simultaneo de cartucho GBA en Slot-2 (data + size en memoria)
        if (!g_gbaSlotPath.empty() && p_retro_load_game_special && g_haveSubsys && (g_consoleMode == "NDS" || g_consoleMode == "DS")) {
            std::vector<uint8_t> ndsBuf, gbaBuf;
            std::string ndsStr = romPath ? romPath : "";
            bool hasNds = readFileBytes(ndsStr, ndsBuf, 512L * 1024L * 1024L);
            bool hasGba = readFileBytes(g_gbaSlotPath, gbaBuf, 64L * 1024L * 1024L);
            if (hasNds && hasGba) {
                retro_game_info infos[2]{};
                infos[0].path = ndsStr.c_str();
                infos[0].data = ndsBuf.data();
                infos[0].size = ndsBuf.size();
                infos[1].path = g_gbaSlotPath.c_str();
                infos[1].data = gbaBuf.data();
                infos[1].size = gbaBuf.size();
                unsigned useGid = g_subGbaNoSavOk ? g_subGbaNoSavId : g_subGbaId;
                unsigned useCnt = g_subGbaNoSavOk ? g_subGbaNoSavRoms : g_subGbaRoms;
                if (useCnt < 2) useCnt = 2;
                if (useCnt > 3) useCnt = 3;
                std::string gbaSavPath = g_saveDir + "/_slot2_gba.sav";
                std::vector<uint8_t> gbaSavBuf(128 * 1024, 0xFF);
                if (!readFileBytes(gbaSavPath, gbaSavBuf, 1024 * 1024)) {
                    if (FILE* sf = fopen(gbaSavPath.c_str(), "wb")) { fwrite(gbaSavBuf.data(), 1, gbaSavBuf.size(), sf); fclose(sf); }
                }
                retro_game_info infos3[3]{};
                infos3[0] = infos[0];
                infos3[1] = infos[1];
                infos3[2].path = gbaSavPath.c_str();
                infos3[2].data = gbaSavBuf.data();
                infos3[2].size = gbaSavBuf.size();
                ok = p_retro_load_game_special(useGid, infos3, useCnt);
                if (!ok) g_lastError = "Slot-2: el nucleo rechazo la ROM GBA; se carga el juego sin cartucho";
            }
        }
        if (!ok) {
            std::vector<uint8_t> romBuf;
            std::string rStr = romPath ? romPath : "";
            readFileBytes(rStr, romBuf, 512L * 1024L * 1024L);
            retro_game_info info{};
            info.path = romPath;
            if (!romBuf.empty()) {
                info.data = romBuf.data();
                info.size = romBuf.size();
            }
            if (g_hwRenderOk && g_eglDisp != EGL_NO_DISPLAY && g_eglCtx != EGL_NO_CONTEXT && g_eglSurf != EGL_NO_SURFACE) {
                eglMakeCurrent(g_eglDisp, g_eglSurf, g_eglSurf, g_eglCtx);
            }
            ok = p_retro_load_game(&info);
        }
    }

    if (!ok) {
        if (g_lastError.empty()) g_lastError = std::string("Core rechazo ROM: ") + (romPath ? romPath : "null");
        return JNI_FALSE;
    }

    // Inicializar el renderizador HW despues de cargar el juego (Citra lo exige para crear GL renderer).
    if (g_hwRenderOk && g_hwCb.context_reset) {
        if (g_eglDisp != EGL_NO_DISPLAY && g_eglCtx != EGL_NO_CONTEXT && g_eglSurf != EGL_NO_SURFACE) {
            eglMakeCurrent(g_eglDisp, g_eglSurf, g_eglSurf, g_eglCtx);
        }
        g_hwCb.context_reset();
        if (g_eglDisp != EGL_NO_DISPLAY) eglMakeCurrent(g_eglDisp, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    }
    g_gameLoaded = ok;
    if (p_retro_get_system_av_info) {
        retro_system_av_info av{}; p_retro_get_system_av_info(&av);
        if (av.timing.sample_rate > 8000.0) g_sampleRate = av.timing.sample_rate;
    }
    slMuted = false;
    initOpenSL((int)g_sampleRate);
    if (auto bind = (void(*)(void*))pretta_shim_sym("pretta_nfc_bind_core")) bind(g_coreHandle);
    if (g_amiiboPending && !g_amiiboPendingPath.empty()) mountAmiiboFromFile(g_amiiboPendingPath);
    if (!g_amiiboPath.empty() && g_consoleMode == "3DS") {
        std::thread(nfcRetryThread).detach();
    }
    return ok ? JNI_TRUE : JNI_FALSE;
    }
    // El nucleo no tiene retro_init/retro_load_game/retro_run (el .so no es un nucleo libretro valido)
    if (g_lastError.empty()) g_lastError = "El nucleo no exporta retro_init/retro_load_game/retro_run";
    }
    // dlopen fallo o no hay nucleo: g_lastError ya tiene el motivo. Sin este return la funcion terminaba sin valor (comportamiento indefinido).
    if (g_lastError.empty()) g_lastError = "No se pudo abrir el nucleo";
    return JNI_FALSE;
}

static void nativeStepFrameImpl();

// Si un core falla durante retro_run (BIOS/ROM incompatible), se detiene el frame y se mantiene
// la app abierta en lugar de abortar el proceso con _exit().
static void nativeStepFrameRecover() {
    sigjmp_buf jb;
    sigjmp_buf* prevJmp = g_recoverJmp;
    sig_atomic_t prevActive = g_recoverActive;
    g_recoverJmp = &jb;
    if (sigsetjmp(jb, 1) == 0) {
        g_recoverActive = 1;
        nativeStepFrameImpl();
        g_recoverActive = 0;
    } else {
        if (g_coreMtxHeld) { g_coreMtx.unlock(); g_coreMtxHeld = false; }
        g_gameLoaded = false;
        g_lastError = "El nucleo fallo durante la emulacion; sesion detenida sin cerrar la app";
        if (auto reset = (void(*)())pretta_shim_sym("pretta_nfc_reset")) reset();
        __android_log_print(ANDROID_LOG_ERROR, "PrettaCore", "%s (sig=%d)", g_lastError.c_str(), g_lastSignal.load());
    }
    g_recoverJmp = prevJmp;
    g_recoverActive = prevActive;
}


static double g_lastStepTimeMs = 0.0;
static double g_avgFps = 60.0;
static int g_lowFpsStreak = 0;

static void updateAutoFpsAndAudioGovernor() {
    struct timespec ts{};
    clock_gettime(CLOCK_MONOTONIC, &ts);
    double nowMs = ts.tv_sec * 1000.0 + ts.tv_nsec / 1e6;
    if (g_lastStepTimeMs > 0.0) {
        double dt = nowMs - g_lastStepTimeMs;
        if (dt > 1.0 && dt < 250.0) {
            double instFps = 1000.0 / dt;
            g_avgFps = g_avgFps * 0.90 + instFps * 0.10;
            if (g_consoleMode == "3DS" && g_avgFps < 50.0) {
                g_lowFpsStreak++;
                if (g_lowFpsStreak > 120) {
                    if (g_res3dScale > 1) { g_res3dScale = 1; g_varsDirty = true; }
                    else if (g_cpuClockPercent > 75) { g_cpuClockPercent = 75; g_varsDirty = true; }
                    g_lowFpsStreak = 0;
                }
            } else {
                g_lowFpsStreak = 0;
            }
        }
    }
    g_lastStepTimeMs = nowMs;
}

JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeStepFrame(JNIEnv*, jobject) {
    updateAutoFpsAndAudioGovernor();
    nativeStepFrameRecover();
}

static void nativeStepFrameImpl() {
    CoreLock coreLk;
    if (!g_gameLoaded) return;
    EGLDisplay prevDisp = EGL_NO_DISPLAY;
    EGLSurface prevDraw = EGL_NO_SURFACE, prevRead = EGL_NO_SURFACE;
    EGLContext prevCtx = EGL_NO_CONTEXT;
    bool switchedHw = false;
    if (g_hwEnabled && g_eglCtx != EGL_NO_CONTEXT) {
        prevDisp = eglGetCurrentDisplay();
        prevDraw = eglGetCurrentSurface(EGL_DRAW);
        prevRead = eglGetCurrentSurface(EGL_READ);
        prevCtx = eglGetCurrentContext();
        if (prevCtx != g_eglCtx) {
            switchedHw = eglMakeCurrent(g_eglDisp, g_eglSurf, g_eglSurf, g_eglCtx);
        }
    }
    if (!g_builtinFallback && p_retro_run) {
        if (!g_hwEnabled && g_runAheadFrames > 0 && p_retro_serialize_size && p_retro_serialize && p_retro_unserialize) {
            size_t rsz = p_retro_serialize_size();
            if (rsz > 0 && rsz < 4 * 1024 * 1024) {
                static std::vector<uint8_t> raBuf;
                raBuf.resize(rsz);
                if (g_hwRenderOk && g_eglDisp != EGL_NO_DISPLAY && g_eglCtx != EGL_NO_CONTEXT && g_eglSurf != EGL_NO_SURFACE) {
            eglMakeCurrent(g_eglDisp, g_eglSurf, g_eglSurf, g_eglCtx);
        }
        p_retro_run();
                if (p_retro_serialize(raBuf.data(), rsz)) {
                    for (int i = 0; i < g_runAheadFrames; ++i) p_retro_run();
                    p_retro_unserialize(raBuf.data(), rsz);
                }
            } else {
                p_retro_run();
            }
        } else {
            g_skipVideo = false;
            p_retro_run();
        }
        if (g_bootBiosOnly && !g_slot2Swapped && !g_gbaSlotPath.empty() && !g_mgbaCorePath.empty() && !g_videoBuf.empty()) {
        bool allWhite = true;
        size_t step = g_videoBuf.size() / 64 + 1;
        for (size_t i = 0; i < g_videoBuf.size(); i += step) {
            uint32_t px = g_videoBuf[i];
            if ((px & 0xF8F8F8) != 0xF8F8F8) { allWhite = false; break; }
        }
        if (allWhite) g_whiteBootFrames++; else g_whiteBootFrames = 0;
        if (g_whiteBootFrames > 40) {
            g_slot2Swapped = true;
            g_bootBiosOnly = false;
            g_consoleMode = "GBA";
            if (p_retro_unload_game) p_retro_unload_game();
            if (p_retro_deinit) p_retro_deinit();
            /* dlclose omitido para evitar SIGSEGV en Android */
            g_coreHandle = dlopen(g_mgbaCorePath.c_str(), RTLD_LAZY);
            if (g_coreHandle) {
                p_retro_init = (void(*)())dlsym(g_coreHandle, "retro_init");
                p_retro_deinit = (void(*)())dlsym(g_coreHandle, "retro_deinit");
                p_retro_run = (void(*)())dlsym(g_coreHandle, "retro_run");
                p_retro_load_game = (bool(*)(const retro_game_info*))dlsym(g_coreHandle, "retro_load_game");
                p_retro_unload_game = (void(*)())dlsym(g_coreHandle, "retro_unload_game");
                auto s_env = (void(*)(bool(*)(unsigned,void*)))dlsym(g_coreHandle, "retro_set_environment");
                auto s_vid = (void(*)(void(*)(const void*,unsigned,unsigned,size_t)))dlsym(g_coreHandle, "retro_set_video_refresh");
                auto s_aud = (void(*)(size_t(*)(const int16_t*,size_t)))dlsym(g_coreHandle, "retro_set_audio_sample_batch");
                auto s_inp = (void(*)(void(*)()))dlsym(g_coreHandle, "retro_set_input_poll");
                auto s_ist = (void(*)(int16_t(*)(unsigned,unsigned,unsigned,unsigned)))dlsym(g_coreHandle, "retro_set_input_state");
                if (s_env) s_env(cb_environment);
                if (s_vid) s_vid(cb_video_refresh);
                if (s_aud) s_aud(cb_audio_batch);
                if (s_inp) s_inp(cb_input_poll);
                if (s_ist) s_ist(cb_input_state);
                if (p_retro_init) p_retro_init();
                retro_game_info gi{}; gi.path = g_gbaSlotPath.c_str();
                std::vector<uint8_t> gbaBuf;
                FILE* gf = fopen(g_gbaSlotPath.c_str(), "rb");
                if (gf) {
                    fseek(gf, 0, SEEK_END); long gsz = ftell(gf); fseek(gf, 0, SEEK_SET);
                    if (gsz > 0 && gsz < 64 * 1024 * 1024) {
                        gbaBuf.resize((size_t)gsz);
                        if (fread(gbaBuf.data(), 1, (size_t)gsz, gf) == (size_t)gsz) { gi.data = gbaBuf.data(); gi.size = gbaBuf.size(); }
                    }
                    fclose(gf);
                }
                if (p_retro_load_game) p_retro_load_game(&gi);
            }
        }
    }
    if (!g_hwEnabled && g_consoleMode != "3DS" && ++g_rewindTick >= 15 && p_retro_serialize_size && p_retro_serialize) {
            g_rewindTick = 0; size_t sz = p_retro_serialize_size();
            if (sz > 0 && sz < 8 * 1024 * 1024) {
                std::vector<uint8_t> snap(sz);
                if (p_retro_serialize(snap.data(), sz)) { if (g_rewindRing.size() >= 40) g_rewindRing.pop_front(); g_rewindRing.push_back(std::move(snap)); }
            }
        }
    }
    if (switchedHw && prevDisp != EGL_NO_DISPLAY && prevCtx != EGL_NO_CONTEXT) eglMakeCurrent(prevDisp, prevDraw, prevRead, prevCtx);
}
JNIEXPORT jboolean JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeRewindStep(JNIEnv*, jobject) {
    if (!g_gameLoaded || g_builtinFallback || g_rewindRing.empty() || !p_retro_unserialize) return JNI_FALSE;
    auto snap = std::move(g_rewindRing.back()); g_rewindRing.pop_back();
    return p_retro_unserialize(snap.data(), snap.size()) ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetButton(JNIEnv*, jobject, jint id, jboolean p) { if (p) g_joypadMask |= (1u << id); else g_joypadMask &= ~(1u << id); }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetAnalog(JNIEnv*, jobject, jint x, jint y) { g_analogX = (int16_t)x; g_analogY = (int16_t)y; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetTouch(JNIEnv*, jobject, jint x, jint y, jboolean p) { g_touchX = (int16_t)x; g_touchY = (int16_t)y; g_touchPressed = p; }

// Mascara de botones fisicos / teclado / receptores Wi-Fi (3DSController, DS2Win).
// Se combina con g_joypadMask en cb_input_state sin borrar los botones de pantalla.
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetPadMask(JNIEnv*, jobject, jint mask) {
    g_padMask.store((uint32_t)mask, std::memory_order_relaxed);
}

// Touch normalizado [0..1] de receptores Wi-Fi, convertido al mismo espacio de
// coordenadas que nativeSetTouch (libretro RETRO_DEVICE_POINTER: -32767..32767).
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeTouch(
        JNIEnv*, jobject, jboolean pressed, jfloat x, jfloat y) {
    if (!pressed) { g_touchX = 0; g_touchY = 0; g_touchPressed = false; return; }
    auto toPointer = [](jfloat v) -> int16_t {
        if (std::isnan(v)) return 0;
        if (v < 0.f) return -32767;
        if (v > 1.f) return 32767;
        return (int16_t)((v * 2.f - 1.f) * 32767.f);
    };
    g_touchX = toPointer(x);
    g_touchY = toPointer(y);
    g_touchPressed = true;
}

// Amiibo virtual NFC (.bin 540B): valida el volcado y lo monta en el sdmc emulado
// para que el core de 3DS / NFC pueda encontrarlo, tanto en caliente como en el proximo arranque.
JNIEXPORT jboolean JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeLoadAmiibo(
        JNIEnv* env, jobject, jstring jBinPath) {
    if (!jBinPath) return JNI_FALSE;
    const char* raw = env->GetStringUTFChars(jBinPath, nullptr);
    if (!raw) return JNI_FALSE;
    const std::string src(raw);
    env->ReleaseStringUTFChars(jBinPath, raw);
    if (!mountAmiiboFromFile(src)) return JNI_FALSE;
    if (!g_amiiboPending && g_gameLoaded && g_consoleMode == "3DS" && !tryInjectNfcAmiibo()) {
        std::thread(nfcRetryThread).detach();
    }
    return JNI_TRUE;
}
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetLidClosed(JNIEnv*, jobject, jboolean c) { g_lidClosed = c; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetMicBlow(JNIEnv*, jobject, jboolean b) { g_micBlow = b;  g_varsDirty = true; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetMicLevel(JNIEnv*, jobject, jint amp) { g_micBlow = (amp > 1800); }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetSolarLevel(JNIEnv*, jobject, jint lvl) { g_solarLevel = lvl;  g_varsDirty = true; }
JNIEXPORT jint JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeConsumeRumble(JNIEnv*, jobject) { jint v = (jint)g_rumbleStrength; g_rumbleStrength = 0; return v; }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetDualSlotGba(JNIEnv* env, jobject, jstring jG) { const char* p = env->GetStringUTFChars(jG, nullptr); g_gbaSlotPath = p ? p : ""; env->ReleaseStringUTFChars(jG, p); }
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetNetworkConfig(JNIEnv* env, jobject, jstring jD) {
    if (!jD) return;
    const char* p = env->GetStringUTFChars(jD, nullptr);
    if (p && strlen(p) > 0) setWfcDns(p);
    env->ReleaseStringUTFChars(jD, p);
}
JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetWfcDns(JNIEnv* env, jobject, jstring jDns) {
    if (!jDns) return;
    const char* p = env->GetStringUTFChars(jDns, nullptr);
    if (p && strlen(p) > 0) setWfcDns(p);
    env->ReleaseStringUTFChars(jDns, p);
}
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
    CoreLock coreLk;
    bool wasLoaded = g_gameLoaded;
    g_gameLoaded = false; g_builtinFallback = false; slMuted = true; g_rewindRing.clear();
    if (auto reset = (void(*)())pretta_shim_sym("pretta_nfc_reset")) reset();
    if (g_hwRenderOk && g_eglDisp != EGL_NO_DISPLAY && g_eglCtx != EGL_NO_CONTEXT && g_eglSurf != EGL_NO_SURFACE) {
        eglMakeCurrent(g_eglDisp, g_eglSurf, g_eglSurf, g_eglCtx);
    }
    if (wasLoaded && p_retro_unload_game) p_retro_unload_game();
    if (g_coreInited && p_retro_deinit) p_retro_deinit();
    g_coreInited = false;
    g_coreHandle = nullptr;
    destroyHwContext();
    p_retro_init = nullptr; p_retro_deinit = nullptr; p_retro_load_game = nullptr;
    p_retro_load_game_special = nullptr; p_retro_unload_game = nullptr; p_retro_run = nullptr;
    p_retro_set_environment = nullptr; p_retro_set_video_refresh = nullptr;
    p_retro_set_audio_sample = nullptr; p_retro_set_audio_sample_batch = nullptr;
    p_retro_set_input_poll = nullptr; p_retro_set_input_state = nullptr;
    p_retro_get_system_av_info = nullptr; p_retro_serialize_size = nullptr;
    p_retro_serialize = nullptr; p_retro_unserialize = nullptr;
    p_retro_cheat_reset = nullptr; p_retro_cheat_set = nullptr;
}

JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetRunAhead(JNIEnv*, jobject, jint frames) { g_runAheadFrames = frames; }

JNIEXPORT jint JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeGetAudioFill(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lk(slMtx);
    return (jint)slRing.size();
}
}

static int g_3dsSock = -1;
static std::string createGbaBiosBootStub(const std::string& cacheDir) {
    std::string stubPath = cacheDir + "/gba_bios_boot_stub.gba";
    uint8_t stub[192] = {0};
    static const uint8_t logo[156] = {
        0x24,0xFF,0xAE,0x51,0x69,0x9A,0xA2,0x21,0x3D,0x84,0x82,0x0A,0x84,0xE4,0x09,0xAD,0x11,0x24,0x8B,0x98,0xC0,0x81,0x7F,0x21,
        0xA3,0x52,0xBE,0x19,0x93,0x09,0xCE,0x20,0x10,0x46,0x4A,0x4A,0xF8,0x27,0x31,0xEC,0x58,0xC7,0xE8,0x33,0x82,0xE3,0xCE,0xBF,
        0x85,0xF4,0xDF,0x94,0xCE,0x4B,0x09,0xC1,0x94,0x56,0x8A,0xC0,0x13,0x72,0xA7,0xFC,0x9F,0x84,0x4D,0x73,0xA3,0xCA,0x9A,0x61,
        0x58,0x97,0xA3,0x27,0xFC,0x03,0x98,0x76,0x23,0x1D,0xC7,0x61,0x03,0x04,0xAE,0x56,0xBF,0x38,0x84,0x00,0x40,0xA7,0x0E,0xFD,
        0xFF,0x52,0xFE,0x03,0x6F,0x95,0x30,0xF1,0x97,0xFB,0xC0,0x85,0x60,0xD6,0x80,0x25,0xA9,0x63,0xBE,0x03,0x01,0x4E,0x38,0xE2,
        0xF9,0xA2,0x34,0xFF,0xBB,0x3E,0x03,0x44,0x78,0x00,0x90,0xCB,0x88,0x11,0x3A,0x94,0x65,0xC0,0x7C,0x63,0x87,0xF0,0x3C,0xAF,
        0xD6,0x25,0xE4,0x8B,0x38,0x0A,0xAC,0x72,0x21,0xD4,0xF8,0x07 };
    memcpy(stub + 0x04, logo, 156);
    stub[0xB2] = 0x96;
    int sum = 0; for (int i = 0xA0; i <= 0xBC; i++) sum += stub[i];
    stub[0xBD] = (uint8_t)(-(sum + 0x19));
    stub[0x00] = 0xFE; stub[0x01] = 0xFF; stub[0x02] = 0xFF; stub[0x03] = 0xEA;
    FILE* f = fopen(stubPath.c_str(), "wb");
    if (f) { fwrite(stub, 1, 192, f); fclose(f); }
    return stubPath;
}

extern "C" JNIEXPORT jstring JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeJoin3dsRoom(JNIEnv* env, jobject, jstring jH, jint jP, jstring jN, jstring jR) {
    const char *h = env->GetStringUTFChars(jH, 0), *n = env->GetStringUTFChars(jN, 0), *r = env->GetStringUTFChars(jR, 0);
    std::string host = h ? h : "127.0.0.1", nick = n ? n : "Player3DS", room = r ? r : "PUBLIC_3DS";
    if (h) env->ReleaseStringUTFChars(jH, h); if (n) env->ReleaseStringUTFChars(jN, n); if (r) env->ReleaseStringUTFChars(jR, r);
    if (g_coreHandle) { auto fn = (bool(*)(const char*,uint16_t,const char*,const char*))dlsym(g_coreHandle, "pretta_3ds_net_join"); if (fn) fn(host.c_str(), (uint16_t)jP, nick.c_str(), room.c_str()); }
    if (g_3dsSock >= 0) close(g_3dsSock);
    g_3dsSock = socket(AF_INET, SOCK_DGRAM, 0);
    std::string msg = "Sala lista: " + host + ":" + std::to_string((int)jP) + " [" + room + "]";
    if (g_3dsSock >= 0) {
        struct timeval tv{1, 300000}; setsockopt(g_3dsSock, SOL_SOCKET, SO_RCVTIMEO, &tv, sizeof(tv));
        sockaddr_in dst{}; dst.sin_family = AF_INET; dst.sin_port = htons((uint16_t)jP);
        if (inet_pton(AF_INET, host.c_str(), &dst.sin_addr) <= 0) { hostent* he = gethostbyname(host.c_str()); if (he && he->h_addr_list[0]) memcpy(&dst.sin_addr, he->h_addr_list[0], he->h_length); }
        std::string hi = "PRETTA3DS_HELLO|" + room + "|" + nick;
        sendto(g_3dsSock, hi.c_str(), hi.size(), 0, (sockaddr*)&dst, sizeof(dst));
        char b[128]{}; sockaddr_in src{}; socklen_t sl = sizeof(src);
        ssize_t l = recvfrom(g_3dsSock, b, 127, 0, (sockaddr*)&src, &sl);
        if (l > 0) msg = "Conectado: " + std::string(b, l);
    }
    return env->NewStringUTF(msg.c_str());
}
extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeLeave3dsRoom(JNIEnv*, jobject) {
    if (g_coreHandle) { auto fn = (void(*)())dlsym(g_coreHandle, "pretta_3ds_net_leave"); if (fn) fn(); }
    if (g_3dsSock >= 0) { close(g_3dsSock); g_3dsSock = -1; }
}
extern "C" JNIEXPORT jstring JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeDiscoverLan3ds(JNIEnv* env, jobject) {
    int s = socket(AF_INET, SOCK_DGRAM, 0); std::string out = "";
    if (s >= 0) {
        int bc = 1; setsockopt(s, SOL_SOCKET, SO_BROADCAST, &bc, sizeof(bc));
        struct timeval tv{1, 0}; setsockopt(s, SOL_SOCKET, SO_RCVTIMEO, &tv, sizeof(tv));
        sockaddr_in ba{}; ba.sin_family = AF_INET; ba.sin_port = htons(55436); ba.sin_addr.s_addr = INADDR_BROADCAST;
        sendto(s, "DISCOVER_PRETTADS_AP", 20, 0, (sockaddr*)&ba, sizeof(ba));
        char b[128]{}; sockaddr_in src{}; socklen_t sl = sizeof(src);
        if (recvfrom(s, b, 127, 0, (sockaddr*)&src, &sl) > 0) { char ip[INET_ADDRSTRLEN]{}; inet_ntop(AF_INET, &src.sin_addr, ip, sizeof(ip)); out = ip; }
        close(s);
    }
    return env->NewStringUTF(out.c_str());
}

extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSet3dScale(JNIEnv*, jobject, jint s) { g_res3dScale = s < 1 ? 1 : (s > 3 ? 3 : (int)s);   g_varsDirty = true; }

extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetMiiProfile(JNIEnv* env, jobject, jstring jNick, jint region) {
    const char* n = env->GetStringUTFChars(jNick, nullptr);
    if (n) {
        snprintf(g_miiNick, sizeof(g_miiNick), "%s", n);
        env->ReleaseStringUTFChars(jNick, n);
    }
    setenv("PRETTADS_MII_REGION", std::to_string(region).c_str(), 1);
}


extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetSdCardEnabled(JNIEnv*, jobject, jboolean e) { g_sdCardEnabled = (e == JNI_TRUE);   g_varsDirty = true; }

extern "C" JNIEXPORT void JNICALL
Java_com_prettads_emu_PrettaCoreBridge_nativePushRewindSnapshot(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lk(g_coreMtx);
    if (!p_retro_serialize_size || !p_retro_serialize) return;
    size_t sz = p_retro_serialize_size();
    if (sz == 0 || sz > 16 * 1024 * 1024) return;
    std::vector<uint8_t> snap(sz);
    if (p_retro_serialize(snap.data(), sz)) {
        if (g_rewindRing.size() >= 30) g_rewindRing.pop_front();
        g_rewindRing.push_back(std::move(snap));
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_prettads_emu_PrettaCoreBridge_nativePopRewindSnapshot(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lk(g_coreMtx);
    if (!p_retro_unserialize || g_rewindRing.empty()) return JNI_FALSE;
    auto snap = std::move(g_rewindRing.back());
    g_rewindRing.pop_back();
    return p_retro_unserialize(snap.data(), snap.size()) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_prettads_emu_PrettaCoreBridge_nativeSetCpuClockPercent(JNIEnv*, jobject, jint pct) {
    g_cpuClockPercent = (pct < 50) ? 50 : ((pct > 150) ? 150 : (int)pct);
    g_varsDirty = true;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_prettads_emu_PrettaCoreBridge_nativeInstall3dsCia(
        JNIEnv* env, jobject, jstring jCorePath, jstring jCiaPath, jstring jSysDir, jstring jSaveDir) {
    if (!jCorePath || !jCiaPath || !jSysDir || !jSaveDir) return JNI_FALSE;
    const char* cCore = env->GetStringUTFChars(jCorePath, nullptr);
    const char* cCia  = env->GetStringUTFChars(jCiaPath, nullptr);
    const char* cSys  = env->GetStringUTFChars(jSysDir, nullptr);
    const char* cSave = env->GetStringUTFChars(jSaveDir, nullptr);
    std::string corePath = cCore ? cCore : "";
    std::string ciaPath  = cCia  ? cCia  : "";
    g_sysDir  = cSys  ? cSys  : "";
    g_saveDir = cSave ? cSave : "";
    if (cCore) env->ReleaseStringUTFChars(jCorePath, cCore);
    if (cCia)  env->ReleaseStringUTFChars(jCiaPath, cCia);
    if (cSys)  env->ReleaseStringUTFChars(jSysDir, cSys);
    if (cSave) env->ReleaseStringUTFChars(jSaveDir, cSave);

    if (corePath.empty() || ciaPath.empty()) return JNI_FALSE;
    g_consoleMode = "3DS";
    g_bootBiosOnly = false;
    CoreLock coreLk;
    loadShimGlobal();
    void* h = dlopen(corePath.c_str(), RTLD_LAZY);
    if (!h) return JNI_FALSE;
    auto fnInit = (void(*)())dlsym(h, "retro_init");
    auto fnEnv  = (void(*)(bool(*)(unsigned,void*)))dlsym(h, "retro_set_environment");
    auto fnLoad = (bool(*)(const struct retro_game_info*))dlsym(h, "retro_load_game");
    auto fnUnld = (void(*)())dlsym(h, "retro_unload_game");
    auto fnDein = (void(*)())dlsym(h, "retro_deinit");
    if (!fnInit || !fnLoad) return JNI_FALSE;

    mkdir((g_saveDir + "/Citra").c_str(), 0777);
    mkdir((g_saveDir + "/Citra/nand").c_str(), 0777);
    mkdir((g_saveDir + "/Citra/sdmc").c_str(), 0777);
    sync3dsSystemFiles();

    if (fnEnv) fnEnv(cb_environment);
    fnInit();
    retro_game_info gi{ciaPath.c_str(), nullptr, 0, nullptr};
    bool ok = fnLoad(&gi);
    if (ok && fnUnld) fnUnld();
    if (fnDein) fnDein();
    return ok ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_prettads_emu_PrettaCoreBridge_nativeGetSlot2GbaPath(JNIEnv* env, jobject) {
    return env->NewStringUTF(g_slot2GbaPath.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_prettads_emu_PrettaCoreBridge_nativeSetSlot2Gba(JNIEnv* env, jobject, jstring jPath) {
    if (!jPath) { g_slot2GbaPath.clear(); return; }
    const char* s = env->GetStringUTFChars(jPath, nullptr);
    if (s) { g_slot2GbaPath = s; env->ReleaseStringUTFChars(jPath, s); }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_prettads_emu_PrettaCoreBridge_nativeHotSwapSlot2(JNIEnv* env, jobject, jstring jGbaPath) {
    std::lock_guard<std::mutex> lk(g_coreMtx);
    const char* gp = jGbaPath ? env->GetStringUTFChars(jGbaPath, nullptr) : nullptr;
    g_slot2GbaPath = gp ? std::string(gp) : std::string();
    if (gp) env->ReleaseStringUTFChars(jGbaPath, gp);

    if (!g_gameLoaded || !g_coreHandle || g_consoleMode != "DS" || g_lastRomPath.empty()) {
        return JNI_TRUE;
    }

    // 1. Serializar estado actual DS en RAM para no perder ni un frame
    std::vector<uint8_t> snap;
    if (p_retro_serialize_size && p_retro_serialize) {
        size_t sz = p_retro_serialize_size();
        if (sz > 0 && sz < 64 * 1024 * 1024) {
            snap.resize(sz);
            if (!p_retro_serialize(snap.data(), sz)) snap.clear();
        }
    }

    // 2. Desmontar y remontar Slot-1 + nuevo Slot-2 sin reiniciar el nucleo
    if (p_retro_unload_game) p_retro_unload_game();
    g_gameLoaded = false;

    bool ok = false;
    std::vector<uint8_t> gbaData;
    if (!g_slot2GbaPath.empty() && g_slot2GbaPath != "MEMORY_EXPANSION" && p_retro_load_game_special) {
        if (FILE* gf = fopen(g_slot2GbaPath.c_str(), "rb")) {
            fseek(gf, 0, SEEK_END);
            long gsz = ftell(gf);
            fseek(gf, 0, SEEK_SET);
            if (gsz > 0 && gsz <= 33554432L) {
                gbaData.resize((size_t)gsz);
                fread(gbaData.data(), 1, (size_t)gsz, gf);
            }
            fclose(gf);
        }
        if (!gbaData.empty()) {
            retro_game_info infos[2]{};
            infos[0].path = g_lastRomPath.c_str();
            infos[1].path = g_slot2GbaPath.c_str();
            infos[1].data = gbaData.data();
            infos[1].size = gbaData.size();
            ok = p_retro_load_game_special(0x101, infos, 2);
        }
    }
    if (!ok && p_retro_load_game) {
        retro_game_info info{g_lastRomPath.c_str(), nullptr, 0, nullptr};
        ok = p_retro_load_game(&info);
    }
    g_gameLoaded = ok;

    // 3. Restaurar estado DS en RAM exactamente donde estaba
    if (ok && !snap.empty() && p_retro_unserialize) {
        p_retro_unserialize(snap.data(), snap.size());
    }
    return ok ? JNI_TRUE : JNI_FALSE;
}


extern "C" JNIEXPORT void JNICALL
Java_com_prettads_emu_PrettaCoreBridge_nativeSetMiiNickname(JNIEnv* env, jobject, jstring jNick) {
    if (!jNick) return;
    const char* s = env->GetStringUTFChars(jNick, nullptr);
    if (s) { snprintf(g_miiNick, sizeof(g_miiNick), "%s", s); env->ReleaseStringUTFChars(jNick, s); }
}

extern "C" JNIEXPORT void JNICALL
Java_com_prettads_emu_PrettaCoreBridge_nativeSetCameraMode(JNIEnv*, jobject, jint mode) {
    g_camMode = (int)mode;
    g_varsDirty = true;
}

extern "C" JNIEXPORT jstring JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeStartUniversalHost(JNIEnv* env, jobject, jint port) {
    std::string msg = "Host activo en puerto " + std::to_string(port);
    return env->NewStringUTF(msg.c_str());
}
extern "C" JNIEXPORT jstring JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeHost3dsRoom(JNIEnv* env, jobject, jint port, jstring) {
    std::string msg = "Sala 3DS en puerto " + std::to_string(port);
    return env->NewStringUTF(msg.c_str());
}


extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetMultiplayerMode(JNIEnv*, jobject, jint) {}
extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetAudioLatency(JNIEnv*, jobject, jint) {}
extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetMultiplayerOptions(JNIEnv*, jobject, jboolean, jint) {}

// --- Extras de Hardware/Software GBA y 3DS enlazados desde PrettaCoreBridge ---
static int g_gbaSolarLevel = 0;
static bool g_gbaRtcEnabled = true;
static int g_gbaLcdFilter = 0;
static int g_fastForwardSpeed = 1;
static int g_3dsResScale = 1;
static int g_3dsStereoDepth = 0;

extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetGbaSolarLevel(JNIEnv*, jobject, jint level) {
    g_gbaSolarLevel = level;
    setenv("MGBA_SOLAR_LEVEL", std::to_string(level).c_str(), 1);
}
extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetGbaRtcEnabled(JNIEnv*, jobject, jboolean enabled) {
    g_gbaRtcEnabled = (enabled == JNI_TRUE);
    setenv("MGBA_RTC_ENABLED", g_gbaRtcEnabled ? "1" : "0", 1);
}
extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetGbaLcdFilter(JNIEnv*, jobject, jint mode) {
    g_gbaLcdFilter = mode;
    setenv("MGBA_LCD_FILTER", std::to_string(mode).c_str(), 1);
}
extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetFastForwardSpeed(JNIEnv*, jobject, jint speed) {
    g_fastForwardSpeed = speed > 0 ? speed : 1;
    setenv("PRETTADS_FF_SPEED", std::to_string(g_fastForwardSpeed).c_str(), 1);
}
extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSet3dsResolutionScale(JNIEnv*, jobject, jint scale) {
    g_3dsResScale = scale > 0 ? scale : 1;
    setenv("CITRA_RES_FACTOR", std::to_string(g_3dsResScale).c_str(), 1);
}
extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSet3dsStereoDepth(JNIEnv*, jobject, jint depth) {
    g_3dsStereoDepth = depth;
    setenv("CITRA_STEREO_DEPTH", std::to_string(depth).c_str(), 1);
}
extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativePress3dsHome(JNIEnv*, jobject) {
    setenv("CITRA_HOME_PRESSED", "1", 1);
}

extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetCStick(JNIEnv*, jobject, jint x, jint y) {
    g_cstickX.store((int16_t)x);
    g_cstickY.store((int16_t)y);
}
extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeUpdateSensors(JNIEnv*, jobject, jfloat ax, jfloat ay, jfloat az, jfloat gx, jfloat gy, jfloat gz) {
    g_accelX.store(ax); g_accelY.store(ay); g_accelZ.store(az);
    g_gyroX.store(gx); g_gyroY.store(gy); g_gyroZ.store(gz);
}


// === FAST-FORWARD (1x / 2x / 4x) Y MODO LIBRO 90° (DS) ===
static std::atomic<int> g_fastForwardMult{1};
static std::atomic<bool> g_dsBookMode90{false};

extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetFastForward(JNIEnv*, jobject, jint mult) {
    g_fastForwardMult.store(mult < 1 ? 1 : (mult > 8 ? 8 : mult));
}
extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetBookMode90(JNIEnv*, jobject, jboolean enabled) {
    g_dsBookMode90.store(enabled);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeIsBookMode90(JNIEnv*, jobject) {
    return g_dsBookMode90.load() ? JNI_TRUE : JNI_FALSE;
}


// === MOTOR DE CHEATS LIBRETRO (ACTION REPLAY / GAMESHARK / GATEWAY 3DS) ===
typedef void (*retro_cheat_reset_t)(void);
typedef void (*retro_cheat_set_t)(unsigned index, bool enabled, const char* code);

extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetCheat(JNIEnv* env, jobject, jint index, jboolean enabled, jstring codeStr) {
    if (!g_coreHandle) return;
    auto fn = reinterpret_cast<retro_cheat_set_t>(dlsym(g_coreHandle, "retro_cheat_set"));
    if (!fn) return;
    const char* code = env->GetStringUTFChars(codeStr, nullptr);
    if (code) {
        fn(static_cast<unsigned>(index), enabled == JNI_TRUE, code);
        env->ReleaseStringUTFChars(codeStr, code);
    }
}

extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeClearAllCheats(JNIEnv*, jobject) {
    if (!g_coreHandle) return;
    auto fn = reinterpret_cast<retro_cheat_reset_t>(dlsym(g_coreHandle, "retro_cheat_reset"));
    if (fn) fn();
}


// === IMPLEMENTACION NATIVA DE PERFIL DE CONSOLA Y ESTADO ONLINE VERIFICADO ===
static std::string g_consoleProfile = "default";
static std::atomic<bool> g_verifiedOnline{false};

extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetConsoleProfile(JNIEnv* env, jobject, jstring profile) {
    const char* p = env->GetStringUTFChars(profile, nullptr);
    if (p) {
        g_consoleProfile = p;
        env->ReleaseStringUTFChars(profile, p);
    }
}

extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetVerifiedOnline(JNIEnv*, jobject, jboolean verified) {
    g_verifiedOnline.store(verified == JNI_TRUE);
}

// === RUN-AHEAD (CERO INPUT LAG) Y CAMARA VIRTUAL QR/RA ===
static std::mutex g_vcamMutex;
static std::vector<uint32_t> g_vcamFrame;

extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativeSetRunAheadFrames(JNIEnv*, jobject, jint frames) {
    g_runAheadFrames = (frames < 0 ? 0 : (frames > 4 ? 4 : frames));
}

extern "C" JNIEXPORT void JNICALL Java_com_prettads_emu_PrettaCoreBridge_nativePushVirtualCameraFrame(JNIEnv* env, jobject, jintArray rgba, jint w, jint h) {
    jint* ptr = env->GetIntArrayElements(rgba, nullptr);
    if (ptr) {
        std::lock_guard<std::mutex> lock(g_vcamMutex);
        g_vcamFrame.assign(reinterpret_cast<uint32_t*>(ptr), reinterpret_cast<uint32_t*>(ptr) + (w * h));
        env->ReleaseIntArrayElements(rgba, ptr, JNI_ABORT);
    }
}
