// Prueba de carga real en Android de libprettads_core.so y los cores libretro del APK.
#include <dlfcn.h>
#include <cstdio>
#include <cstring>
#include <string>
#include <vector>
#include <sys/stat.h>
#include <unistd.h>

static int pass = 0, fail = 0;
#define CHECK(cond, msg) do { \
    if (cond) ++pass; else { ++fail; std::fprintf(stderr, "FAIL: %s\n", msg); } \
} while (0)

int main(int argc, char** argv) {
    if (argc < 2) { std::fprintf(stderr, "uso: %s <dir_con_sos>\n", argv[0]); return 2; }
    const std::string dir = argv[1];

    void* bridge = dlopen((dir + "/libprettads_core.so").c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (!bridge) { std::fprintf(stderr, "FAIL: dlopen bridge: %s\n", dlerror()); return 1; }
    ++pass;

    const char* jni[] = {
        "nativeGlInit", "nativeGlResize", "nativeGlDraw", "nativeSetShaderMode",
        "nativeSetRunAhead", "nativeSetSwapScreens", "nativeSetCustomTextures",
        "nativeSetBezelTheme", "nativeCaptureFrame", "nativeRewindStep",
        "nativeSetSurface", "nativeSet3dScale", "nativeSetSolarLevel", "nativeSetMicBlow",
        "nativeSetSdCardEnabled", "nativePushRewindSnapshot", "nativePopRewindSnapshot",
        "nativeSetCpuClockPercent", "nativeSetSlot2Gba", "nativeSetMiiNickname",
        "nativeSetCameraMode", "nativeLoadAmiibo", "nativeSetWfcDns", "nativeSetPadMask",
        "nativeTouch", "nativeLoadGame", "nativeStepFrame", "nativeSetButton",
        "nativeSetAnalog", "nativeSetTouch", "nativeSaveState", "nativeLoadState",
        "nativeApplyCheat", "nativeDrainAudio", "nativeGetSampleRate", "nativeGetAudioFill",
        "nativeUnload", "nativeGetLastError", "nativeConsumeRumble", "nativeSetMuted",
        "nativeSetScreenLayout", "nativeSetConsoleMode", "nativeSetLidClosed",
        "nativeSetMicLevel", "nativeSetDualSlotGba", "nativeJoin3dsRoom",
        "nativeLeave3dsRoom", "nativeDiscoverLan3ds", "nativeSetNetworkConfig"
    };
    for (const char* n : jni) {
        const std::string sym = std::string("Java_com_prettads_emu_PrettaCoreBridge_") + n;
        CHECK(dlsym(bridge, sym.c_str()) != nullptr, ("simbolo " + sym).c_str());
    }

    const char* cores[] = {
        "libmelondsds_libretro_android.so",
        "libmgba_libretro_android.so",
        "libcitra_libretro_android.so"
    };
    for (const char* c : cores) {
        void* h = dlopen((dir + "/" + c).c_str(), RTLD_LAZY | RTLD_LOCAL);
        if (!h) {
            std::fprintf(stderr, "FAIL: dlopen %s: %s\n", c, dlerror());
            ++fail;
        } else {
            ++pass;
            CHECK(dlsym(h, "retro_init") && dlsym(h, "retro_load_game") &&
                  dlsym(h, "retro_run") && dlsym(h, "retro_set_environment"),
                  (std::string("API libretro en ") + c).c_str());
            dlclose(h);
        }
    }
    dlclose(bridge);
    std::printf("RESULT: %d passed, %d failed\n", pass, fail);
    return fail ? 1 : 0;
}
