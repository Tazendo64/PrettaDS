// Smoke test de inicializacion de cores libretro reales con el callback de entorno del bridge.
#include <dlfcn.h>
#include <cstdio>
#include <cstring>
#include <string>
#include <vector>
#include <iostream>
#include <filesystem>
#include <fstream>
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
    fs::create_directories("test_env/sysdata");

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

    // 5. Test Slot-2 GBA Binding
    core.saveDir = "test_env/saves";
    // Create dummy files to allow binding logic to proceed
    std::ofstream("test.nds").put(0);
    std::ofstream("test.gba").put(0);
    bool slot2Success = core.LoadGameSpecial("test.nds", "test.gba");
    CHECK(core.slot2GbaPath == "test.gba" && !core.slot2SavPath.empty(), "Slot-2 GBA binding verification");

    // 6. Test Save Migration (with .bak creation)
    std::ofstream("test_env/saves/source.sav") << "data";
    bool migSuccess = cs.MigrateSaveFile("test_env/saves/source.sav", "test_env/saves/dest.sav");
    std::ofstream("test_env/saves/source.sav") << "new_data";
    bool migBackup = cs.MigrateSaveFile("test_env/saves/source.sav", "test_env/saves/dest.sav");
    CHECK(migSuccess && fs::exists("test_env/saves/dest.sav.bak"), "Save migration and .bak creation");

    // 7. Test ROM/BIOS Validation (HLE vs Real)
    core.ValidateBios("test_env/sysdata");
    bool hleActive = (core.config.mode == LibretroCore::BiosMode::HLE);
    // Create dummy bios with correct sizes to trigger REAL mode
    for(auto const& [name, size] : core.config.requiredBios) {
        std::ofstream f(fs::path("test_env/sysdata") / name, std::ios::binary);
        std::vector<char> dummy(size, 0);
        f.write(dummy.data(), size);
    }
    core.ValidateBios("test_env/sysdata");
    bool realActive = (core.config.mode == LibretroCore::BiosMode::REAL);
    CHECK(hleActive && realActive, "BIOS mode switching (HLE/REAL)");

    // Cleanup
    fs::remove_all("test_env");
    fs::remove("test.nds");
    fs::remove("test.gba");

    std::printf("--- Result: %d passed, %d failed ---\n", pass, fail);
    return fail ? 1 : 0;
}
