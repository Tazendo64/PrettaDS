// Los nucleos (melondsds) se compilaron con un libc++ mas nuevo que el del NDK 26 del APK y piden
// std::__ndk1::__hash_memory, que libc++_shared.so del NDK 26 no tiene ("cannot locate symbol").
// Esta libreria lo aporta. Se carga con RTLD_GLOBAL antes de abrir cualquier nucleo.
//
// Ademas interpone el constructor de Service::NFC::NfcDevice en el core de Citra para capturar
// la instancia NFC activa y ofrecer pretta_nfc_load_amiibo(), que invoca el LoadAmiibo real del
// core (inyeccion directa de Amiibo en Service::NFC sin recompilar el .so de 32 MB).
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <dlfcn.h>
#include <string>

extern "C" __attribute__((visibility("default"), used))
size_t pretta_hash_memory(const void* key, size_t len) __asm__("_ZNSt6__ndk113__hash_memoryEPKvm");

extern "C" size_t pretta_hash_memory(const void* key, size_t len) {
    const uint64_t m = 0xc6a4a7935bd1e995ULL;
    const int r = 47;
    uint64_t h = 0x9ae16a3b2f90404fULL ^ (len * m);
    const unsigned char* d = static_cast<const unsigned char*>(key);
    while (len >= 8) {
        uint64_t k; memcpy(&k, d, 8);
        k *= m; k ^= k >> r; k *= m;
        h ^= k; h *= m;
        d += 8; len -= 8;
    }
    uint64_t t = 0;
    memcpy(&t, d, len);
    if (len) { h ^= t; h *= m; }
    h ^= h >> r; h *= m; h ^= h >> r;
    return static_cast<size_t>(h);
}

static std::atomic<void*> g_coreHandle{nullptr};
static std::atomic<void*> g_nfcDevice{nullptr};

static void* coreSym(const char* name) {
    void* h = g_coreHandle.load(std::memory_order_acquire);
    return h ? dlsym(h, name) : nullptr;
}

static void captureNfcCtor(void* self, void* system, const char* realSym) {
    using CtorFn = void (*)(void*, void*);
    // El core se abre con RTLD_LOCAL: RTLD_NEXT no lo alcanza. El bridge nose
    // entrega el handle con pretta_nfc_bind_core() justo tras dlopen().
    auto real = reinterpret_cast<CtorFn>(coreSym(realSym));
    if (!real) real = reinterpret_cast<CtorFn>(dlsym(RTLD_NEXT, realSym));
    if (real && reinterpret_cast<void*>(real) != dlsym(RTLD_DEFAULT, realSym)) real(self, system);
    g_nfcDevice.store(self, std::memory_order_release);
}

extern "C" __attribute__((visibility("default"), used))
void shim_nfc_ctor_c1(void* self, void* system) __asm__("_ZN7Service3NFC9NfcDeviceC1ERN4Core6SystemE");
extern "C" void shim_nfc_ctor_c1(void* self, void* system) {
    captureNfcCtor(self, system, "_ZN7Service3NFC9NfcDeviceC1ERN4Core6SystemE");
}

extern "C" __attribute__((visibility("default"), used))
void shim_nfc_ctor_c2(void* self, void* system) __asm__("_ZN7Service3NFC9NfcDeviceC2ERN4Core6SystemE");
extern "C" void shim_nfc_ctor_c2(void* self, void* system) {
    captureNfcCtor(self, system, "_ZN7Service3NFC9NfcDeviceC2ERN4Core6SystemE");
}

extern "C" __attribute__((visibility("default")))
void pretta_nfc_bind_core(void* handle) {
    g_nfcDevice.store(nullptr, std::memory_order_release);
    g_coreHandle.store(handle, std::memory_order_release);
}

extern "C" __attribute__((visibility("default")))
void pretta_nfc_reset() { g_nfcDevice.store(nullptr, std::memory_order_release); }

extern "C" __attribute__((visibility("default")))
bool pretta_nfc_ready() { return g_nfcDevice.load(std::memory_order_acquire) != nullptr; }

extern "C" __attribute__((visibility("default")))
void* pretta_nfc_device_ptr() { return g_nfcDevice.load(std::memory_order_acquire); }

// Itanium ABI: std::__ndk1::string (24 B, no trivial) se pasa por puntero en x1.
using NfcLoadAmiiboFn = bool (*)(void* self, const std::string* path);
using NfcGetStateFn = uint32_t (*)(const void* self);

extern "C" __attribute__((visibility("default")))
bool pretta_nfc_load_amiibo(const char* path) {
    void* dev = g_nfcDevice.load(std::memory_order_acquire);
    if (!dev || !path || !*path) return false;
    auto getState = reinterpret_cast<NfcGetStateFn>(coreSym("_ZNK7Service3NFC9NfcDevice15GetCurrentStateEv"));
    // DeviceState::SearchingForTag == 2, TagFound == 3
    if (getState && getState(dev) != 2) return false;
    auto load = reinterpret_cast<NfcLoadAmiiboFn>(coreSym("_ZN7Service3NFC9NfcDevice10LoadAmiiboENSt6__ndk112basic_stringIcNS2_11char_traitsIcEENS2_9allocatorIcEEEE"));
    if (!load) return false;
    const std::string s(path);
    const bool ok = load(dev, &s);
    return ok && (!getState || getState(dev) == 3);
}
