// Los nucleos (melondsds) se compilaron con un libc++ mas nuevo que el del NDK 26 del APK y piden
// std::__ndk1::__hash_memory, que libc++_shared.so del NDK 26 no tiene ("cannot locate symbol").
// Esta libreria lo aporta. Se carga con RTLD_GLOBAL antes de abrir cualquier nucleo.
#include <cstddef>
#include <cstdint>
#include <cstring>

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
