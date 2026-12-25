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
#include <fstream>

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
    std::string statusMsg = "Hey! Selecciona una ROM.";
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
    state.statusMsg = "Lista de ROMs actualizada.";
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
        state.statusMsg = "Hey! Elige una ROM primero.";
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
        state.statusMsg = "Error: no se encontro el nucleo: " + corePath;
        return;
    }
    if (!fs::exists(romPath)) {
        state.statusMsg = "Error: la ROM ya no existe.";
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
        state.statusMsg = "Error al cargar: " + err;
    }
}

int main(int argc, char* argv[]) {
    SDL_Init(SDL_INIT_VIDEO | SDL_INIT_AUDIO | SDL_INIT_GAMECONTROLLER);
    SDL_Window* window = SDL_CreateWindow("PrettaDS", SDL_WINDOWPOS_CENTERED, SDL_WINDOWPOS_CENTERED, 1280, 800, SDL_WINDOW_OPENGL | SDL_WINDOW_RESIZABLE | SDL_WINDOW_MAXIMIZED);
    SDL_GLContext glContext = SDL_GL_CreateContext(window);
    ImGui::CreateContext();
    ImGui_ImplSDL2_InitForOpenGL(window, glContext);
    ImGui_ImplOpenGL2_Init();
    
    AppState state;
    RefreshRoms(state);
    
    bool running = true;
    SDL_Event event;
    while (running) {
        while (SDL_PollEvent(&event)) {
            ImGui_ImplSDL2_ProcessEvent(&event);
            if (event.type == SDL_QUIT) running = false;
        }

        // Enforce Verified Mode constraints
        if (state.lan.verifiedMode) {
            state.fastForward = 1;
        }

        ImGui_ImplOpenGL2_NewFrame();
        ImGui_ImplSDL2_NewFrame();
        ImGui::NewFrame();

        if (ImGui::Begin("Panel PrettaDS")) {
            if (ImGui::Button("Actualizar lista de ROMs")) RefreshRoms(state);
            
            ImGui::Checkbox("Modo Online Verificado", &state.lan.verifiedMode);
            if (state.lan.verifiedMode) {
                ImGui::TextColored(ImVec4(1, 1, 0, 1), "Anti-cheat activo: FF y Carga de State bloqueados.");
            }

            if (ImGui::Button("Cargar Estado") && !state.lan.verifiedMode) {
                state.core.LoadState(state.saveSlot);
            } else if (state.lan.verifiedMode) {
                ImGui::TextDisabled("Carga bloqueada en modo verificado.");
            }
        }
        ImGui::End();

        ImGui::Render();
        SDL_GL_SwapWindow(window);
    }
    return 0;
}
