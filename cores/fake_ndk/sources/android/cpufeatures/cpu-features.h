#pragma once
#include <stdint.h>
#ifdef __cplusplus
extern "C" {
#endif
typedef enum {
    ANDROID_CPU_FAMILY_UNKNOWN = 0,
    ANDROID_CPU_FAMILY_ARM,
    ANDROID_CPU_FAMILY_X86,
    ANDROID_CPU_FAMILY_MIPS,
    ANDROID_CPU_FAMILY_ARM64,
    ANDROID_CPU_FAMILY_X86_64,
    ANDROID_CPU_FAMILY_MIPS64,
    ANDROID_CPU_FAMILY_MAX
} AndroidCpuFamily;

enum {
    ANDROID_CPU_ARM64_FEATURE_FP       = (1 << 0),
    ANDROID_CPU_ARM64_FEATURE_ASIMD    = (1 << 1),
    ANDROID_CPU_ARM64_FEATURE_AES      = (1 << 2),
    ANDROID_CPU_ARM64_FEATURE_PMULL    = (1 << 3),
    ANDROID_CPU_ARM64_FEATURE_SHA1     = (1 << 4),
    ANDROID_CPU_ARM64_FEATURE_SHA2     = (1 << 5),
    ANDROID_CPU_ARM64_FEATURE_CRC32    = (1 << 6),
};

static inline AndroidCpuFamily android_getCpuFamily(void) { return ANDROID_CPU_FAMILY_ARM64; }
static inline uint64_t android_getCpuFeatures(void) { return 0; }
static inline int android_getCpuCount(void) { return 8; }
#ifdef __cplusplus
}
#endif
