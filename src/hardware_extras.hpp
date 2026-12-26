#pragma once
#include <SDL.h>
#include <vector>
#include <deque>
#include <string>
#include <fstream>
#include <cstdint>
#include <ctime>
#include <filesystem>

namespace fs = std::filesystem;

struct HardwareExtras {
    // 1. Mandos fisicos Bluetooth / USB (SDL_GameController)
    SDL_GameController* pad = nullptr;
    std::string padName = "Ningun mando conectado";
    int16_t analogLX = 0, analogLY = 0, analogRX = 0, analogRY = 0;

    // 2. Microfono Virtual (Soplido DS / DSi / 3DS) y Giroscopio / Acelerometro
    bool micBlowing = false;
    float gyroX = 0.0f, gyroY = 0.0f;

    // 3. Rebobinado en tiempo real (Rewind Ring Buffer)
    bool rewindEnabled = true;
    std::deque<std::vector<uint8_t>> rewindBuffer;
    size_t maxRewindFrames = 180; // ~3 segundos de rebobinado continuo

    // 4. Gestor de Trucos / Codigos (Action Replay / Cheats)
    char cheatName[48] = "60 FPS / Camara Libre";
    char cheatCode[128] = "04000000 00000001";
    int cheatIndex = 0;
    std::string cheatStatus = "Sin trucos activos";

    // 5. Escalado HD Interno (1x, 2x, 3x, 4x) y Capturas de Pantalla
    int internalScale = 2; // 1x, 2x, 3x, 4x HD
    std::string shotStatus = "F12 o boton para captura";

    // 6. Soporte Multiplataforma (GBA/DS/3DS)
    int screenLayout = 0; // 0:Vertical, 1:Lado, 2:Unica, 3:Swap
    bool lidClosed = false;
    bool slot2GBA = false;
    float depth3D = 0.0f;
    bool circlePadPro = false;
    int rtcOffset = 0;
    bool rumbleEnabled = true;

    void ScanControllers() {
        if (pad && !SDL_GameControllerGetAttached(pad)) {
            SDL_GameControllerClose(pad);
            pad = nullptr;
            padName = "Mando desconectado";
        }
        if (!pad) {
            for (int i = 0; i < SDL_NumJoysticks(); ++i) {
                if (SDL_IsGameController(i)) {
                    pad = SDL_GameControllerOpen(i);
                    if (pad) {
                        const char* nm = SDL_GameControllerName(pad);
                        padName = nm ? nm : "Mando USB/Bluetooth";
                        break;
                    }
                }
            }
        }
    }

    void PollController(bool* outBtns) {
        ScanControllers();
        if (!pad) { 
            analogLX = analogLY = analogRX = analogRY = 0; 
            // Fallback to keyboard/touch if no controller
            return; 
        }

        outBtns[8] = SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_A);
        outBtns[0] = SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_B);
        outBtns[9] = SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_X);
        outBtns[1] = SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_Y);
        outBtns[2] = SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_BACK);
        outBtns[3] = SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_START);
        outBtns[4] = SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_DPAD_UP);
        outBtns[5] = SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_DPAD_DOWN);
        outBtns[6] = SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_DPAD_LEFT);
        outBtns[7] = SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_DPAD_RIGHT);
        outBtns[10] = SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_LEFTSHOULDER);
        outBtns[11] = SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_RIGHTSHOULDER);
        if (SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_B)) outBtns[0] = true; // B
        if (SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_X)) outBtns[9] = true; // X
        if (SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_Y)) outBtns[1] = true; // Y
        if (SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_BACK)) outBtns[2] = true; // SELECT
        if (SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_START)) outBtns[3] = true; // START
        if (SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_DPAD_UP)) outBtns[4] = true;
        if (SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_DPAD_DOWN)) outBtns[5] = true;
        if (SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_DPAD_LEFT)) outBtns[6] = true;
        if (SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_DPAD_RIGHT)) outBtns[7] = true;
        if (SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_LEFTSHOULDER)) outBtns[10] = true; // L
        if (SDL_GameControllerGetButton(pad, SDL_CONTROLLER_BUTTON_RIGHTSHOULDER)) outBtns[11] = true; // R

        analogLX = SDL_GameControllerGetAxis(pad, SDL_CONTROLLER_AXIS_LEFTX);
        analogLY = SDL_GameControllerGetAxis(pad, SDL_CONTROLLER_AXIS_LEFTY);
        analogRX = SDL_GameControllerGetAxis(pad, SDL_CONTROLLER_AXIS_RIGHTX);
        analogRY = SDL_GameControllerGetAxis(pad, SDL_CONTROLLER_AXIS_RIGHTY);

        // Mapear palanca izquierda tambien a cruceta si se inclina fuerte (util en GBA/DS)
        if (analogLY < -16000) outBtns[4] = true;
        if (analogLY >  16000) outBtns[5] = true;
        if (analogLX < -16000) outBtns[6] = true;
        if (analogLX >  16000) outBtns[7] = true;
    }

    bool SaveScreenshot(const std::vector<uint32_t>& rgbaBuf, unsigned w, unsigned h) {
        if (rgbaBuf.empty() || w == 0 || h == 0) {
            shotStatus = "Inicia un juego primero para capturar";
            return false;
        }
        std::string dir = fs::exists("/sdcard/Download") ? "/sdcard/Download" : (std::string(getenv("HOME")) + "/PrettaDS");
        char fname[128];
        std::snprintf(fname, sizeof(fname), "%s/PrettaDS_Shot_%ld.bmp", dir.c_str(), (long)std::time(nullptr));

        SDL_Surface* surf = SDL_CreateRGBSurfaceWithFormatFrom(
            (void*)rgbaBuf.data(), (int)w, (int)h, 32, (int)(w * 4), SDL_PIXELFORMAT_RGBA32
        );
        if (!surf) return false;
        int ok = SDL_SaveBMP(surf, fname);
        SDL_FreeSurface(surf);
        shotStatus = (ok == 0) ? (std::string("Captura guardada: ") + fname) : "Error al guardar BMP";
        return ok == 0;
    }
};
