// Arnes de pruebas funcionales para pretta_jni_bridge.cpp (ejecuta en Android/Termux).
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <cmath>
#include <string>
#include <vector>
#include <sys/stat.h>
#include <unistd.h>
#include <jni.h>

static const char* fakeGetStringUTFChars(JNIEnv*, jstring s, jboolean*) { return s ? *(const char**)s : nullptr; }
static void fakeReleaseStringUTFChars(JNIEnv*, jstring, const char*) {}
static const char* g_newStr = nullptr;
static jstring fakeNewStringUTF(JNIEnv*, const char* s) { g_newStr = s; return (jstring)&g_newStr; }

static JNINativeInterface g_fn{};
static JNIEnv g_env{&g_fn};

static int g_pass = 0, g_fail = 0;
#define CHECK(cond, msg) do { \
    if (cond) { ++g_pass; } \
    else { ++g_fail; std::fprintf(stderr, "FAIL: %s (line %d)\n", msg, __LINE__); } \
} while (0)

#define BRIDGE_IMPL
#include "pretta_jni_bridge.cpp"

static void writeFile(const std::string& p, const std::vector<uint8_t>& d) {
    size_t s = p.find_last_of('/');
    if (s != std::string::npos) {
        std::string cur;
        for (size_t i = 0; i < s; ++i) {
            if (p[i] == '/' && i > 0) mkdir(cur.c_str(), 0777);
            cur.push_back(p[i]);
        }
        mkdir(cur.c_str(), 0777);
    }
    FILE* f = fopen(p.c_str(), "wb");
    if (f) { fwrite(d.data(), 1, d.size(), f); fclose(f); }
}
static std::vector<uint8_t> makeAmiibo(bool validHeader = true, size_t sz = 540) {
    std::vector<uint8_t> d(sz, 0);
    if (validHeader && d.size() >= 4) { d[0] = 0x04; d[3] = 0xEA; }
    return d;
}

int main() {
    g_fn.GetStringUTFChars = fakeGetStringUTFChars;
    g_fn.ReleaseStringUTFChars = fakeReleaseStringUTFChars;
    g_fn.NewStringUTF = fakeNewStringUTF;
    const char* envObj = nullptr;
    std::string curArg;
    auto setArg = [&](const std::string& s) { curArg = s; envObj = curArg.c_str(); };
    jstring js = (jstring)&envObj;

    const std::string root = "/data/data/com.termux/files/usr/tmp/opencode/prettads_work/test_fs";
    system(("rm -rf '" + root + "'").c_str());
    g_sysDir = root + "/sys";
    g_saveDir = root + "/save";
    mkdir(g_sysDir.c_str(), 0777);
    mkdir(g_saveDir.c_str(), 0777);

    // --- DNS ---
    g_dnsPrimary = "0.0.0.0";
    g_varsDirty = false;
    setArg("  95.217.77.181 \n");
    Java_com_prettads_emu_PrettaCoreBridge_nativeSetWfcDns(&g_env, nullptr, js);
    CHECK(g_dnsPrimary == "95.217.77.181", "DNS recorta espacios");
    CHECK(std::string(getenv("PRETTADS_WFC_DNS") ?: "") == "95.217.77.181", "DNS variable de entorno");
    retro_variable v{"melonds_firmware_wfc_dns", nullptr};
    CHECK(cb_environment(15, &v) && std::string(v.value ?: "") == "95.217.77.181", "DNS opcion del core melonDS");
    CHECK(g_varsDirty.load(), "DNS marca variable update");
    bool upd = false;
    CHECK(cb_environment(17, &upd) && upd, "GET_VARIABLE_UPDATE devuelve true tras cambio");
    CHECK(!g_varsDirty.load(), "GET_VARIABLE_UPDATE limpia flag");
    upd = true;
    CHECK(cb_environment(17, &upd) && !upd, "GET_VARIABLE_UPDATE false sin cambios");
    Java_com_prettads_emu_PrettaCoreBridge_nativeSetCustomTextures(&g_env, nullptr, JNI_FALSE);
    CHECK(g_varsDirty.load(), "texturas personalizadas marca variable update");
    cb_environment(17, &upd);

    setArg("");
    Java_com_prettads_emu_PrettaCoreBridge_nativeSetWfcDns(&g_env, nullptr, js);
    CHECK(g_dnsPrimary == "95.217.77.181", "DNS vacio no borra valor previo");
    setArg("178.62.43.212");
    Java_com_prettads_emu_PrettaCoreBridge_nativeSetNetworkConfig(&g_env, nullptr, js);
    CHECK(g_dnsPrimary == "178.62.43.212", "nativeSetNetworkConfig usa setWfcDns");
    std::string longDns(300, '1');
    setArg(longDns);
    Java_com_prettads_emu_PrettaCoreBridge_nativeSetWfcDns(&g_env, nullptr, js);
    CHECK(g_dnsPrimary.size() == 127, "DNS largo truncado a 127");

    // --- Pad mask ---
    g_joypadMask = 0; g_padMask = 0; g_lidClosed = false;
    Java_com_prettads_emu_PrettaCoreBridge_nativeSetPadMask(&g_env, nullptr, (jint)(1u<<0 | 1u<<2));
    CHECK(cb_input_state(0, 1, 0, 0) == 1, "pad bit 0");
    CHECK(cb_input_state(0, 1, 0, 1) == 0, "pad bit 1 apagado");
    CHECK(cb_input_state(0, 1, 0, 2) == 1, "pad bit 2");
    CHECK(cb_input_state(0, 1, 0, 256) == 5, "pad mascara completa");
    Java_com_prettads_emu_PrettaCoreBridge_nativeSetButton(&g_env, nullptr, 1, JNI_TRUE);
    CHECK(cb_input_state(0, 1, 0, 256) == 7, "pad combina con botones de pantalla");
    Java_com_prettads_emu_PrettaCoreBridge_nativeSetPadMask(&g_env, nullptr, 0);
    CHECK(cb_input_state(0, 1, 0, 256) == 2, "limpiar pad conserva botones de pantalla");

    // --- Touch ---
    Java_com_prettads_emu_PrettaCoreBridge_nativeTouch(&g_env, nullptr, JNI_TRUE, 0.25f, 0.75f);
    CHECK(g_touchPressed, "touch pressed");
    CHECK(cb_input_state(0, 6, 0, 0) == -16383 && cb_input_state(0, 6, 0, 1) == 16383, "touch normalizado a rango libretro");
    CHECK(cb_input_state(0, 6, 0, 2) == 1, "touch flag");
    Java_com_prettads_emu_PrettaCoreBridge_nativeTouch(&g_env, nullptr, JNI_TRUE, -5.f, 5.f);
    CHECK(cb_input_state(0, 6, 0, 0) == -32767 && cb_input_state(0, 6, 0, 1) == 32767, "touch clamp fuera de rango");
    Java_com_prettads_emu_PrettaCoreBridge_nativeTouch(&g_env, nullptr, JNI_TRUE, NAN, INFINITY);
    CHECK(std::isfinite((float)cb_input_state(0, 6, 0, 0)) && cb_input_state(0, 6, 0, 1) == 32767, "touch NaN/Inf seguro");
    Java_com_prettads_emu_PrettaCoreBridge_nativeTouch(&g_env, nullptr, JNI_FALSE, 0.f, 0.f);
    CHECK(!g_touchPressed && g_touchX == 0 && g_touchY == 0, "touch release");

    // --- Amiibo ---
    const std::string src = root + "/amiibo_test.bin";
    const std::string sysA = g_sysDir + "/sdmc/amiibo/amiibo_active.bin";
    const std::string saveA = g_saveDir + "/Citra/sdmc/amiibo/amiibo_active.bin";
    setArg(root + "/no_existe.bin");
    CHECK(Java_com_prettads_emu_PrettaCoreBridge_nativeLoadAmiibo(&g_env, nullptr, js) == JNI_FALSE, "Amiibo inexistente rechazado");
    writeFile(src, makeAmiibo(true, 100));
    setArg(src);
    CHECK(Java_com_prettads_emu_PrettaCoreBridge_nativeLoadAmiibo(&g_env, nullptr, js) == JNI_FALSE, "Amiibo <540B rechazado");
    writeFile(src, makeAmiibo(false, 540));
    CHECK(Java_com_prettads_emu_PrettaCoreBridge_nativeLoadAmiibo(&g_env, nullptr, js) == JNI_FALSE, "Amiibo sin cabecera NTAG rechazado");
    writeFile(src, makeAmiibo(true, 540));
    CHECK(Java_com_prettads_emu_PrettaCoreBridge_nativeLoadAmiibo(&g_env, nullptr, js) == JNI_TRUE, "Amiibo valido montado");
    struct stat st{};
    CHECK(stat(sysA.c_str(), &st) == 0 && st.st_size == 540, "Amiibo en sysDir/sdmc");
    CHECK(stat(saveA.c_str(), &st) == 0 && st.st_size == 540, "Amiibo en saveDir/Citra/sdmc");
    CHECK(std::string(getenv("PRETTADS_AMIIBO_PATH") ?: "") == src, "Amiibo env var");
    sync3dsSystemFiles();
    CHECK(stat(saveA.c_str(), &st) == 0 && st.st_size == 540, "sync3dsSystemFiles conserva Amiibo");

    // Amiibo cargado antes de nativeLoadGame (directorios aun vacios) -> se difiere
    unlink(sysA.c_str()); unlink(saveA.c_str());
    g_sysDir.clear(); g_saveDir.clear(); g_amiiboMounted = false; g_amiiboPending = false;
    CHECK(Java_com_prettads_emu_PrettaCoreBridge_nativeLoadAmiibo(&g_env, nullptr, js) == JNI_TRUE, "Amiibo antes de cargar juego queda pendiente");
    CHECK(g_amiiboPending, "flag pendiente activo");
    g_sysDir = root + "/sys"; g_saveDir = root + "/save";
    mountAmiiboFromFile(g_amiiboPendingPath);
    g_amiiboPending = false; g_amiiboPendingPath.clear();
    CHECK(stat(sysA.c_str(), &st) == 0 && st.st_size == 540, "Amiibo diferido se monta al arrancar");
    CHECK(stat(saveA.c_str(), &st) == 0 && st.st_size == 540, "Amiibo diferido en saveDir");

    // jstring nulo no debe crashear
    Java_com_prettads_emu_PrettaCoreBridge_nativeSetWfcDns(&g_env, nullptr, nullptr);
    Java_com_prettads_emu_PrettaCoreBridge_nativeSetNetworkConfig(&g_env, nullptr, nullptr);
    CHECK(Java_com_prettads_emu_PrettaCoreBridge_nativeLoadAmiibo(&g_env, nullptr, nullptr) == JNI_FALSE, "jstring nulo seguro");
    CHECK(g_dnsPrimary == std::string(127, '1'), "jstring nulo no altera DNS");

    std::printf("RESULT: %d passed, %d failed\n", g_pass, g_fail);
    return g_fail ? 1 : 0;
}
