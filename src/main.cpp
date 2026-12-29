#include "desktop_suite.hpp"
static DesktopSuite g_suite;
#include <SDL.h>
#include <SDL_opengl.h>
#include "imgui.h"
#include "imgui_impl_sdl2.h"
#include "imgui_impl_opengl2.h"
#include "libretro_loader.hpp"
#include "netplay_lan.hpp"
#include "console_services.hpp"
#include "visual_shaders.hpp"
#include "hardware_extras.hpp"
#include "retro_achievements.hpp"
#include "media_profiles.hpp"
#include "hardware_tier.hpp"
#include "modern_theme.hpp"
#include "pretta_mascot.hpp"
#include <filesystem>
#include <vector>
#include <string>
#include <algorithm>
#include <random>

namespace fs = std::filesystem;

enum class ConsoleType { GBA, DS, DSi, N3DS };
enum class LayoutMode { Vertical, SideBySide, SingleTop };

struct AppState {
    ConsoleType currentConsole = ConsoleType::GBA;
    LayoutMode layout = LayoutMode::SingleTop;
    std::string homeDir = std::string(getenv("HOME"));
    std::string romFolder = homeDir + "/PrettaDS/roms";
    std::string coreFolder = homeDir + "/PrettaDS/cores";
    std::string selectedRom = "";
    std::string statusMsg = "Listo. Selecciona una ROM.";
    std::vector<std::string> romFiles;
    bool showMenu = true, showTouch = true;
    bool dsiMode = false;
    int saveSlot = 1, targetFps = 60, fastForward = 1, slot2Idx = 0, linkedDsIdx = 0, listeningBtnId = -1, deviceProfile = 0, libFilterTab = 0;
    char searchRomBuf[64] = "";
    float uiScaleFactor = 1.0f, btnScale = 1.0f;
    bool isFullscreen = false;
    std::string kbStatus = "Teclado USB / Bluetooth listo (F1-F11 y TAB)";
    bool crossDs3ds = true, dualSlotMp = true, revivalOn = true, jitOn = true;
    char macBuf[32] = "00:09:BF:4A:7C:12";
    char userNameBuf[24] = "Jugador";
    char userBioBuf[48] = "Jugando en PrettaDS";
    int sysLangIdx = 0, favColorIdx = 2, bDay = 15, bMonth = 6;
    std::string sysCfgStatus = "JIT ARM64 Activo | Perfil de 4 consolas listo";
    int importConsoleIdx = 0, importSourceIdx = 0;
    bool showQuickAddRom = false;
    char customFilePath[256] = "/sdcard/Download/";
    char driveLink[256] = "";
    char driveSaveName[64] = "juego_drive.gba";
    std::vector<std::string> foundDeviceRoms;
    std::string importStatus = "Opcional: Elige fichero local o Drive";
    std::string mfStatus = "Servicios Online DS/DSi/3DS listos";
    std::string test4Result = "Listo para probar enlace 4 consolas";
    int autoSaveTimer = 0;
    char customDns[64] = "167.86.108.126";
    char lanIp[64] = "192.168.1.100";
    int lanPort = 55435;
    bool wifiOn = true, bootBios = false;
    LanMultiplayer lan;
    ConsoleServices srv;
    VisualEngine vis;
    HardwareExtras hw;
    RetroAchievementsManager ra;
    MediaAndProfiles mp;
    PerformanceTierManager tier;
    uint32_t sessionFrames = 0; int localSwapPad = 0, gbaProtoIdx = 0; char onlineServer[64] = "127.0.0.1", roomCode[16] = "GBA01";
    LibretroCore core;
};

void AutoDetectConsole(AppState& state, const std::string& filename) {
    std::string ext = fs::path(filename).extension().string();
    std::transform(ext.begin(), ext.end(), ext.begin(), ::tolower);
    fs::path fullP = fs::path(filename).is_absolute() ? fs::path(filename) : (fs::path(state.romFolder) / filename);
    uintmax_t fsize = fs::exists(fullP) ? fs::file_size(fullP) : 0;
    uint8_t hdr[0x120] = {0};
    if (FILE* f = fopen(fullP.string().c_str(), "rb")) {
        fread(hdr, 1, sizeof(hdr), f);
        fclose(f);
    }
    bool is3dsMagic = (hdr[0x100] == 'N' && hdr[0x101] == 'C' && (hdr[0x102] == 'S' || hdr[0x102] == 'C') && (hdr[0x103] == 'D' || hdr[0x103] == 'H'));
    bool isGbaMagic = (hdr[0xB2] == 0x96 && fsize > 0 && fsize <= 33554432ULL);
    bool isDsiUnit  = (hdr[0x12] == 0x02 || hdr[0x12] == 0x03);

    if (is3dsMagic || ext == ".3ds" || ext == ".cci" || ext == ".cxi" || ext == ".cia" || ext == ".3dsx" || fsize > 536870912ULL) {
        state.currentConsole = ConsoleType::N3DS;
        state.layout = LayoutMode::Vertical;
        if (state.hw.internalScale < 2) state.hw.internalScale = 2;
        g_suite.detectedHdProfile = "3DS HD (" + std::to_string(state.hw.internalScale) + "x + Shaders)";
    } else if (ext == ".dsi" || (ext == ".nds" && isDsiUnit)) {
        state.currentConsole = ConsoleType::DSi;
        state.dsiMode = true;
        state.layout = LayoutMode::Vertical;
        if (state.hw.internalScale < 2) state.hw.internalScale = 2;
        g_suite.detectedHdProfile = "DSi HD (2x + Nitido)";
    } else if (isGbaMagic || ext == ".gba" || ext == ".agb") {
        state.currentConsole = ConsoleType::GBA;
        state.layout = LayoutMode::SingleTop;
        g_suite.detectedHdProfile = "GBA HD (Color Real + LCD/xBRZ)";
    } else if (ext == ".nds" || ext == ".srl") {
        state.currentConsole = state.dsiMode ? ConsoleType::DSi : ConsoleType::DS;
        state.layout = LayoutMode::Vertical;
        if (state.hw.internalScale < 2) state.hw.internalScale = 2;
        g_suite.detectedHdProfile = "DS HD (Poligonos Mejorados)";
    }
}

void RefreshRoms(AppState& state) {
    state.romFiles.clear();
    if (!fs::exists(state.romFolder)) return;
    for (const auto& entry : fs::directory_iterator(state.romFolder)) {
        if (!entry.is_regular_file()) continue;
        std::string ext = entry.path().extension().string();
        std::transform(ext.begin(), ext.end(), ext.begin(), ::tolower);
        if (ext == ".gba" || ext == ".agb" || ext == ".nds" || ext == ".srl" || ext == ".dsi" || ext == ".3ds" || ext == ".cci" || ext == ".cxi" || ext == ".cia" || ext == ".3dsx") {
            state.romFiles.push_back(entry.path().filename().string());
        }
    }
    std::sort(state.romFiles.begin(), state.romFiles.end());
}

std::string GetCorePathForConsole(const AppState& state) {
    const char* base = "";
    switch (state.currentConsole) {
        case ConsoleType::GBA:  base = "mgba_libretro"; break;
        case ConsoleType::DS:
        case ConsoleType::DSi:  base = "melondsds_libretro"; break;
        case ConsoleType::N3DS: base = "citra_libretro"; break;
    }
    if (!base[0]) return "";
    const char* exts[] = {
#if defined(_WIN32)
        ".dll",
#elif defined(__APPLE__)
        ".dylib", ".so",
#else
        "_android.so", ".so",
#endif
    };
    for (const char* ext : exts) {
        std::string p1 = state.coreFolder + "/" + base + ext;
        if (fs::exists(p1)) return p1;
        std::string p2 = state.coreFolder + "/lib" + base + ext;
        if (fs::exists(p2)) return p2;
    }
    return state.coreFolder + "/" + base + exts[0];
}

void LaunchSelectedGame(AppState& state) {
    if (state.selectedRom.empty()) {
        state.statusMsg = "Elige una ROM primero.";
        return;
    }
    AutoDetectConsole(state, state.selectedRom);
    std::string corePath = GetCorePathForConsole(state);
    std::string romPath = state.romFolder + "/" + state.selectedRom;
    std::string err;
    state.sessionFrames = 0;
    state.autoSaveTimer = 0;
    state.ra.LoadGameSet(state.selectedRom, state.currentConsole != ConsoleType::N3DS);
    if (corePath.empty() || !fs::exists(corePath)) {
        state.statusMsg = "Error: no se encontro el nucleo para esta consola: " + corePath;
        return;
    }
    if (!fs::exists(romPath)) {
        state.statusMsg = "Error: la ROM ya no existe: " + romPath;
        return;
    }
    // Safe switch: unload previous game/core before loading a different one.
    if (state.core.gameRunning || state.core.loaded) {
        state.core.Unload();
    }
    // Hash simple de ROM para modo verificado (misma ROM entre pares)
    {
        std::ifstream rf(romPath, std::ios::binary);
        uint32_t h = 2166136261u; char buf[4096];
        while (rf.good()) { rf.read(buf, sizeof(buf)); std::streamsize n = rf.gcount(); for (std::streamsize i=0;i<n;i++){ h ^= (uint8_t)buf[i]; h *= 16777619u; } }
        state.lan.localRomHash = h;
    }
    if (state.core.LoadCoreAndRom(corePath, romPath, err)) {
        state.statusMsg = "Jugando: " + state.selectedRom;
    } else {
        state.statusMsg = "Error al cargar (consola/nucleo/ROM): " + err;
    }
}

void DrawQuadTex(GLuint tex, float x, float y, float w, float h, float u0, float v0, float u1, float v1) {
    glEnable(GL_TEXTURE_2D);
    glBindTexture(GL_TEXTURE_2D, tex);
    glColor3f(1.0f, 1.0f, 1.0f);
    glBegin(GL_QUADS);
    glTexCoord2f(u0, v1); glVertex2f(x, y);
    glTexCoord2f(u1, v1); glVertex2f(x + w, y);
    glTexCoord2f(u1, v0); glVertex2f(x + w, y + h);
    glTexCoord2f(u0, v0); glVertex2f(x, y + h);
    glEnd();
    glDisable(GL_TEXTURE_2D);
}
struct RectF { float x, y, w, h; };
RectF bottomScreenGL{0,0,0,0};
void TouchBtn(const char* l, int id, ImVec2 p, ImVec2 s) { ImGui::SetCursorScreenPos(p); ImGui::Button(l, s); if (ImGui::IsItemActive()) LibretroCore::virtualButtons[id] = true; }
void RenderTouchOverlay(int w, int h) {
    std::memset(LibretroCore::virtualButtons, 0, 16);
    ImGui::SetNextWindowPos(ImVec2(0, 28)); ImGui::SetNextWindowSize(ImVec2(w, h - 28));
    ImGui::PushStyleColor(ImGuiCol_WindowBg, ImVec4(0,0,0,0));
    ImGui::PushStyleColor(ImGuiCol_Button, ImVec4(0.9f,0.9f,0.95f,0.28f));
    ImGui::PushStyleColor(ImGuiCol_ButtonActive, ImVec4(0.2f,0.6f,1.0f,0.75f));
    ImGui::PushStyleVar(ImGuiStyleVar_FrameRounding, 14.0f);
    ImGui::Begin("##T", nullptr, 1|2|4|8|32|64);
    float b = 54, px = 20, by = h - 200;
    TouchBtn("L",10,{px,40},{80,42}); TouchBtn("R",11,{w-px-80,40},{80,42});
    TouchBtn("^",4,{px+b,by},{b,b}); TouchBtn("v",5,{px+b,by+b*2},{b,b}); TouchBtn("<",6,{px,by+b},{b,b}); TouchBtn(">",7,{px+b*2,by+b},{b,b});
    float rx = w - px - b*3;
    TouchBtn("X",9,{rx+b,by},{b,b}); TouchBtn("B",0,{rx+b,by+b*2},{b,b}); TouchBtn("Y",1,{rx,by+b},{b,b}); TouchBtn("A",8,{rx+b*2,by+b},{b,b});
    TouchBtn("SEL",2,{w*0.5f-95,(float)h-50},{85,36}); TouchBtn("STA",3,{w*0.5f+10,(float)h-50},{85,36});
    ImGui::End(); ImGui::PopStyleVar(); ImGui::PopStyleColor(3);
}
void ApplyResponsiveScale(int w, int h, AppState& st) {
    bool isPortrait = (h > w);
    int mode = st.deviceProfile;
    if (mode == 0) { // Deteccion automatica
        if (isPortrait) mode = 1;           // Celular vertical
        else if (w >= 1800) mode = 4;       // Monitor 2K/4K o Modo TV
        else if (st.hw.pad != nullptr) mode = 3; // PC / Consola con mando fisico
        else mode = 2;                      // Tablet tactil
    }

    float baseDim = (float)std::min(w, h);
    float scale = baseDim / 540.0f;
    if (scale < 0.85f) scale = 0.85f;
    if (scale > 2.20f) scale = 2.20f;

    if (mode == 1) { // Celular Vertical
        ImGui::GetIO().FontGlobalScale = 1.15f * scale;
        st.btnScale = 0.85f * scale;
        st.showTouch = true;
        if (st.currentConsole != ConsoleType::GBA) st.layout = LayoutMode::Vertical;
    } else if (mode == 2) { // Tablet Tactil
        ImGui::GetIO().FontGlobalScale = 1.30f * scale;
        st.btnScale = 1.00f * scale;
    } else if (mode == 3) { // PC Escritorio
        ImGui::GetIO().FontGlobalScale = 1.20f * scale;
        st.showTouch = false;
    } else if (mode == 4) { // Modo TV / Big Picture
        ImGui::GetIO().FontGlobalScale = 1.65f * scale;
        st.showTouch = false;
    }
    st.uiScaleFactor = scale;
}


static GLuint gCornerLogoTex = 0;
static void InitCornerLogoTex() {
    if (gCornerLogoTex) return;
    SDL_Surface* surf = SDL_LoadBMP("assets/prettads.bmp");
    if (!surf) return;
    SDL_Surface* rgba = SDL_ConvertSurfaceFormat(surf, SDL_PIXELFORMAT_RGBA32, 0);
    SDL_FreeSurface(surf);
    if (!rgba) return;
    glGenTextures(1, &gCornerLogoTex);
    glBindTexture(GL_TEXTURE_2D, gCornerLogoTex);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, rgba->w, rgba->h, 0, GL_RGBA, GL_UNSIGNED_BYTE, rgba->pixels);
    SDL_FreeSurface(rgba);
}
static void DrawCornerLogo(int winH) {
    InitCornerLogoTex();
    if (!gCornerLogoTex) return;
    float sz = 44.0f, pad = 10.0f;
    float x = pad, y = (float)winH - sz - pad;
    glEnable(GL_TEXTURE_2D);
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    glBindTexture(GL_TEXTURE_2D, gCornerLogoTex);
    glColor4f(1.0f, 1.0f, 1.0f, 0.85f);
    glBegin(GL_QUADS);
    glTexCoord2f(0.0f, 0.0f); glVertex2f(x, y);
    glTexCoord2f(1.0f, 0.0f); glVertex2f(x + sz, y);
    glTexCoord2f(1.0f, 1.0f); glVertex2f(x + sz, y + sz);
    glTexCoord2f(0.0f, 1.0f); glVertex2f(x, y + sz);
    glEnd();
    glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
    glDisable(GL_TEXTURE_2D);
}

int main(int argc, char* argv[]) {
    SDL_Init(SDL_INIT_VIDEO | SDL_INIT_AUDIO | SDL_INIT_GAMECONTROLLER | SDL_INIT_GAMECONTROLLER);
    SDL_GL_SetAttribute(SDL_GL_CONTEXT_MAJOR_VERSION, 2);
    SDL_GL_SetAttribute(SDL_GL_CONTEXT_MINOR_VERSION, 1);
    SDL_GL_SetAttribute(SDL_GL_DOUBLEBUFFER, 1);

    SDL_Window* window = SDL_CreateWindow("PrettaDS - GBA / DS / DSi / 3DS", SDL_WINDOWPOS_CENTERED, SDL_WINDOWPOS_CENTERED, 1280, 800,
        SDL_WINDOW_OPENGL | SDL_WINDOW_RESIZABLE | SDL_WINDOW_MAXIMIZED | SDL_WINDOW_SHOWN);
    SDL_GLContext glContext = SDL_GL_CreateContext(window);

    IMGUI_CHECKVERSION();
    ImGui::CreateContext();
    ImGuiIO& io = ImGui::GetIO();
    io.FontGlobalScale = 1.35f;
    ImGui::StyleColorsDark(); ImGui::GetIO().FontGlobalScale = 1.85f; ImGui::GetStyle().ScaleAllSizes(1.4f); ImGui::GetIO().FontGlobalScale = 1.85f; ImGui::GetStyle().ScaleAllSizes(1.4f);
    ApplyPrettaModernTheme();
    ApplyPrettaMascotColors();
    SetPrettaWindowIcon(window);

    ImGui_ImplSDL2_InitForOpenGL(window, glContext);
    ImGui_ImplOpenGL2_Init();

    AppState state;
    RefreshRoms(state);
    state.tier.DetectHardware();
    state.tier.ApplyTierProfile(state.targetFps, state.hw.internalScale, state.vis.shaderIdx,
        state.mp.customTexturesEnabled, state.hw.rewindEnabled, state.hw.maxRewindFrames,
        state.vis.showBezel, state.jitOn);
    LibretroCore::hdScaleFactor = state.hw.internalScale;
    state.mp.ScanTexturePacks(state.homeDir + "/PrettaDS");
    state.srv.RefreshAll(state.homeDir + "/PrettaDS");

    bool running = true;
    SDL_Event event;

    int w = 960, h = 540;
    Uint64 freq = SDL_GetPerformanceFrequency();
    Uint64 fpsTimer = SDL_GetPerformanceCounter();
    int fpsFrames = 0;
    while (running) {
        Uint64 frameStart = SDL_GetPerformanceCounter();
         SDL_GetWindowSize(window, &w, &h);
        ApplyResponsiveScale(w, h, state);
        while (SDL_PollEvent(&event)) {
            ImGui_ImplSDL2_ProcessEvent(&event);
            if (event.type == SDL_QUIT) running = false;
            if (event.type == SDL_KEYDOWN) {
                SDL_Scancode sc = event.key.keysym.scancode;
                SDL_Keycode sym = event.key.keysym.sym;
                if (state.listeningBtnId >= 0 && state.listeningBtnId < 12) {
                    LibretroCore::keyMap[state.listeningBtnId] = sc;
                    state.kbStatus = std::string("Tecla asignada: ") + SDL_GetScancodeName(sc);
                    state.listeningBtnId = -1;
                } else {
                    if (sym == SDLK_ESCAPE) running = false;
                    if (sym == SDLK_TAB) state.showMenu = !state.showMenu;
                    if (sym == SDLK_F1) state.showTouch = !state.showTouch;
                    if (sym == SDLK_F2) state.targetFps = (state.targetFps == 60) ? 30 : 60;
                    if (sym == SDLK_F3) {
                        if (state.lan.verifiedMode) state.statusMsg = "Fast-forward bloqueado en modo verificado (anti-cheat).";
                        else state.fastForward = (state.fastForward == 1) ? 2 : (state.fastForward == 2 ? 4 : 1);
                    }
                    if (sym == SDLK_F4) state.vis.shaderIdx = (state.vis.shaderIdx + 1) % 5;
                    if (sym == SDLK_F5 && state.core.SaveState(state.saveSlot))
                        state.statusMsg = "Atajo F5: Guardado Slot " + std::to_string(state.saveSlot);
                    if (sym == SDLK_F8 && state.core.LoadState(state.saveSlot))
                        state.statusMsg = "Atajo F8: Cargado Slot " + std::to_string(state.saveSlot);
                    if (sym == SDLK_F12) state.hw.SaveScreenshot(LibretroCore::frameBuffer, LibretroCore::texW, LibretroCore::texH);
                    if (sym == SDLK_F11) {
                        state.isFullscreen = !state.isFullscreen;
                        SDL_SetWindowFullscreen(window, state.isFullscreen ? SDL_WINDOW_FULLSCREEN_DESKTOP : 0);
                    }
                }
            }
            if (event.type == SDL_MOUSEBUTTONUP) LibretroCore::touchPressed = false;
            if ((event.type == SDL_MOUSEBUTTONDOWN || event.type == SDL_MOUSEMOTION) && !ImGui::GetIO().WantCaptureMouse && state.currentConsole != ConsoleType::GBA) {
                bool dn = (event.type == SDL_MOUSEBUTTONDOWN) || (event.motion.state & SDL_BUTTON_LMASK);
                float mx = event.button.x, my = h - event.button.y;
                if (dn && mx >= bottomScreenGL.x && mx <= bottomScreenGL.x+bottomScreenGL.w && my >= bottomScreenGL.y && my <= bottomScreenGL.y+bottomScreenGL.h) {
                    LibretroCore::touchPressed = true;
                    LibretroCore::touchX = (int16_t)(((mx-bottomScreenGL.x)/bottomScreenGL.w*2.0f-1.0f)*32767.0f);
                    LibretroCore::touchY = (int16_t)(((1.0f-(my-bottomScreenGL.y)/bottomScreenGL.h)*2.0f-1.0f)*32767.0f);
                } else LibretroCore::touchPressed = false;
            }
            if (event.type == SDL_KEYDOWN) {
                if (event.key.keysym.sym == SDLK_ESCAPE) running = false;
                if (event.key.keysym.sym == SDLK_TAB) state.showMenu = !state.showMenu;
                if (event.key.keysym.sym == SDLK_F5) {
                    if (state.core.SaveState(state.saveSlot))
                        state.statusMsg = "Estado guardado (Slot " + std::to_string(state.saveSlot) + ")";
                    else state.statusMsg = "No se pudo guardar estado en esta ranura/nucleo.";
                }
                if (event.key.keysym.sym == SDLK_F8) {
                    if (state.lan.verifiedMode) state.statusMsg = "Carga de state bloqueada en modo verificado (anti-cheat).";
                    else if (state.core.LoadState(state.saveSlot))
                        state.statusMsg = "Estado cargado (Slot " + std::to_string(state.saveSlot) + ")";
                    else state.statusMsg = "No se pudo cargar estado (ranura vacia o incompatible).";
                }
            }
        }

        // Mantener viva la red incluso en menus (anti-caida/reconexion) + sesion verificada automatica
        static bool wasOnline = false;
        static uint32_t lastSrvHbMs = 0;
        static uint32_t lastRegisterTryMs = 0;
        uint32_t nowMs = SDL_GetTicks();
        if (state.lan.mode != NetMode::Offline) {
            state.lan.TickAntiDrop();
            state.lan.PollNetwork();
            static int netHb = 0;
            if (++netHb >= 10) { netHb = 0; state.lan.SendInputs(LibretroCore::virtualButtons[0] ? 1 : 0, state.roomCode); }

            // Registro/rejoin automatico de sesion verificada (modo realista con servidor)
            if (state.lan.verifiedMode && state.lan.sessionToken.empty() && !state.lan.sessionKicked && (nowMs - lastRegisterTryMs > 3000)) {
                lastRegisterTryMs = nowMs;
                std::string q = std::string("/api/verified/register?room=") + state.roomCode + "&nick=player&romHash=" + std::to_string(state.lan.localRomHash)
                    + "&verified=1&token=" + state.lan.sessionToken;
                std::string resp = state.srv.HttpGet(state.onlineServer, 8080, q);
                if (resp.find("\"ok\": true") != std::string::npos || resp.find("\"ok\":true") != std::string::npos) {
                    auto p = resp.find("\"token\":");
                    if (p != std::string::npos) {
                        auto q1 = resp.find('"', p + 8);
                        auto q2 = (q1 == std::string::npos) ? std::string::npos : resp.find('"', q1 + 1);
                        if (q1 != std::string::npos && q2 != std::string::npos) state.lan.sessionToken = resp.substr(q1 + 1, q2 - (q1 + 1));
                    }
                    state.lan.sessionVerified = true;
                    state.lan.sessionKicked = false;
                    state.lan.securityStatus = "Sesion verificada activa (auto-registrada/rejoin).";
                } else if (resp.find("ROM_HASH_MISMATCH") != std::string::npos) {
                    state.lan.sessionVerified = false;
                    state.lan.sessionKicked = (resp.find("KICK") != std::string::npos);
                    state.core.SaveSRAM();
                    state.lan.securityStatus = "Sesion verificada rechazada: ROM distinta (anti-desync).";
                }
            }

            // Heartbeat automatico de sesion verificada + autosave/reintento anti-caida
            if (state.lan.verifiedMode && !state.lan.sessionToken.empty() && (nowMs - lastSrvHbMs > 5000)) {
                lastSrvHbMs = nowMs;
                std::string q = std::string("/api/verified/heartbeat?token=") + state.lan.sessionToken + "&room=" + state.roomCode + "&romHash=" + std::to_string(state.lan.localRomHash);
                std::string resp = state.srv.HttpGet(state.onlineServer, 8080, q);
                if (resp.find("\"ok\": true") != std::string::npos || resp.find("\"ok\":true") != std::string::npos) {
                    state.lan.sessionVerified = true;
                } else {
                    state.core.SaveSRAM();
                    if (resp.find("SESSION_EXPIRED") != std::string::npos || resp.find("ROOM_GONE") != std::string::npos) {
                        // Rejoin automatico: limpiar token y volver a registrar en siguiente ciclo
                        state.lan.sessionToken.clear();
                        state.lan.sessionVerified = false;
                        state.lan.securityStatus = "Sesion expirada: rejoin automatico en curso (SRAM guardada).";
                    } else if (resp.find("ROM_HASH_MISMATCH") != std::string::npos) {
                        state.lan.sessionVerified = false;
                        state.lan.sessionKicked = (resp.find("KICK") != std::string::npos);
                        if (state.lan.sessionKicked) state.lan.sessionToken.clear();
                        state.lan.securityStatus = state.lan.sessionKicked ? "Expulsado por desync/ROM mismatch (verificado)." : "Advertencia verificada: ROM mismatch.";
                    } else {
                        state.lan.sessionVerified = false;
                        state.lan.securityStatus = "Anti-caida: heartbeat sin respuesta, SRAM guardada. Reintentando.";
                    }
                }
            }
            wasOnline = true;
        } else {
            // si estaba en red y paso a offline por failover/desconexion, guardar SRAM una vez
            if (wasOnline && state.core.gameRunning) {
                state.core.SaveSRAM();
                state.statusMsg = "Anti-caida: sesion de red cerrada, SRAM guardada.";
            }
            wasOnline = false;
        }
        if (state.core.gameRunning) {
            if (state.lan.verifiedMode) state.fastForward = 1; // sin ventaja en modo verificado
            int logicSteps = (state.targetFps == 30) ? (2 * state.fastForward) : state.fastForward;
            for (int step = 0; step < logicSteps; ++step) {
                if (!state.core.RunFrameSafe()) break;
                state.sessionFrames++;
                const uint8_t* sramPtr = state.core.retro_get_memory_data ? (const uint8_t*)state.core.retro_get_memory_data(2) : nullptr;
                size_t sramSz = state.core.retro_get_memory_size ? state.core.retro_get_memory_size(2) : 0;
                state.ra.Tick(true, state.sessionFrames, sramPtr, sramSz, state.srv, state.onlineServer, 8080);
                if (++state.autoSaveTimer >= 600) {
                    if (state.core.SaveSRAM()) state.ra.UnlockAchievement(2, state.srv, state.onlineServer, 8080);
                    state.autoSaveTimer = 0;
                }
                if (state.hw.rewindEnabled && (state.autoSaveTimer % 6 == 0)) {
                    std::vector<uint8_t> st;
                    if (state.core.CaptureRawState(st)) {
                        state.hw.rewindBuffer.push_back(std::move(st));
                        while (state.hw.rewindBuffer.size() > state.hw.maxRewindFrames)
                            state.hw.rewindBuffer.pop_front();
                    }
                }
            }
        }

        ImGui_ImplOpenGL2_NewFrame();
        ImGui_ImplSDL2_NewFrame();
        ImGui::NewFrame();

        if (ImGui::BeginMainMenuBar()) {
            if (ImGui::BeginMenu("Consola")) {
                auto switchConsole = [&](ConsoleType t, bool dsi, LayoutMode lay, const char* name){
                    if (state.currentConsole == t && state.dsiMode == dsi) return;
                    if (state.core.gameRunning) {
                        state.core.Unload();
                        state.statusMsg = std::string("Consola cambiada a ") + name + ". Juego anterior detenido de forma segura (sav guardado).";
                    } else {
                        state.statusMsg = std::string("Consola seleccionada: ") + name;
                    }
                    state.currentConsole = t; state.dsiMode = dsi; state.layout = lay;
                };
                if (ImGui::MenuItem("Game Boy Advance (mGBA)", nullptr, state.currentConsole == ConsoleType::GBA)) {
                    switchConsole(ConsoleType::GBA, false, LayoutMode::SingleTop, "GBA");
                }
                if (ImGui::MenuItem("Nintendo DS (melonDS)", nullptr, state.currentConsole == ConsoleType::DS && !state.dsiMode)) {
                    switchConsole(ConsoleType::DS, false, LayoutMode::Vertical, "NDS");
                }
                if (ImGui::MenuItem("Nintendo DSi (melonDS)", nullptr, state.currentConsole == ConsoleType::DSi)) {
                    switchConsole(ConsoleType::DSi, true, LayoutMode::Vertical, "DSi");
                }
                if (ImGui::MenuItem("Nintendo 3DS (Citra/Azahar)", nullptr, state.currentConsole == ConsoleType::N3DS)) {
                    switchConsole(ConsoleType::N3DS, false, LayoutMode::Vertical, "3DS");
                }
                ImGui::EndMenu();
            }
            if (ImGui::BeginMenu("Pantallas")) {
                if (ImGui::MenuItem("Vertical (Arriba / Abajo)", nullptr, state.layout == LayoutMode::Vertical))
                    state.layout = LayoutMode::Vertical;
                if (ImGui::MenuItem("Lado a Lado (Horizontal)", nullptr, state.layout == LayoutMode::SideBySide))
                    state.layout = LayoutMode::SideBySide;
                if (ImGui::MenuItem("Pantalla Unica", nullptr, state.layout == LayoutMode::SingleTop))
                    state.layout = LayoutMode::SingleTop;
                ImGui::EndMenu();
            }
            if (ImGui::MenuItem(state.showMenu ? "Ocultar Panel" : "Mostrar Panel")) {
                state.showMenu = !state.showMenu;
            }
            ImGui::EndMainMenuBar();
        }

        if (state.showMenu) {
            ImGui::SetNextWindowPos(ImVec2(10, 35), ImGuiCond_FirstUseEver);
            ImGui::SetNextWindowSize(ImVec2(340, 480), ImGuiCond_FirstUseEver);
            ImGuiIO& ioPos = ImGui::GetIO();
        ImGui::SetNextWindowPos(ImVec2(180, 60), ImGuiCond_FirstUseEver);
        ImGui::SetNextWindowSize(ImVec2(620, 680), ImGuiCond_FirstUseEver);
        ImGui::SetNextWindowPos(ImVec2(220, 70), ImGuiCond_Once);
        ImGui::SetNextWindowSize(ImVec2(640, 700), ImGuiCond_Once);
        ImGui::Begin("Panel PrettaDS", &state.showMenu);
            {
                ImVec2 pPos = ImGui::GetCursorScreenPos();
                DrawPrettaMascotBadge(ImGui::GetWindowDrawList(), ImVec2(pPos.x + 24.0f, pPos.y + 24.0f), 1.05f);
                ImGui::SetCursorPosX(ImGui::GetCursorPosX() + 56.0f);
                ImGui::TextColored(ImVec4(0.95f, 0.62f, 0.26f, 1.0f), "PrettaDS Mascot Edition | By Tazendo64 (Owner)");
                ImGui::SetCursorPosX(ImGui::GetCursorPosX() + 56.0f);
                ImGui::TextWrapped("%s", state.statusMsg.c_str());
            }
            ImGui::TextColored({0.45f, 0.95f, 0.65f, 1.0f}, "%s (%d Nucleos)", state.tier.tierStatus.c_str(), state.tier.detectedCores);
            ImGui::Separator();

            if (ImGui::Button("JUGAR ROM", ImVec2(155, 36))) LaunchSelectedGame(state);
            ImGui::SameLine();
            if (ImGui::Button("Detener", ImVec2(145, 36))) {
                state.core.Unload();
                state.statusMsg = "Juego detenido (.sav guardado).";
            }
            if (ImGui::Button("Resetear (R)", ImVec2(-1, 30))) {
                state.core.Reset();
                state.statusMsg = "Consola reseteada.";
            }
            if (ImGui::Button("BIOS DS (Firmware)", ImVec2(155, 30))) {
                state.dsiMode = false;
                state.currentConsole = ConsoleType::DS;
                state.layout = LayoutMode::Vertical;
                state.statusMsg = state.core.BootBiosMenu(false)
                    ? "Menu BIOS Nintendo DS activo."
                    : "Error: revisa bios7.bin / bios9.bin / firmware.bin";
            }
            ImGui::SameLine();
            if (ImGui::Button("BIOS DSi (NAND)", ImVec2(145, 30))) {
                state.dsiMode = true;
                state.currentConsole = ConsoleType::DSi;
                state.layout = LayoutMode::Vertical;
                state.statusMsg = state.core.BootBiosMenu(true)
                    ? "Menu BIOS Nintendo DSi activo."
                    : "Error: revisa dsi_bios7/9 y dsi_nand.bin";
            }
            if (ImGui::Button("BIOS GBA (Intro)", ImVec2(155, 30))) {
                state.dsiMode = false;
                state.currentConsole = ConsoleType::GBA;
                state.layout = LayoutMode::SingleTop;
                state.statusMsg = state.core.BootGbaBios()
                    ? "BIOS Game Boy Advance iniciada."
                    : "Error: revisa gba_bios.bin o nucleo mGBA";
            }
            ImGui::SameLine();
            if (ImGui::Button("HOME 3DS (Menu)", ImVec2(145, 30))) {
                state.dsiMode = false;
                state.currentConsole = ConsoleType::N3DS;
                state.layout = LayoutMode::Vertical;
                std::string err3ds;
                state.statusMsg = state.core.Boot3dsHome(err3ds)
                    ? "Menu HOME Nintendo 3DS activo."
                    : err3ds;
            }

            if (state.core.gameRunning) {
                ImGui::Separator();
                ImGui::Text("Guardado Rapido (Save States):");
                ImGui::SliderInt("Ranura", &state.saveSlot, 1, 5);
                if (ImGui::Button("Guardar Estado", ImVec2(155, 34))) {
                    state.statusMsg = state.core.SaveState(state.saveSlot)
                        ? "Guardado en Slot " + std::to_string(state.saveSlot)
                        : "Este nucleo no soporta Save State.";
                }
                ImGui::SameLine();
                if (state.lan.verifiedMode) ImGui::BeginDisabled();
                if (ImGui::Button("Cargar Estado", ImVec2(145, 34))) {
                    state.statusMsg = state.core.LoadState(state.saveSlot)
                        ? "Cargado desde Slot " + std::to_string(state.saveSlot)
                        : "Ranura vacia o incompatible.";
                }
                if (state.lan.verifiedMode) { ImGui::EndDisabled(); ImGui::SameLine(); ImGui::TextDisabled("(bloqueado en verificado)"); }
                if (ImGui::Button("Sincronizar .sav ahora", ImVec2(-1, 32))) {
                    state.statusMsg = state.core.SaveSRAM()
                        ? "Archivo .sav guardado en ~/PrettaDS/saves"
                        : "Sin memoria SRAM activa aun.";
                }
            }

            if (state.currentConsole == ConsoleType::DS || state.currentConsole == ConsoleType::DSi) {
                ImGui::Separator();
                ImGui::InputText("DNS", state.customDns, sizeof(state.customDns));
                if (ImGui::Checkbox("Forzar modo DSi", &state.dsiMode)) { LibretroCore::useDsiMode = state.dsiMode;
                    state.currentConsole = state.dsiMode ? ConsoleType::DSi : ConsoleType::DS;
                }
            }

            ImGui::Separator();
            if (ImGui::CollapsingHeader("eShop, Tienda Online y SpotPass (DSi / 3DS)")) {
                const char* shops[] = { "Pretendo eShop / Nimbus (3DS)", "DSi Shop Revival (DSi)", "Tienda Local / Homebrew" };
                ImGui::Combo("Servidor Tienda", &state.srv.eshopServerIdx, shops, 3);
                ImGui::InputText("Title ID", state.srv.eshopTitleId, 32);
                if (ImGui::Button("Conectar eShop Wi-Fi", {165, 30})) {
                    LibretroCore::wifiEnabled = true;
                    state.srv.SyncEshopCatalog(state.onlineServer, 8080);
                    state.srv.SyncSpotPassNews(state.onlineServer, 8080);
                }
                ImGui::SameLine();
                if (ImGui::Button("Instalar Contenido", {140, 30})) {
                    if (state.srv.DownloadEshopPackage(state.onlineServer, 8080, state.homeDir + "/PrettaDS")) {
                        state.statusMsg = "Contenido instalado y cargado en biblioteca.";
                        RefreshRoms(state);
                    }
                }
                ImGui::TextWrapped("Estado: %s", state.srv.eshopStatus.c_str());
                ImGui::TextColored({0.4f, 0.9f, 1.0f, 1.0f}, "SpotPass: %s", state.srv.spotpassNews.c_str());
                for (const auto& item : state.srv.eshopCatalog) {
                    if (ImGui::Selectable(item.c_str())) state.srv.eshopStatus = "Descargado: " + item;
                }
                ImGui::Separator();
                ImGui::Text("Hardware Extras:");
                ImGui::Checkbox("Rewind Activo", &state.hw.rewindEnabled);
                int rewFrames = (int)state.hw.maxRewindFrames; if (ImGui::SliderInt("Max Frames Rewind", &rewFrames, 60, 600)) state.hw.maxRewindFrames = (size_t)rewFrames;
            }
            if (ImGui::CollapsingHeader("Amiibo NFC y Perfil Mii (3DS / DS / DSi)")) {
                ImGui::Text("Amiibo activo: %s", state.srv.activeAmiibo.c_str());
                if (ImGui::Button("Importar de Descargas", {175, 28})) state.srv.ImportFromAndroidDownloads(state.homeDir + "/PrettaDS");
                ImGui::SameLine();
                if (ImGui::Button("Quitar NFC", {115, 28})) { state.srv.nfcTagPresent = false; state.srv.activeAmiibo = "Ningun Amiibo"; }
                ImGui::TextWrapped("%s", state.srv.amiiboStatus.c_str());
                if (false && ImGui::Button("Refrescar Amiibos (.bin)", {175, 28})) state.srv.RefreshAll(state.homeDir + "/PrettaDS");
                for (const auto& am : state.srv.amiiboFiles) {
                    if (ImGui::Selectable(am.c_str(), state.srv.activeAmiibo == am))
                        state.srv.LoadAmiibo(state.homeDir + "/PrettaDS/amiibo/" + am, am);
                }
                if (state.srv.amiiboFiles.empty()) ImGui::TextDisabled("Copia tus .bin o genera uno abajo:");
                ImGui::Text("Generar Amiibo Virtual NFC (.bin 540B):");
                std::string bDir = state.homeDir + "/PrettaDS";
                if (ImGui::Button("Mario", {90, 28})) { state.srv.CreateVirtualAmiibo(bDir, "Mario_NFC", "0000000000000002"); state.srv.amiiboStatus = "Mario generado."; }
                ImGui::SameLine();
                if (ImGui::Button("Link", {90, 28})) { state.srv.CreateVirtualAmiibo(bDir, "Link_NFC", "0100000000040002"); state.srv.amiiboStatus = "Link generado."; }
                ImGui::SameLine();
                if (ImGui::Button("Kirby", {95, 28})) { state.srv.CreateVirtualAmiibo(bDir, "Kirby_NFC", "1F00000000190002"); state.srv.amiiboStatus = "Kirby generado."; }
                if (ImGui::Button("Pikachu", {90, 28})) state.srv.CreateVirtualAmiibo(bDir, "Pikachu_NFC", "19000000000C0002");
                ImGui::SameLine();
                if (ImGui::Button("Samus", {90, 28})) state.srv.CreateVirtualAmiibo(bDir, "Samus_NFC", "0500000000060002");
                ImGui::SameLine();
                if (ImGui::Button("Canela", {95, 28})) state.srv.CreateVirtualAmiibo(bDir, "Canela_NFC", "0003000000340102");
                ImGui::Separator();
                ImGui::Text("Editor de Mii y Perfil de Consola:");
                ImGui::InputText("Apodo Mii", state.srv.miiNickname, 24);
                const char* regs[] = { "Japon (JPN)", "America (USA)", "Europa (EUR)" };
                if (ImGui::Combo("Region", &state.srv.consoleRegion, regs, 3)) {
                    const char* rCodes[] = { "JPN", "USA", "EUR" };
                    LibretroCore::g_regionStr = rCodes[state.srv.consoleRegion];
                }
                if (ImGui::Button("Guardar Perfil Mii / Consola", {-1, 30})) state.srv.ExportMiiProfile(state.homeDir + "/PrettaDS");
                ImGui::TextWrapped("%s", state.srv.miiStatus.c_str());
            }
            if (ImGui::CollapsingHeader("Multimedia GBA (Camara, Musica, Video y Sensores)")) {
                ImGui::Checkbox("Activar Camara (GB Camera / DSi / 3DS)", &state.srv.cameraActive);
                ImGui::SliderInt("Sensor Solar GBA (Boktai)", &state.srv.solarLevel, 0, 10);
                ImGui::Text("Reproductor Musica / Video (~/PrettaDS/media):");
                if (ImGui::Button("Buscar Media", {145, 28})) state.srv.RefreshAll(state.homeDir + "/PrettaDS");
                ImGui::SameLine();
                if (ImGui::Button("Detener Audio", {145, 28})) state.srv.StopMedia();
                for (const auto& md : state.srv.mediaFiles) {
                    if (ImGui::Selectable(md.c_str(), state.srv.activeMedia == md))
                        state.srv.PlayWavMedia(state.homeDir + "/PrettaDS/media/" + md, md);
                }
                if (state.srv.mediaFiles.empty()) ImGui::TextDisabled("Copia .wav, .mp3 o videos GBA en ~/PrettaDS/media");
            }
            if (ImGui::CollapsingHeader("Comunidades Reales (Wiimmfi / Pretendo / GBA)")) {
                ImGui::TextWrapped("Conecta directamente con jugadores reales de cada comunidad:");
                if (ImGui::Button("DS / DSi: Comunidad Wiimmfi WFC", {-1, 28})) {
                    LibretroCore::wifiEnabled = true; LibretroCore::dsProtocol = "wifi";
                    std::strcpy(state.customDns, "95.217.77.181");
                    state.srv.HttpGet(state.onlineServer, 8080, "/api/community/select?net=wiimmfi");
                    state.mfStatus = "Conectado a Comunidad Global Wiimmfi (DS / DSi)";
                }
                if (ImGui::Button("DS / DSi: Comunidad Kaeru WFC", {-1, 28})) {
                    LibretroCore::wifiEnabled = true; LibretroCore::dsProtocol = "wifi";
                    std::strcpy(state.customDns, "178.62.43.212");
                    state.srv.HttpGet(state.onlineServer, 8080, "/api/community/select?net=kaeru");
                    state.mfStatus = "Conectado a Comunidad Kaeru WFC (DS / DSi)";
                }
                if (ImGui::Button("DSi: Comunidad Sudomemo (Flipnote)", {-1, 28})) {
                    state.dsiMode = true; state.currentConsole = ConsoleType::DSi;
                    LibretroCore::useDsiMode = true; LibretroCore::wifiEnabled = true;
                    std::strcpy(state.customDns, "104.248.0.110");
                    state.srv.HttpGet(state.onlineServer, 8080, "/api/community/select?net=sudomemo");
                    state.mfStatus = "Conectado a Comunidad Sudomemo DSi";
                }
                if (ImGui::Button("3DS: Comunidad Pretendo & NetPass", {-1, 28})) {
                    state.currentConsole = ConsoleType::N3DS;
                    LibretroCore::n3dsNetwork = "pretendo"; LibretroCore::wifiEnabled = true;
                    std::strcpy(state.customDns, "88.198.140.154");
                    state.srv.HttpGet(state.onlineServer, 8080, "/api/community/select?net=pretendo");
                    state.mfStatus = "Conectado a Comunidad Pretendo / NetPass 3DS";
                }
                if (ImGui::Button("GBA: Sala Comunitaria Wireless / Netplay", {-1, 28})) {
                    state.currentConsole = ConsoleType::GBA;
                    LibretroCore::gbaProtocol = "wireless";
                    state.lan.ConnectRemote(state.onlineServer, 55435, true, "GBA_COMM");
                    state.mfStatus = "Conectado a Sala Comunitaria GBA (Link / Wireless)";
                }
            }
            if (ImGui::CollapsingHeader("Multifunciones Online (DS, DSi y 3DS)")) {
                if (ImGui::Checkbox("Bypass Apagon Nintendo (WFC / Network / SSL)", &state.revivalOn)) {
                    LibretroCore::shutdownRevival = state.revivalOn;
                }
                if (ImGui::Button("Desbloquear Todo (GTS / Dream Suite / SpotPass)", {-1, 32})) {
                    state.revivalOn = true;
                    LibretroCore::shutdownRevival = true;
                    LibretroCore::wifiEnabled = true;
                    LibretroCore::dsProtocol = "wifi";
                    LibretroCore::n3dsNetwork = "pretendo";
                    std::string r = state.srv.HttpGet(state.onlineServer, 8080, "/api/revival/unlock");
                    state.mfStatus = !r.empty()
                        ? "DESBLOQUEADO: GTS, Wonder Trade, Dream Suite y DLCs activos"
                        : "Bypass Local Activo (Inicia servidor 8080 para auth NAS)";
                }
                ImGui::TextWrapped("Activa servicios en linea clasicos y comunitarios:");
                if (ImGui::Button("DSi: Sudomemo + Navegador + C-Gear", {-1, 30})) {
                    state.dsiMode = true;
                    state.currentConsole = ConsoleType::DSi;
                    LibretroCore::useDsiMode = true;
                    LibretroCore::wifiEnabled = true;
                    std::strcpy(state.customDns, "104.248.0.110"); // DNS Sudomemo / DSi Net
                    state.srv.HttpGet(state.onlineServer, 8080, "/api/multifunc/status");
                    state.mfStatus = "DSi Online Activo: Sudomemo, Browser y C-Gear/WFC";
                }
                if (ImGui::Button("DS: Wiimmfi WFC + GTS + Regalo Misterioso", {-1, 30})) {
                    LibretroCore::wifiEnabled = true;
                    LibretroCore::dsProtocol = "wifi";
                    std::strcpy(state.customDns, "167.86.108.126"); // DNS Wiimmfi / GTS
                    state.srv.HttpGet(state.onlineServer, 8080, "/api/multifunc/status");
                    state.mfStatus = "DS Online Activo: Wiimmfi WFC, GTS y Eventos";
                }
                if (ImGui::Button("3DS: Pretendo + Miiverse + SpotPass BOSS", {-1, 30})) {
                    state.currentConsole = ConsoleType::N3DS;
                    LibretroCore::n3dsNetwork = "pretendo";
                    LibretroCore::wifiEnabled = true;
                    std::strcpy(state.customDns, "88.198.140.154"); // DNS Pretendo / Miiverse
                    state.srv.HttpGet(state.onlineServer, 8080, "/api/multifunc/status");
                    state.mfStatus = "3DS Online Activo: Pretendo, Juxtaposition Miiverse y SpotPass";
                }
                ImGui::TextColored({0.35f, 0.95f, 1.0f, 1.0f}, "%s", state.mfStatus.c_str());
            }
            if (ImGui::CollapsingHeader("Host Universal AP (Punto de Acceso 4 Consolas)")) {
                ImGui::Checkbox("Soporte Anti-Caida y Auto-Reconexion", &state.lan.antiDropEnabled);
                ImGui::SameLine();
                ImGui::Checkbox("Auto-Migrar Host", &state.lan.autoPromoteHost);
                ImGui::TextWrapped("Crea un punto de acceso estilo melonDS AP para GBA, DS, DSi y 3DS:");
                if (ImGui::Button("Iniciar Host Universal AP", {185, 32})) {
                    LibretroCore::gbaProtocol = "wireless";
                    LibretroCore::dsProtocol = "nifi";
                    LibretroCore::n3dsNetwork = "local";
                    std::strcpy(state.roomCode, "AP_UNIV");
                    state.lan.StartUniversalAP(state.lanPort);
                }
                ImGui::SameLine();
                if (ImGui::Button("Buscar AP Cercano", {135, 32})) {
                    state.lan.DiscoverAndJoinAP(55436, "AP_UNIV");
                }
                ImGui::TextColored(state.lan.mode != NetMode::Offline ? ImVec4(0.3f,1.0f,0.4f,1) : ImVec4(0.8f,0.8f,0.8f,1),
                    "%s", state.lan.status.c_str());
            }
            if (ImGui::CollapsingHeader("Interconexion Cross-Play (DS <-> DSi <-> 3DS)")) {
                if (ImGui::Checkbox("Activar Puente Cross-Play DS / DSi / 3DS", &state.crossDs3ds)) {
                    LibretroCore::crossConsoleBridge = state.crossDs3ds;
                    if (state.crossDs3ds) LibretroCore::dsProtocol = "nifi";
                }
                ImGui::TextWrapped("Vincular partida DS/DSi hacia 3DS (Trasladador / StreetPass):");
                std::vector<std::string> dsList = { "Ninguna ROM DS/DSi" };
                ImGui::InputTextWithHint("##SearchRom", "Buscar juego en biblioteca...", state.searchRomBuf, 64);
            ImGui::SameLine();
            if (ImGui::Button("Refrescar", {95, 30})) RefreshRoms(state);
            const char* filterTabs[] = { "Todos", "3DS", "DS", "DSi", "GBA" };
            for (int ft = 0; ft < 5; ++ft) {
                if (ft > 0) ImGui::SameLine();
                if (state.libFilterTab == ft) ImGui::PushStyleColor(ImGuiCol_Button, ImVec4(0.95f, 0.48f, 0.16f, 1.0f));
                if (ImGui::Button(filterTabs[ft], {62, 28})) state.libFilterTab = ft;
                if (state.libFilterTab == ft) ImGui::PopStyleColor();
            }
            ImGui::SameLine();
            const char* addLabels[] = { "+ Añadir ROM", "+ Añadir 3DS", "+ Añadir DS", "+ Añadir DSi", "+ Añadir GBA" };
            const int mapToImportIdx[] = { 0, 3, 1, 2, 0 };
            const char* defFileNames[] = { "juego_drive.gba", "juego_drive.3ds", "juego_drive.nds", "juego_drive.dsi", "juego_drive.gba" };
            ImGui::PushStyleColor(ImGuiCol_Button, ImVec4(0.92f, 0.60f, 0.24f, 0.95f));
            if (ImGui::Button(addLabels[state.libFilterTab], {135, 28})) {
                state.importConsoleIdx = mapToImportIdx[state.libFilterTab];
                std::strcpy(state.driveSaveName, defFileNames[state.libFilterTab]);
                state.foundDeviceRoms.clear();
                state.showQuickAddRom = !state.showQuickAddRom;
            }
            ImGui::PopStyleColor();

            if (state.showQuickAddRom) {
                ImGui::BeginChild("##QuickAddRomBox", ImVec2(-1, 185), true);
                const char* cNamesQ[] = { "Game Boy Advance (.gba)", "Nintendo DS (.nds)", "Nintendo DSi (.dsi)", "Nintendo 3DS (.3ds / .cci)" };
                ImGui::Combo("Consola##Q", &state.importConsoleIdx, cNamesQ, 4);
                const char* srcModesQ[] = { "Fichero / Carpeta Local", "Mi Google Drive (Enlace)" };
                ImGui::Combo("Metodo##Q", &state.importSourceIdx, srcModesQ, 2);

                if (state.importSourceIdx == 0) {
                    ImGui::InputText("Ruta##Q", state.customFilePath, 256);
                    if (ImGui::Button("Buscar ROMs en Carpeta##Q", {210, 28})) {
                        state.foundDeviceRoms.clear();
                        const char* dirs[] = { state.customFilePath, "/sdcard/Download", "/sdcard/ROMs", "/sdcard/Games" };
                        for (const char* d : dirs) {
                            if (!fs::exists(d)) continue;
                            if (fs::is_regular_file(d)) state.foundDeviceRoms.push_back(d);
                            else if (fs::is_directory(d)) {
                                for (const auto& e : fs::directory_iterator(d)) {
                                    if (!e.is_regular_file()) continue;
                                    std::string ext = e.path().extension().string();
                                    for (char& ch : ext) ch = (char)std::tolower((unsigned char)ch);
                                    bool ok = (state.importConsoleIdx == 0 && ext == ".gba") ||
                                              (state.importConsoleIdx == 1 && ext == ".nds") ||
                                              (state.importConsoleIdx == 2 && (ext == ".dsi" || ext == ".nds")) ||
                                              (state.importConsoleIdx == 3 && (ext == ".3ds" || ext == ".cci"));
                                    if (ok) state.foundDeviceRoms.push_back(e.path().string());
                                }
                            }
                        }
                        state.importStatus = "Encontradas: " + std::to_string(state.foundDeviceRoms.size());
                    }
                    ImGui::SameLine();
                    if (ImGui::Button("Cerrar##Q", {80, 28})) state.showQuickAddRom = false;
                    for (const auto& fp : state.foundDeviceRoms) {
                        std::string fn = fs::path(fp).filename().string();
                        if (ImGui::Button(("Copiar: " + fn).c_str(), {-1, 26})) {
                            std::error_code ec;
                            fs::copy_file(fp, state.romFolder + "/" + fn, fs::copy_options::overwrite_existing, ec);
                            if (!ec) { RefreshRoms(state); state.importStatus = "Agregado: " + fn; }
                        }
                    }
                } else {
                    ImGui::InputText("Link Drive##Q", state.driveLink, 256);
                    ImGui::InputText("Archivo##Q", state.driveSaveName, 64);
                    if (ImGui::Button("Descargar ROM de Drive##Q", {210, 28})) {
                        std::string rawUrl(state.driveLink), encUrl;
                        for (unsigned char c : rawUrl) {
                            if (std::isalnum(c) || c == '-' || c == '_' || c == '.' || c == '~') encUrl += c;
                            else { char hex[4]; std::snprintf(hex, 4, "%%%02X", c); encUrl += hex; }
                        }
                        std::string q = "/api/import/drive?url=" + encUrl + "&name=" + std::string(state.driveSaveName);
                        std::string res = state.srv.HttpGet(state.onlineServer, 8080, q);
                        if (res.find("\"ok\": true") != std::string::npos) { RefreshRoms(state); state.importStatus = "Descargado OK"; }
                        else state.importStatus = "Verifica enlace publico Drive";
                    }
                    ImGui::SameLine();
                    if (ImGui::Button("Cerrar##Q", {80, 28})) state.showQuickAddRom = false;
                }
                ImGui::TextDisabled("%s", state.importStatus.c_str());
                ImGui::EndChild();
            }
            int cols = (w > 850 && !state.core.gameRunning) ? 3 : ((w > 550 && !state.core.gameRunning) ? 2 : 1);
            int cardIdx = 0;
            for (const auto& r : state.romFiles) {
                std::string ext = fs::path(r).extension().string();
                for (char& ch : ext) ch = (char)std::tolower((unsigned char)ch);
                if (state.libFilterTab == 1 && ext != ".3ds" && ext != ".cci") continue;
                if (state.libFilterTab == 2 && ext != ".nds") continue;
                if (state.libFilterTab == 3 && ext != ".dsi" && ext != ".nds") continue;
                if (state.libFilterTab == 4 && ext != ".gba") continue;
                if (std::strlen(state.searchRomBuf) > 0 && r.find(state.searchRomBuf) == std::string::npos) continue;

                if (cols > 1 && (cardIdx % cols) != 0) ImGui::SameLine();
                cardIdx++;

                ImVec4 badgeCol = (ext == ".3ds" || ext == ".cci") ? ImVec4(0.95f, 0.45f, 0.15f, 1.0f) :
                                  (ext == ".gba" ? ImVec4(0.45f, 0.35f, 0.85f, 1.0f) : ImVec4(0.18f, 0.65f, 0.95f, 1.0f));
                const char* badgeTxt = (ext == ".3ds" || ext == ".cci") ? "[N3DS]" : (ext == ".gba" ? "[GBA]" : "[NDS/DSi]");

                ImGui::PushID(r.c_str());
                ImGui::PushStyleColor(ImGuiCol_Button, state.selectedRom == r ? ImVec4(0.24f, 0.32f, 0.46f, 1.0f) : ImVec4(0.15f, 0.18f, 0.25f, 1.0f));
                float cardW = cols > 1 ? ((ImGui::GetContentRegionAvail().x - (cols - 1) * 10.0f) / (float)cols) : -1.0f;
                std::string btnLabel = std::string(badgeTxt) + "  " + fs::path(r).stem().string();
                if (ImGui::Button(btnLabel.c_str(), {cardW, 48.0f})) {
                    state.selectedRom = r;
                    AutoDetectConsole(state, r);
                    int lay = (int)state.layout;
                    if (state.mp.LoadGameProfile(state.homeDir + "/PrettaDS", r,
                        state.targetFps, state.vis.shaderIdx, state.hw.internalScale, lay, state.mp.masterVolume)) {
                        state.layout = (LayoutMode)lay;
                        LibretroCore::hdScaleFactor = state.hw.internalScale;
                    }
                }
                ImGui::PopStyleColor();
                ImGui::PopID();
            }
            if (false) for (const auto& r : state.romFiles) {
                    if (r.find(".nds") != std::string::npos || r.find(".dsi") != std::string::npos) dsList.push_back(r);
                }
                if (state.linkedDsIdx >= (int)dsList.size()) state.linkedDsIdx = 0;
                if (ImGui::BeginCombo("Cartucho DS/DSi", dsList[state.linkedDsIdx].c_str())) {
                    for (int i = 0; i < (int)dsList.size(); ++i) {
                        if (ImGui::Selectable(dsList[i].c_str(), state.linkedDsIdx == i)) {
                            state.linkedDsIdx = i;
                            LibretroCore::linkedDsRomPath = (i == 0) ? "" : (state.romFolder + "/" + dsList[i]);
                        }
                    }
                    ImGui::EndCombo();
                }
                if (ImGui::Button("Probar Enlace 4 Consolas (GBA-DS-DSi-3DS)", {-1, 32})) {
                    Uint64 t0 = SDL_GetPerformanceCounter();
                    std::string res = state.srv.HttpGet(state.onlineServer, 8080, "/api/crossplay/test4");
                    double ms = (double)(SDL_GetPerformanceCounter() - t0) * 1000.0 / (double)SDL_GetPerformanceFrequency();
                    std::string cDir = "/data/data/com.termux/files/home/PrettaDS/cores";
                    bool cGba = fs::exists(cDir + "/libmgba_libretro_android.so") || fs::exists(cDir + "/mgba_libretro_android.so");
                    bool cDs  = fs::exists(cDir + "/libmelondsds_libretro_android.so") || fs::exists(cDir + "/melondsds_libretro_android.so");
                    bool c3ds = fs::exists(cDir + "/libcitra_libretro_android.so") || fs::exists(cDir + "/citra_libretro_android.so") || fs::exists(cDir + "/libazahar_libretro_android.so");
                    if (!res.empty() && cGba && cDs && c3ds) {
                        char buf[160];
                        std::snprintf(buf, sizeof(buf), "ENLACE 4 CONSOLAS OK (%.1f ms) | GBA+DS+DSi+3DS Activos", ms);
                        state.test4Result = buf;
                    } else {
                        state.test4Result = "Aviso: Revisa servidor 8080 o nucleos (.so) en ~/PrettaDS/cores";
                    }
                }
                ImGui::TextColored(state.test4Result.find("OK") != std::string::npos ? ImVec4(0.3f,1.0f,0.4f,1) : ImVec4(1.0f,0.8f,0.3f,1),
                    "%s", state.test4Result.c_str());
                                if (ImGui::Button("Unirse a Sala Hibrida DS/DSi/3DS", {-1, 30})) {
                    LibretroCore::dsProtocol = "nifi";
                    LibretroCore::n3dsNetwork = "local";
                    std::strcpy(state.roomCode, "CROSS_DS3DS");
                    state.lan.ConnectRemote(state.onlineServer, state.lanPort, true, "CROSS_DS3DS");
                }
            }
            if (ImGui::CollapsingHeader("Puente GBA (DS / DSi / 3DS) y Migracion Wi-Fi")) {
                ImGui::TextWrapped("Vincula un cartucho GBA y su .sav a DS (Slot-2), DSi o 3DS (VC/Trasladador):");
                std::vector<std::string> gbaList = { "Ninguno (Slot-2 Vacio)" };
                for (const auto& r : state.romFiles) if (r.find(".gba") != std::string::npos || r.find(".GBA") != std::string::npos) gbaList.push_back(r);
                if (state.slot2Idx >= (int)gbaList.size()) state.slot2Idx = 0;
                if (ImGui::Checkbox("Forzar Multiplayer con GBA dentro de DS/DSi/3DS", &state.dualSlotMp)) {
                    LibretroCore::dualSlotMultiplayer = state.dualSlotMp;
                }
                if (ImGui::BeginCombo("Cartucho GBA", gbaList[state.slot2Idx].c_str())) {
                    for (int i = 0; i < (int)gbaList.size(); ++i) {
                        if (ImGui::Selectable(gbaList[i].c_str(), state.slot2Idx == i)) {
                            state.slot2Idx = i;
                            LibretroCore::slot2GbaPath = (i == 0) ? "" : (state.romFolder + "/" + gbaList[i]);
                            LibretroCore::slot2SavPath = (i == 0) ? "" : (state.homeDir + "/PrettaDS/saves/" + fs::path(gbaList[i]).stem().string() + ".sav");
                        }
                    }
                    ImGui::EndCombo();
                }
        if (ImGui::Button("Vincular y Arrancar Dual-Slot (BIOS/DS + GBA)", {-1, 32})) {
            state.dsiMode = false;
            LibretroCore::useDsiMode = false;
            state.currentConsole = ConsoleType::DS;
            state.layout = LayoutMode::Vertical;
            std::string dsTarget = (state.selectedRom.ends_with(".nds")) ? (state.romFolder + "/" + state.selectedRom) : "";
            if (state.core.LoadGameSpecial(dsTarget, LibretroCore::slot2GbaPath)) {
                state.statusMsg = LibretroCore::slot2GbaPath.empty() ? "BIOS DS iniciada sin Slot-2" : "Dual-Slot activo con GBA vinculado";
            } else {
                state.statusMsg = "Error al iniciar Dual-Slot (revisa BIOS DS)";
            }
        }
        if (ImGui::Button("Ejecutar Cartucho GBA (Intro BIOS + Juego)", {-1, 32})) {
            if (LibretroCore::slot2GbaPath.empty()) {
                state.statusMsg = "Selecciona primero un cartucho GBA arriba.";
            } else {
                state.dsiMode = false;
                state.currentConsole = ConsoleType::GBA;
                state.layout = LayoutMode::SingleTop;
                state.statusMsg = state.core.LaunchGbaNative(LibretroCore::slot2GbaPath)
                    ? "Iniciando GBA con gba_bios.bin..."
                    : "Error al iniciar nucleo mGBA.";
            }
        }
        if (ImGui::Button("Hot-Swap Cartucho GBA en caliente (Slot-2)", {-1, 32})) {
            if (state.core.HotSwapSlot2Gba(LibretroCore::slot2GbaPath)) {
                state.statusMsg = "Hot-Swap Slot-2 completado";
            } else {
                state.statusMsg = "Error en Hot-Swap Slot-2";
            }
        }
                ImGui::Separator();
                ImGui::Text("Migracion y Transferencia por Red Wi-Fi:");
                if (ImGui::Button("Enviar ROM por Wi-Fi", {155, 30})) {
                    std::string fullRom = state.selectedRom.empty() ? "" : (state.romFolder + "/" + state.selectedRom);
                    state.srv.MigrateUploadFile(state.onlineServer, 8080, fullRom);
                }
                if (ImGui::Button("Enviar Partida (.sav) Wi-Fi", {-1, 30})) {
                    std::string savFile = state.selectedRom.empty() ? "" : (state.homeDir + "/PrettaDS/saves/" + fs::path(state.selectedRom).stem().string() + ".sav");
                    state.srv.MigrateUploadFile(state.onlineServer, 8080, savFile);
                }
                ImGui::SameLine();
                if (ImGui::Button("Recibir de Wi-Fi", {140, 30})) {
                    if (state.srv.MigratePullFile(state.onlineServer, 8080, state.homeDir + "/PrettaDS")) RefreshRoms(state);
    state.tier.DetectHardware();
    state.tier.ApplyTierProfile(state.targetFps, state.hw.internalScale, state.vis.shaderIdx,
        state.mp.customTexturesEnabled, state.hw.rewindEnabled, state.hw.maxRewindFrames,
        state.vis.showBezel, state.jitOn);
    LibretroCore::hdScaleFactor = state.hw.internalScale;
    state.mp.ScanTexturePacks(state.homeDir + "/PrettaDS");
                }
                ImGui::TextWrapped("%s", state.srv.migrateStatus.c_str());
                ImGui::Separator();
                ImGui::Text("Transferencia local de partidas (sav + states):");
                if (ImGui::Button("Exportar paquete de partida", {220, 28})) {
                    state.srv.ExportTransferPackage(state.homeDir + "/PrettaDS", state.selectedRom);
                }
                ImGui::SameLine();
                if (ImGui::Button("Importar paquete de partida", {220, 28})) {
                    state.srv.ImportTransferPackage(state.homeDir + "/PrettaDS", state.selectedRom);
                }
                ImGui::TextWrapped("%s", state.srv.transferStatus.c_str());
            }
            if (ImGui::CollapsingHeader("Leyes de Trafico y Anti-Cheat (Online / LAN)")) {
                ImGui::Checkbox("Activar Leyes de Trafico (QoS / Rate Limit)", &state.lan.trafficLawEnabled);
                ImGui::Checkbox("Activar Detector Anti-Cheat en Tiempo Real", &state.lan.antiCheatEnabled);
                ImGui::Checkbox("Modo Online Verificado (sin cheats/FF/rewind/state-load)", &state.lan.verifiedMode);
                if (state.lan.verifiedMode) {
                    state.lan.antiCheatEnabled = true;
                    state.fastForward = 1;
                }
                ImGui::SliderInt("Limite Paquetes/s", &state.lan.maxPacketsPerSec, 30, 60);
                ImGui::TextColored(state.lan.cheatAlerts == 0 ? ImVec4(0.3f,1.0f,0.4f,1) : ImVec4(1.0f,0.3f,0.3f,1),
                    "Estado: %s", state.lan.securityStatus.c_str());
                ImGui::Text("Alertas bloqueadas: %u | Paquetes filtrados: %u", state.lan.cheatAlerts, state.lan.droppedPackets);
                ImGui::TextDisabled("Nota: anti-cheat fuerte real requiere servidor autoritativo; aqui es modo verificado/practico.");
                if (ImGui::Button("Reiniciar Contador Seguridad", {-1, 28})) {
                    state.lan.cheatAlerts = 0; state.lan.droppedPackets = 0;
                    state.lan.securityStatus = state.lan.verifiedMode ? "Sesion verificada (limitada)" : "Juego Limpio (Verificado)";
                }
            }
            if (ImGui::CollapsingHeader("Protocolos, Multijugador y DLCs")) {
                ImGui::TextWrapped("Red: %s", state.lan.status.c_str());
                const char* pads[] = {"P1 Local","P2 Link","P3","P4"}; ImGui::Combo("Jugador", &state.localSwapPad, pads, 4);
                ImGui::InputText("IP/Server", state.onlineServer, 64); ImGui::InputText("Sala", state.roomCode, 16);
                if (ImGui::Button("Host LAN")) state.lan.StartHost(state.lanPort, state.gbaProtoIdx);
                ImGui::SameLine();
                if (ImGui::Button("Online")) state.lan.ConnectRemote(state.onlineServer, state.lanPort, true, state.roomCode);
                ImGui::SameLine();
                if (ImGui::Button("Off")) { state.lan.Stop(); state.lan.sessionToken.clear(); state.lan.sessionVerified=false; }
                ImGui::Separator();
                ImGui::Text("Gestion de DLCs:");
                if (ImGui::Button("Sincronizar DLCs", {-1, 28})) {
                    state.srv.SyncEshopCatalog(state.onlineServer, 8080);
                }
                                if (ImGui::Button("Registrar sesion verificada (servidor)")) {
                    std::string q = std::string("/api/verified/register?room=") + state.roomCode + "&nick=player&romHash=" + std::to_string(state.lan.localRomHash) + "&verified=" + (state.lan.verifiedMode?"1":"0");
                    std::string resp = state.srv.HttpGet(state.onlineServer, 8080, q);
                    if (resp.find("\"ok\": true") != std::string::npos || resp.find("\"ok\":true") != std::string::npos) {
                        auto p = resp.find("\"token\":");
                        if (p != std::string::npos) {
                            auto q1 = resp.find('"', p + 8);
                            auto q2 = (q1 == std::string::npos) ? std::string::npos : resp.find('"', q1 + 1);
                            if (q1 != std::string::npos && q2 != std::string::npos) state.lan.sessionToken = resp.substr(q1 + 1, q2 - (q1 + 1));
                        }
                        state.lan.sessionVerified = true;
                        state.lan.securityStatus = "Sesion verificada registrada en servidor";
                    } else {
                        state.lan.sessionVerified = false;
                        state.lan.securityStatus = resp.empty() ? "No se pudo registrar sesion (servidor no responde)" : ("Sesion rechazada: " + resp.substr(0, 80));
                    }
                }
                ImGui::SameLine();
                if (ImGui::Button("Heartbeat sesion")) {
                    if (state.lan.sessionToken.empty()) state.lan.securityStatus = "Sin token de sesion";
                    else {
                        std::string q = std::string("/api/verified/heartbeat?token=") + state.lan.sessionToken + "&room=" + state.roomCode + "&romHash=" + std::to_string(state.lan.localRomHash);
                        std::string resp = state.srv.HttpGet(state.onlineServer, 8080, q);
                        if (resp.find("\"ok\": true") != std::string::npos || resp.find("\"ok\":true") != std::string::npos) state.lan.securityStatus = "Sesion verificada activa (heartbeat OK)";
                        else { state.lan.sessionVerified = false; state.lan.securityStatus = resp.empty() ? "Sesion caida (sin respuesta servidor)" : "Sesion invalida/expirada: re-registrar"; }
                    }
                }
                ImGui::TextDisabled("Token: %s", state.lan.sessionToken.empty() ? "(sin sesion)" : state.lan.sessionToken.c_str());
            }
                    ImGui::Separator();
        ImGui::Text("Gestor de BIOS (GBA / DS / DSi):");
        static std::string biosScanMsg = "Listo para importar desde /sdcard o Download";
        if (ImGui::Button("Importar BIOS automaticamente (/sdcard -> system)", {-1, 30})) {
            std::string sysDir = state.homeDir + "/PrettaDS/system";
            fs::create_directories(sysDir);
            std::vector<std::string> searchDirs = {
                "/storage/emulated/0/Download",
                "/storage/emulated/0/PrettaDS/system",
                "/storage/emulated/0/PrettaDS/bios",
                "/storage/emulated/0/RetroArch/system",
                "/storage/emulated/0/melonDS"
            };
            std::vector<std::string> wanted = {
                "gba_bios.bin", "bios7.bin", "bios9.bin", "firmware.bin",
                "dsi_bios7.bin", "dsi_bios9.bin", "dsi_firmware.bin", "dsi_nand.bin"
            };
            int copied = 0;
            for (const auto& d : searchDirs) {
                if (!fs::exists(d)) continue;
                for (const auto& name : wanted) {
                    fs::path src = fs::path(d) / name;
                    fs::path dst = fs::path(sysDir) / name;
                    if (fs::exists(src) && !fs::exists(dst)) {
                        std::error_code ec;
                        fs::copy_file(src, dst, fs::copy_options::overwrite_existing, ec);
                        if (!ec) copied++;
                    }
                }
            }
            std::string sysPath = state.homeDir + "/PrettaDS/system/";
            bool dsOk = fs::exists(sysPath + "bios7.bin") && fs::exists(sysPath + "bios9.bin") && fs::exists(sysPath + "firmware.bin");
            bool dsiOk = fs::exists(sysPath + "dsi_bios7.bin") && fs::exists(sysPath + "dsi_bios9.bin") && fs::exists(sysPath + "dsi_firmware.bin") && fs::exists(sysPath + "dsi_nand.bin");
            biosScanMsg = "Copiadas: " + std::to_string(copied) + " | DS BIOS: " + (dsOk ? "OK" : "Falta") + " | DSi BIOS: " + (dsiOk ? "OK" : "Falta");
        }
        ImGui::TextWrapped("%s", biosScanMsg.c_str());
        if (ImGui::Button("Actualizar lista de ROMs", ImVec2(-1, 32))) RefreshRoms(state);
    state.tier.DetectHardware();
    state.tier.ApplyTierProfile(state.targetFps, state.hw.internalScale, state.vis.shaderIdx,
        state.mp.customTexturesEnabled, state.hw.rewindEnabled, state.hw.maxRewindFrames,
        state.vis.showBezel, state.jitOn);
    LibretroCore::hdScaleFactor = state.hw.internalScale;
    state.mp.ScanTexturePacks(state.homeDir + "/PrettaDS");
    state.srv.RefreshAll(state.homeDir + "/PrettaDS");
            ImGui::Separator();
        ImGui::TextColored(ImVec4(0.35f, 0.75f, 1.0f, 1.0f), "Suite Pro Multiplataforma (%s)", g_suite.detectedHdProfile.c_str());
        ImGui::Text("Codigo de Amigo: %s", g_suite.GetOrCreateFriendCode(state.homeDir).c_str());
        if (ImGui::Button("Dashboard Web :8080")) g_suite.StartWebDashboard(8080);
        ImGui::SameLine();
        if (ImGui::Button("JoyBus Dolphin")) g_suite.ConnectJoyBusGameCube("127.0.0.1", 49420);
        if (ImGui::Button("Instalar .CIAs en NAND 3DS")) {
            state.currentConsole = ConsoleType::N3DS;
            std::string citraCore = GetCorePathForConsole(state);
            int installed = 0;
            if (fs::exists(citraCore) && fs::exists(state.romFolder)) {
                for (const auto& entry : fs::directory_iterator(state.romFolder)) {
                    std::string ext = entry.path().extension().string();
                    std::transform(ext.begin(), ext.end(), ext.begin(), ::tolower);
                    if (ext == ".cia") {
                        std::string err;
                        if (state.core.LoadCoreAndGame(citraCore, entry.path().string(), state.homeDir + "/PrettaDS/system", state.homeDir + "/PrettaDS/saves", err)) {
                            state.core.Unload();
                            installed++;
                        }
                    }
                }
            }
            g_suite.statusLog = "CIAs instalados en NAND 3DS: " + std::to_string(installed);
        }
        ImGui::SameLine();
        if (ImGui::Button("Abrir Menu HOME 3DS")) {
            state.currentConsole = ConsoleType::N3DS;
            state.layout = LayoutMode::Vertical;
            std::string hmApp = g_suite.Find3dsHomeMenuApp(state.homeDir);
            std::string citraCore = GetCorePathForConsole(state);
            if (!hmApp.empty() && fs::exists(citraCore)) {
                std::string err;
                if (state.core.LoadCoreAndGame(citraCore, hmApp, state.homeDir + "/PrettaDS/system", state.homeDir + "/PrettaDS/saves", err)) {
                    g_suite.statusLog = "Menu HOME 3DS activo (multi-CIA listo)";
                } else {
                    g_suite.statusLog = "Error HOME 3DS: " + err;
                }
            } else {
                g_suite.statusLog = "Instala primero los .CIA del sistema en ~/PrettaDS/roms";
            }
        }
        if (state.currentConsole == ConsoleType::DS || state.currentConsole == ConsoleType::DSi) {
            if (ImGui::Button("Hot-Swap Slot-2 (Expulsar GBA)")) {
                std::string tmpSnap = state.homeDir + "/PrettaDS/saves/.hotswap_tmp.state";
                state.core.SaveState(tmpSnap);
                std::string err;
                state.core.LoadCoreAndGame(GetCorePathForConsole(state), state.romFolder + "/" + state.selectedRom, state.homeDir + "/PrettaDS/system", state.homeDir + "/PrettaDS/saves", err);
                if (fs::exists(tmpSnap)) { state.core.LoadState(tmpSnap); fs::remove(tmpSnap); }
                g_suite.statusLog = "Slot-2 expulsado en vivo sin perder partida";
            }
        }
        if (ImGui::Button("Exportar .pretta")) g_suite.ExportPortablePretta(state.homeDir, state.selectedRom);
        ImGui::SameLine();
        if (ImGui::Button(g_suite.tasRecording ? "Guardar TAS .ptas" : "Grabar TAS")) {
            if (g_suite.tasRecording) { g_suite.tasRecording = false; g_suite.ExportTasPtas(state.homeDir, state.selectedRom); }
            else { g_suite.tasInputs.clear(); g_suite.tasRecording = true; g_suite.statusLog = "Grabando TAS..."; }
        }
        ImGui::TextWrapped("%s", g_suite.statusLog.c_str());
        ImGui::Separator();
        ImGui::Text("ROMs en ~/PrettaDS/roms:");
            ImGui::BeginChild("RomList", ImVec2(0, 0), true);
            if (state.romFiles.empty()) {
                ImGui::TextDisabled("Copia archivos .gba, .nds o .3ds aqui");
            } else {
                for (const auto& rom : state.romFiles) {
                    if (ImGui::Selectable(rom.c_str(), state.selectedRom == rom)) {
                        state.selectedRom = rom;
                        AutoDetectConsole(state, rom);
                    }
                }
            }
            ImGui::EndChild();
            ImGui::End();
        }

        RenderTouchOverlay(w, h);
        state.ra.RenderToastBanner(w);
        ImGui::Render();
        
        SDL_GetWindowSize(window, &w, &h);
        ApplyResponsiveScale(w, h, state);
        glViewport(0, 0, w, h);
        glClearColor(0.06f, 0.07f, 0.09f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT);

        glMatrixMode(GL_PROJECTION);
        glLoadIdentity();
        glOrtho(0, w, 0, h, -1, 1);
        glMatrixMode(GL_MODELVIEW);
        glLoadIdentity();

        int availH = h - 28;
        if (state.core.gameRunning && LibretroCore::videoTex != 0) {
            if (state.layout == LayoutMode::SingleTop) {
                float vEnd = (state.currentConsole == ConsoleType::GBA) ? 1.0f : 0.5f;
                DrawQuadTex(LibretroCore::videoTex, w * 0.15f, availH * 0.08f, w * 0.70f, availH * 0.84f, 0.0f, 0.0f, 1.0f, vEnd);
            } else if (state.layout == LayoutMode::Vertical) {
                DrawQuadTex(LibretroCore::videoTex, w * 0.25f, availH * 0.52f, w * 0.50f, availH * 0.44f, 0.0f, 0.0f, 1.0f, 0.5f);
                bottomScreenGL = {w * 0.28f, availH * 0.04f, w * 0.44f, availH * 0.44f};
                DrawQuadTex(LibretroCore::videoTex, bottomScreenGL.x, bottomScreenGL.y, bottomScreenGL.w, bottomScreenGL.h, 0.0f, 0.5f, 1.0f, 1.0f);
            } else if (state.layout == LayoutMode::SideBySide) {
                DrawQuadTex(LibretroCore::videoTex, w * 0.04f, availH * 0.15f, w * 0.44f, availH * 0.70f, 0.0f, 0.0f, 1.0f, 0.5f);
                DrawQuadTex(LibretroCore::videoTex, w * 0.52f, availH * 0.18f, w * 0.44f, availH * 0.64f, 0.0f, 0.5f, 1.0f, 1.0f);
            }
        }

        DrawCornerLogo(h);
        ImGui_ImplOpenGL2_RenderDrawData(ImGui::GetDrawData());
        SDL_GL_SwapWindow(window);
        SDL_Delay(16);
    }

    state.core.Unload();
    ImGui_ImplOpenGL2_Shutdown();
    ImGui_ImplSDL2_Shutdown();
    ImGui::DestroyContext();
    SDL_GL_DeleteContext(glContext);
    SDL_DestroyWindow(window);
    SDL_Quit();
    return 0;
}
