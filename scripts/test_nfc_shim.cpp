// Verifica el shim NFC: interposicion global, enlace al core Citra y seguridad sin dispositivo.
#include <dlfcn.h>
#include <cstdio>
#include <cstring>
#include <string>

static int pass = 0, fail = 0;
#define CHECK(cond, msg) do { \
    if (cond) ++pass; else { ++fail; std::fprintf(stderr, "FAIL: %s\n", msg); } \
} while (0)

int main(int argc, char** argv) {
    if (argc < 3) { std::fprintf(stderr, "uso: %s <shim.so> <citra.so>\n", argv[0]); return 2; }
    void* shim = dlopen(argv[1], RTLD_NOW | RTLD_GLOBAL);
    if (!shim) { std::fprintf(stderr, "FAIL dlopen shim: %s\n", dlerror()); return 1; }
    ++pass;
    void* core = dlopen(argv[2], RTLD_LAZY | RTLD_LOCAL);
    if (!core) { std::fprintf(stderr, "FAIL dlopen core: %s\n", dlerror()); return 1; }
    ++pass;

    auto ready = (bool(*)())dlsym(RTLD_DEFAULT, "pretta_nfc_ready");
    auto bind = (void(*)(void*))dlsym(RTLD_DEFAULT, "pretta_nfc_bind_core");
    auto reset = (void(*)())dlsym(RTLD_DEFAULT, "pretta_nfc_reset");
    auto loadAmiibo = (bool(*)(const char*))dlsym(RTLD_DEFAULT, "pretta_nfc_load_amiibo");
    auto hashMem = (size_t(*)(const void*, size_t))dlsym(RTLD_DEFAULT, "_ZNSt6__ndk113__hash_memoryEPKvm");
    CHECK(ready && bind && reset && loadAmiibo && hashMem, "shim exporta API NFC y hash_memory");
    CHECK(hashMem("pretta", 6) == hashMem("pretta", 6), "hash_memory determinista");

    const char* ctor1 = "_ZN7Service3NFC9NfcDeviceC1ERN4Core6SystemE";
    const char* ctor2 = "_ZN7Service3NFC9NfcDeviceC2ERN4Core6SystemE";
    CHECK(dlsym(RTLD_DEFAULT, ctor1) == dlsym(shim, ctor1), "interposicion global de NfcDevice C1 activa");
    CHECK(dlsym(RTLD_DEFAULT, ctor2) == dlsym(shim, ctor2), "interposicion global de NfcDevice C2 activa");
    CHECK(dlsym(core, "_ZN7Service3NFC9NfcDevice10LoadAmiiboENSt6__ndk112basic_stringIcNS2_11char_traitsIcEENS2_9allocatorIcEEEE") != nullptr,
          "core expone NfcDevice::LoadAmiibo");
    CHECK(dlsym(core, "_ZNK7Service3NFC9NfcDevice15GetCurrentStateEv") != nullptr,
          "core expone NfcDevice::GetCurrentState");

    bind(core);
    CHECK(!ready(), "sin NfcDevice construido: not ready");
    CHECK(!loadAmiibo("/nonexistent/amiibo.bin"), "sin dispositivo: LoadAmiibo devuelve false sin crashear");
    CHECK(!loadAmiibo(nullptr), "path nulo: seguro");
    reset();
    bind(nullptr);
    CHECK(!loadAmiibo("/nonexistent/amiibo.bin"), "core desvinculado: seguro");

    dlclose(core);
    dlclose(shim);
    std::printf("RESULT: %d passed, %d failed\n", pass, fail);
    return fail ? 1 : 0;
}
