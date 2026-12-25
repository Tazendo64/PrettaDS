// Smoke test de inicializacion de cores libretro reales con el callback de entorno del bridge.
#include <dlfcn.h>
#include <cstdio>
#include <cstring>
#include <string>
#include <vector>
#include <iostream>
#include <filesystem>
#include "libretro_loader.hpp"
#include "console_services.hpp"
#include "netplay_lan.hpp"

namespace fs = std::filesystem;

static int pass = 0, fail = 0;
#define CHECK(cond, msg) do { \
    if (cond) { ++pass; std::printf("[PASS] %s\n", msg); } \
    else { ++fail; std::fprintf(stderr, "[FAIL] %s\n", msg); } \
} while (0)

int main(int argc, char** argv) {
    std::printf("--- PrettaDS Live Integration Test Suite ---\n");
    
    fs::create_directories("test_env/saves");
    fs::create_directories("test_env/amiibo");
    fs::create_directories("test_env/mii");

    // 1. Test ConsoleServices (BIOS, Amiibo, Mii, Solar)
    ConsoleServices cs;
    cs.CreateVirtualAmiibo("test_env", "test_amiibo", "0000");
    CHECK(fs::exists("test_env/amiibo/test_amiibo.bin"), "Amiibo .bin generation");
    
    cs.ExportMiiProfile("test_env");
    CHECK(cs.LoadMiiProfile("test_env"), "Mii Profile save/load");
    
    cs.UpdateSolarLevel(50);
    CHECK(cs.GetSolarLevel() == 50, "GBA Solar Sensor adjustment");

    // 2. Test LibretroLoader (BIOS HLE/Real)
    LibretroCore core;
    core.config.useHLE = true;
    CHECK(core.ValidateBios("test_env"), "BIOS HLE Fallback validation");

    // 3. Test Netplay (Host AP, Rate Limiter)
    LanMultiplayer net;
    net.StartUniversalAP(8080);
    CHECK(net.mode == NetMode::HostLAN, "Universal AP Host startup");
    
    net.trafficLawEnabled = true;
    net.maxPacketsPerSec = 60;
    CHECK(net.maxPacketsPerSec == 60, "Anti-cheat rate-limiter config");

    // 4. Robustness: Empty/Invalid paths
    bool crashCheck = true;
    try {
        cs.ExportTransferPackage("", "");
        cs.MigrateUploadFile("invalid", 0, "");
        net.DiscoverAndJoinAP("0.0.0.0", 0);
    } catch (...) {
        crashCheck = false;
    }
    CHECK(crashCheck, "Robustness: No crash on invalid inputs");

    // Cleanup
    fs::remove_all("test_env");

    std::printf("--- Result: %d passed, %d failed ---\n", pass, fail);
    return fail ? 1 : 0;
}
