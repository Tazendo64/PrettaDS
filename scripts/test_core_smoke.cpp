// Smoke test de inicializacion de cores libretro reales con el callback de entorno del bridge.
#include <dlfcn.h>
#include <cstdio>
#include <cstring>
#include <string>
#include <jni.h>

static int pass = 0, fail = 0;
#define CHECK(cond, msg) do { \
    if (cond) ++pass; else { ++fail; std::fprintf(stderr, "FAIL: %s\n", msg); } \
} while (0)

struct RetroVar { const char* key; const char* value; };
static int envCalls = 0, varCalls = 0;
static bool dirtyFlag = true;
static bool cb_env(unsigned cmd, void* data) {
    ++envCalls;
    switch (cmd) {
        case 15: { // GET_VARIABLE
            auto* v = (RetroVar*)data;
            if (v && v->key && std::strstr(v->key, "wfc_dns")) {
                ++varCalls;
                v->value = "178.62.43.212";
                return true;
            }
            return false;
        }
        case 17: if (data) *(bool*)data = dirtyFlag; dirtyFlag = false; return true;
        case 19: return false; // GET_LOG_INTERFACE
        case 27: case 53: return false; // GET_INPUT_BITMASKS / GET_CORE_OPTIONS_VERSION
        default: return false;
    }
}

int main(int argc, char** argv) {
    if (argc < 2) return 2;
    const char* core = argv[1];
    void* h = dlopen(core, RTLD_NOW | RTLD_LOCAL);
    if (!h) { std::fprintf(stderr, "FAIL dlopen %s: %s\n", core, dlerror()); return 1; }
    ++pass;
    auto set_env = (void(*)(bool(*)(unsigned,void*)))dlsym(h, "retro_set_environment");
    auto init = (void(*)())dlsym(h, "retro_init");
    auto deinit = (void(*)())dlsym(h, "retro_deinit");
    auto get_info = (void(*)(void*))dlsym(h, "retro_get_system_info");
    CHECK(set_env && init && deinit && get_info, "API basica libretro");
    if (set_env) set_env(cb_env);
    if (get_info) {
        char info[256]{};
        get_info(info);
        CHECK(info[0] != 0, "retro_get_system_info devuelve datos");
    }
    if (init) init();
    CHECK(envCalls > 0, "core invoco RETRO_ENVIRONMENT");
    std::printf("INFO: %s envCalls=%d varCalls=%d\n", core, envCalls, varCalls);
    if (deinit) deinit();
    dlclose(h);
    std::printf("RESULT: %d passed, %d failed\n", pass, fail);
    return fail ? 1 : 0;
}
