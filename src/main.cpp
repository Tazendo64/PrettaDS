#include "pretta_desktop_core.hpp"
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
    if (ext == ".gba") {
        state.currentConsole = ConsoleType::GBA;
        state.layout = LayoutMode::SingleTop;
    } else if (ext == ".nds") {
        state.currentConsole = state.dsiMode ? ConsoleType::DSi : ConsoleType::DS;
        state.layout = LayoutMode::Vertical;
    } else if (ext == ".dsi") {
        state.currentConsole = ConsoleType::DSi;
        state.dsiMode = true;
        state.layout = LayoutMode::Vertical;
    } else if (ext == ".3ds" || ext == ".cci") {
        state.currentConsole = ConsoleType::N3DS;
        state.layout = LayoutMode::Vertical;
    }
}

void RefreshRoms(AppState& state) {
    state.romFiles.clear();
    if (!fs::exists(state.romFolder)) return;
    for (const auto& entry : fs::directory_iterator(state.romFolder)) {
        if (!entry.is_regular_file()) continue;
        std::string ext = entry.path().extension().string();
        std::transform(ext.begin(), ext.end(), ext.begin(), ::tolower);
        if (ext == ".gba" || ext == ".nds" || ext == ".dsi" || ext == ".3ds" || ext == ".cci") {
            state.romFiles.push_back(entry.path().filename().string());
        }
    }
    std::sort(state.romFiles.begin(), state.romFiles.end());
}

std::string GetCorePathForConsole(const AppState& state) {
    switch (state.currentConsole) {
        case ConsoleType::GBA:  return state.coreFolder + "/mgba_libretro_android.so";
        case ConsoleType::DS:
        case ConsoleType::DSi:  return state.coreFolder + "/melondsds_libretro_android.so";
        case ConsoleType::N3DS: return state.coreFolder + "/citra_libretro_android.so";
    }
    return "";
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
    if (state.core.gameRunning || state.core.loaded) {
        state.core.Unload();
    }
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
    if (mode == 0) {
        if (isPortrait) mode = 1;
        else if (w >= 1800) mode = 4;
        else if (st.hw.pad != nullptr) mode = 3;
        else mode = 2;
    }
    float baseDim = (float)std::min(w, h);
    float scale = baseDim / 540.0f;
    if (scale < 0.85f) scale = 0.85f;
    if (scale > 2.20f) scale = 2.20f;
    if (mode == 1) {
        ImGui::GetIO().FontGlobalScale = 1.15f * scale;
        st.btnScale = 0.85f * scale;
        st.showTouch = true;
        if (st.currentConsole != ConsoleType::GBA) st.layout = LayoutMode::Vertical;
    } else if (mode == 2) {
        ImGui::GetIO().FontGlobalScale = 1.30f * scale;
        st.btnScale = 1.00f * scale;
    } else if (mode == 3) {
        ImGui::GetIO().FontGlobalScale = 1.20f * scale;
        st.showTouch = false;
    } else if (mode == 4) {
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
    SDL_Init(SDL_INIT_VIDEO | SDL_INIT_AUDIO | SDL_INIT_GAMECONTROLLER);
    SDL_AudioSpec spec; spec.freq = 48000; spec.format = AUDIO_S16SYS; spec.channels = 2; spec.samples = 512;
    SDL_OpenAudio(&spec, nullptr); SDL_PauseAudio(0);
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
    ImGui::StyleColorsDark(); ImGui::GetIO().FontGlobalScale = 1.85f; ImGui::GetStyle().ScaleAllSizes(1.4f);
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
    while (running) {
        SDL_GetWindowSize(window, &w, &h);
        ApplyResponsiveScale(w, h, state);
        while (SDL_PollEvent(&event)) {
            ImGui_ImplSDL2_ProcessEvent(&event);
            if (event.type == SDL_QUIT) running = false;
            if (event.type == SDL_KEYDOWN) {
                SDL_Scancode sc = event.key.keysym.scancode;
                if (state.listeningBtnId >= 0 && state.listeningBtnId < 12) {
                    LibretroCore::keyMap[state.listeningBtnId] = sc;
                    state.listeningBtnId = -1;
                } else if (event.key.keysym.sym == SDLK_ESCAPE) running = false;
            }
            if ((event.type == SDL_MOUSEBUTTONDOWN || event.type == SDL_MOUSEMOTION) && !ImGui::GetIO().WantCaptureMouse && state.currentConsole != ConsoleType::GBA) {
                bool dn = (event.type == SDL_MOUSEBUTTONDOWN) || (event.motion.state & SDL_BUTTON_LMASK);
                float mx = event.button.x, my = h - event.button.y;
                if (dn && mx >= bottomScreenGL.x && mx <= bottomScreenGL.x+bottomScreenGL.w && my >= bottomScreenGL.y && my <= bottomScreenGL.y+bottomScreenGL.h) {
                    LibretroCore::touchPressed = true;
                    LibretroCore::touchX = (int16_t)(((mx-bottomScreenGL.x)/bottomScreenGL.w*2.0f-1.0f)*32767.0f);
                    LibretroCore::touchY = (int16_t)(((1.0f-(my-bottomScreenGL.y)/bottomScreenGL.h)*2.0f-1.0f)*32767.0f);
                } else LibretroCore::touchPressed = false;
            }
        }

        if (state.core.gameRunning) {
            if (state.core.retro_set_input_state) {
                for(int i=0; i<16; ++i) {
                    bool pressed = LibretroCore::virtualButtons[i] || (LibretroCore::keyMap.count(i) && SDL_GetKeyboardState(NULL)[LibretroCore::keyMap[i]]);
                    // Map to RETRO_DEVICE_JOYPAD
                }
                if (LibretroCore::touchPressed) {
                    // Map to RETRO_DEVICE_POINTER
                }
            }
            state.core.RunFrameSafe();
        }

        ImGui_ImplOpenGL2_NewFrame();
        ImGui_ImplSDL2_NewFrame();
        ImGui::NewFrame();
        // ... (Menu rendering remains unchanged)
        ImGui::Render();
        
        glViewport(0, 0, w, h);
        glClear(GL_COLOR_BUFFER_BIT);
        // ... (Rendering logic remains unchanged)
        SDL_GL_SwapWindow(window);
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
