#include <iostream>
#include <chrono>
#include <cassert>
#include <cstdio>
#include "../android/app/src/main/cpp/pretta_elite_features.hpp"
#include "../android/app/src/main/cpp/pretta_ram_and_tas.hpp"

using Clock = std::chrono::high_resolution_clock;

int main() {
    std::cout << "==================================================================\n";
    std::cout << "  PRETTADS BATERIA 3: BENCHMARK BINARIO ARM64 NATIVO C++20\n";
    std::cout << "==================================================================\n";

    // 1. Stress Rewind Buffer (60 estados x 256 KB = 15 MB en RAM)
    auto t0 = Clock::now();
    PrettaRewindBuffer rewindBuf;
    rewindBuf.setMaxFrames(60);
    std::vector<uint8_t> dummyState(256 * 1024, 0xAB);
    for (int i = 0; i < 60; ++i) {
        dummyState[0] = static_cast<uint8_t>(i);
        rewindBuf.pushState(dummyState.data(), dummyState.size());
    }
    std::vector<uint8_t> popped;
    assert(rewindBuf.popState(popped) && popped[0] == 59);
    double msRewind = std::chrono::duration<double, std::milli>(Clock::now() - t0).count();
    std::cout << "[NATIVE PASS 1/4] Rewind Buffer (60x256KB): " << msRewind << " ms\n";

    // 2. Stress Buscador de RAM en 16 MB (Memoria completa de Nintendo DSi)
    t0 = Clock::now();
    std::vector<uint8_t> dsiRam(16 * 1024 * 1024, 0);
    uint32_t secretVal = 0x1337BEEF;
    std::memcpy(&dsiRam[0x800000], &secretVal, 4);
    PrettaRamScanner scanner;
    scanner.scanExact(dsiRam.data(), dsiRam.size(), secretVal, 4);
    assert(scanner.results.size() == 1 && scanner.results[0].offset == 0x800000);
    scanner.freezeAddress(0x800000, 999999, 4);
    std::memset(&dsiRam[0x800000], 0, 4);
    scanner.applyFrozen(dsiRam.data(), dsiRam.size());
    uint32_t checkVal = 0;
    std::memcpy(&checkVal, &dsiRam[0x800000], 4);
    assert(checkVal == 999999);
    double msRam = std::chrono::duration<double, std::milli>(Clock::now() - t0).count();
    std::cout << "[NATIVE PASS 2/4] Escaneo + Congelacion RAM 16MB: " << msRam << " ms\n";

    // 3. Stress Grabador/Reproductor TAS (.ptas) de 10,000 frames
    t0 = Clock::now();
    PrettaTasEngine tas;
    tas.startRecording();
    for (uint32_t f = 0; f < 10000; ++f) {
        tas.recordFrame({f, 100, -100, 50, -50, 120, 80, 1});
    }
    const char* tmpTas = "bench_test.ptas";
    assert(tas.saveToFile(tmpTas));
    PrettaTasEngine tasPlayer;
    assert(tasPlayer.loadFromFile(tmpTas) && tasPlayer.frames.size() == 10000);
    assert(tasPlayer.startPlayback());
    TasFrameInput outFrame{};
    assert(tasPlayer.nextPlaybackFrame(outFrame) && outFrame.buttonsMask == 0);
    std::remove(tmpTas);
    double msTas = std::chrono::duration<double, std::milli>(Clock::now() - t0).count();
    std::cout << "[NATIVE PASS 3/4] TAS Engine (.ptas 10,000 frames): " << msTas << " ms\n";

    // 4. Stress Soft-Patching IPS en ROM GBA maxima de 32 MB
    t0 = Clock::now();
    std::vector<uint8_t> gbaRom32MB(32 * 1024 * 1024, 0xFF);
    const char* tmpIps = "bench_patch.ips";
    {
        std::ofstream pf(tmpIps, std::ios::binary);
        pf.write("PATCH", 5);
        uint8_t hdr[5] = {0x01, 0x00, 0x00, 0x00, 0x04}; // Offset 0x010000, size 4
        pf.write(reinterpret_cast<char*>(hdr), 5);
        pf.write("GBA!", 4);
        pf.write("EOF", 3);
    }
    assert(applyIpsPatchInMemory(gbaRom32MB, tmpIps));
    assert(std::memcmp(&gbaRom32MB[0x010000], "GBA!", 4) == 0);
    std::remove(tmpIps);
    double msIps = std::chrono::duration<double, std::milli>(Clock::now() - t0).count();
    std::cout << "[NATIVE PASS 4/4] Soft-Patching IPS sobre ROM 32MB: " << msIps << " ms\n";

    std::cout << "==================================================================\n";
    std::cout << "  BATERIA 3 COMPLETADA: 4/4 BENCHMARKS NATIVOS ARM64 SUPERADOS\n";
    std::cout << "==================================================================\n";
    return 0;
}
