#pragma once
#include <SDL.h>
#include <string>
#include <cstdio>

struct PerformanceTierManager {
    int tierMode = 0; // 0=Auto, 1=Gama Baja, 2=Gama Media, 3=Gama Alta
    int detectedRamMB = 4096;
    int detectedCores = 4;
    std::string tierStatus = "Perfil: Auto-Detectado";

    void DetectHardware() {
        detectedRamMB = SDL_GetSystemRAM();
        detectedCores = SDL_GetCPUCount();
        if (detectedRamMB <= 0) detectedRamMB = 4096;
        if (detectedCores <= 0) detectedCores = 4;
    }

    int GetEffectiveTier() const {
        if (tierMode != 0) return tierMode;
        if (detectedRamMB <= 3200 || detectedCores <= 4) return 1; // Gama Baja
        if (detectedRamMB <= 6500) return 2;                       // Gama Media
        return 3;                                                  // Gama Alta
    }

    void ApplyTierProfile(int& targetFps, int& hdScale, int& shaderIdx,
                          bool& customTex, bool& rewindOn, size_t& maxRewind,
                          bool& showBezel, bool& jitOn) {
        int t = GetEffectiveTier();
        jitOn = true; // JIT siempre activo en todas las gamas para maxima velocidad CPU

        if (t == 1) { // GAMA BAJA (Ahorro maximo de RAM y GPU)
            targetFps = 30;
            hdScale = 1;
            shaderIdx = 0; // Pixel puro (GL_NEAREST, cero sobrecarga GPU)
            customTex = false;
            rewindOn = true;
            maxRewind = 25; // Bufer ligero de ~25 snapshots
            showBezel = false;
            tierStatus = "Gama Baja (" + std::to_string(detectedRamMB) + "MB RAM) -> 30FPS + 1x + EcoRAM";
        } else if (t == 2) { // GAMA MEDIA (Equilibrio fluido)
            targetFps = 60;
            hdScale = 2;
            shaderIdx = 1; // Suavizado bilineal ligero
            customTex = true;
            rewindOn = true;
            maxRewind = 90;
            showBezel = true;
            tierStatus = "Gama Media (" + std::to_string(detectedRamMB) + "MB RAM) -> 60FPS + 2x HD";
        } else { // GAMA ALTA (Calidad Ultra)
            targetFps = 60;
            hdScale = 3;
            shaderIdx = 2; // Matriz LCD / Shaders completos
            customTex = true;
            rewindOn = true;
            maxRewind = 180;
            showBezel = true;
            tierStatus = "Gama Alta (" + std::to_string(detectedRamMB) + "MB RAM) -> 60FPS + 3x/4x Ultra";
        }
    }
};
