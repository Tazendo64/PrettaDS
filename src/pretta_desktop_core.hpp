#pragma once
#if __has_include(<SDL2/SDL.h>)
#include <SDL2/SDL.h>
#include <GL/gl.h>

#else
#include <SDL.h>
#include <SDL_opengl.h>
#endif

#include <cstdint>
#include <cstring>
#include <string>
#include <vector>

#ifdef _WIN32
  #include <windows.h>
  typedef HMODULE PrettaLibHandle;
  #define PRETTA_OPEN_LIB(p) LoadLibraryA(p)
  #define PRETTA_SYM(h, n) GetProcAddress(h, n)
  #define PRETTA_CLOSE_LIB(h) FreeLibrary(h)
#else
  #include <dlfcn.h>
  typedef void* PrettaLibHandle;
  #define PRETTA_OPEN_LIB(p) dlopen(p, RTLD_LAZY)
  #define PRETTA_SYM(h, n) dlsym(h, n)
  #define PRETTA_CLOSE_LIB(h) dlclose(h)
#endif

struct desk_retro_game_info {
    const char* path;
    const void* data;
    size_t size;
    const char* meta;
};

namespace PrettaDesktopCore {
    inline PrettaLibHandle g_lib = nullptr;
    inline GLuint g_tex = 0;
    inline unsigned g_w = 0, g_h = 0;
    inline unsigned g_pixFmt = 0;
    inline uint16_t g_padMask = 0;
    inline bool g_loaded = false;
    inline std::string g_sysDir = "system";
    inline std::string g_savDir = "saves";
    inline std::vector<uint32_t> g_rgbaBuf;

    inline void (*p_init)(void) = nullptr;
    inline void (*p_deinit)(void) = nullptr;
    inline void (*p_set_env)(bool (*)(unsigned, void*)) = nullptr;
    inline void (*p_set_vid)(void (*)(const void*, unsigned, unsigned, size_t)) = nullptr;
    inline void (*p_set_aud)(void (*)(int16_t, int16_t)) = nullptr;
    inline void (*p_set_aud_b)(size_t (*)(const int16_t*, size_t)) = nullptr;
    inline void (*p_set_poll)(void (*)(void)) = nullptr;
    inline void (*p_set_inp)(int16_t (*)(unsigned, unsigned, unsigned, unsigned)) = nullptr;
    inline bool (*p_load)(const desk_retro_game_info*) = nullptr;
    inline void (*p_unload)(void) = nullptr;
    inline void (*p_run)(void) = nullptr;

    inline bool env_cb(unsigned cmd, void* data) {
        if (cmd == 10 && data) { g_pixFmt = *(unsigned*)data; return true; }
        if (cmd == 9 && data) { *(const char**)data = g_sysDir.c_str(); return true; }
        if (cmd == 31 && data) { *(const char**)data = g_savDir.c_str(); return true; }
        if (cmd == 3 && data) { *(bool*)data = true; return true; }
        return false;
    }

    inline void vid_cb(const void* data, unsigned w, unsigned h, size_t pitch) {
        if (!data || w == 0 || h == 0) return;
        g_w = w; g_h = h;
        g_rgbaBuf.resize(w * h);
        for (unsigned y = 0; y < h; ++y) {
            uint32_t* dst = &g_rgbaBuf[y * w];
            if (g_pixFmt == 1) {
                const uint32_t* src = (const uint32_t*)((const uint8_t*)data + y * pitch);
                for (unsigned x = 0; x < w; ++x) {
                    uint32_t c = src[x];
                    dst[x] = 0xFF000000u | ((c & 0xFF) << 16) | (c & 0xFF00u) | ((c >> 16) & 0xFF);
                }
            } else {
                const uint16_t* src = (const uint16_t*)((const uint8_t*)data + y * pitch);
                for (unsigned x = 0; x < w; ++x) {
                    uint16_t c = src[x];
                    uint8_t r = ((c >> 11) & 0x1F) * 255 / 31;
                    uint8_t g = ((c >> 5) & 0x3F) * 255 / 63;
                    uint8_t b = (c & 0x1F) * 255 / 31;
                    dst[x] = 0xFF000000u | ((uint32_t)b << 16) | ((uint32_t)g << 8) | r;
                }
            }
        }
        if (!g_tex) glGenTextures(1, &g_tex);
        glBindTexture(GL_TEXTURE_2D, g_tex);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, (GLsizei)w, (GLsizei)h, 0, GL_RGBA, GL_UNSIGNED_BYTE, g_rgbaBuf.data());
    }

    inline void aud_cb(int16_t, int16_t) {}
    inline size_t aud_b_cb(const int16_t*, size_t f) { return f; }
    inline void poll_cb(void) {
        const Uint8* k = SDL_GetKeyboardState(nullptr);
        uint16_t m = 0;
        if (k[SDL_SCANCODE_Z]) m |= (1 << 0);      // B
        if (k[SDL_SCANCODE_A]) m |= (1 << 1);      // Y
        if (k[SDL_SCANCODE_RSHIFT]) m |= (1 << 2); // SELECT
        if (k[SDL_SCANCODE_RETURN]) m |= (1 << 3); // START
        if (k[SDL_SCANCODE_UP]) m |= (1 << 4);
        if (k[SDL_SCANCODE_DOWN]) m |= (1 << 5);
        if (k[SDL_SCANCODE_LEFT]) m |= (1 << 6);
        if (k[SDL_SCANCODE_RIGHT]) m |= (1 << 7);
        if (k[SDL_SCANCODE_X]) m |= (1 << 8);      // A
        if (k[SDL_SCANCODE_S]) m |= (1 << 9);      // X
        if (k[SDL_SCANCODE_Q]) m |= (1 << 10);     // L
        if (k[SDL_SCANCODE_W]) m |= (1 << 11);     // R
        g_padMask = m;
    }

    inline int16_t inp_cb(unsigned port, unsigned dev, unsigned, unsigned id) {
        if (port != 0 || dev != 1) return 0;
        return (g_padMask & (1u << id)) ? 1 : 0;
    }

    inline bool LoadRom(const std::string& romPath) {
        g_loaded = false;
        if (g_lib) {
            if (p_unload) p_unload();
            if (p_deinit) p_deinit();
            PRETTA_CLOSE_LIB(g_lib);
            g_lib = nullptr;
        }
        std::string low = romPath;
        for (auto& ch : low) ch = (char)tolower(ch);
#ifdef _WIN32
        std::string core = "cores\\melonds_libretro.dll";
        if (low.find(".gba") != std::string::npos) core = "cores\\mgba_libretro.dll";
        else if (low.find(".3ds") != std::string::npos || low.find(".cci") != std::string::npos) core = "cores\\citra_libretro.dll";
#else
        std::string core = "./cores/melonds_libretro.so";
        if (low.find(".gba") != std::string::npos) core = "./cores/mgba_libretro.so";
        else if (low.find(".3ds") != std::string::npos || low.find(".cci") != std::string::npos) core = "./cores/citra_libretro.so";
#endif
        g_lib = PRETTA_OPEN_LIB(core.c_str());
        if (!g_lib) return false;

        p_init = (void(*)())PRETTA_SYM(g_lib, "retro_init");
        p_deinit = (void(*)())PRETTA_SYM(g_lib, "retro_deinit");
        p_set_env = (void(*)(bool(*)(unsigned,void*)))PRETTA_SYM(g_lib, "retro_set_environment");
        p_set_vid = (void(*)(void(*)(const void*,unsigned,unsigned,size_t)))PRETTA_SYM(g_lib, "retro_set_video_refresh");
        p_set_aud = (void(*)(void(*)(int16_t,int16_t)))PRETTA_SYM(g_lib, "retro_set_audio_sample");
        p_set_aud_b = (size_t(*)(size_t(*)(const int16_t*,size_t)))PRETTA_SYM(g_lib, "retro_set_audio_sample_batch");
        p_set_poll = (void(*)(void(*)()))PRETTA_SYM(g_lib, "retro_set_input_poll");
        p_set_inp = (void(*)(int16_t(*)(unsigned,unsigned,unsigned,unsigned)))PRETTA_SYM(g_lib, "retro_set_input_state");
        p_load = (bool(*)(const desk_retro_game_info*))PRETTA_SYM(g_lib, "retro_load_game");
        p_unload = (void(*)())PRETTA_SYM(g_lib, "retro_unload_game");
        p_run = (void(*)())PRETTA_SYM(g_lib, "retro_run");

        if (!p_init || !p_load || !p_run) return false;
        p_set_env(env_cb); p_set_vid(vid_cb); p_set_aud(aud_cb); p_set_aud_b(aud_b_cb);
        p_set_poll(poll_cb); p_set_inp(inp_cb);
        p_init();

        desk_retro_game_info gi{};
        gi.path = romPath.c_str();
        g_loaded = p_load(&gi);
        return g_loaded;
    }

    inline void StepAndRender(int winW, int winH) {
        if (!g_loaded || !p_run) return;
        p_run();
        if (!g_tex || g_w == 0 || g_h == 0) return;

        glEnable(GL_TEXTURE_2D);
        glBindTexture(GL_TEXTURE_2D, g_tex);
        glColor4f(1.f, 1.f, 1.f, 1.f);
        float scale = std::min((float)winW / g_w, (float)winH / g_h) * 0.88f;
        float rw = g_w * scale, rh = g_h * scale;
        float x0 = (winW - rw) * 0.5f, y0 = (winH - rh) * 0.5f;
        glBegin(GL_QUADS);
        glTexCoord2f(0.f, 0.f); glVertex2f(x0, y0);
        glTexCoord2f(1.f, 0.f); glVertex2f(x0 + rw, y0);
        glTexCoord2f(1.f, 1.f); glVertex2f(x0 + rw, y0 + rh);
        glTexCoord2f(0.f, 1.f); glVertex2f(x0, y0 + rh);
        glEnd();
        glDisable(GL_TEXTURE_2D);
    }
}
