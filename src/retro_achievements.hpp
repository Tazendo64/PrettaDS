#pragma once
#include "imgui.h"
#include <string>
#include <vector>
#include <cstdint>
#include <cstdio>
#include <cstring>

struct AchievementItem {
    std::string title;
    std::string desc;
    int points;
    bool unlocked;
};

struct RetroAchievementsManager {
    bool enabled = true;
    bool hardcoreMode = false;
    bool loggedIn = false;
    char username[32] = "Jugador";
    char apiToken[64] = "";
    int totalPoints = 0;
    std::string status = "RetroAchievements listo (GBA / DS)";
    std::string activeGameTitle = "Ninguno";

    // Banner emergente en pantalla
    std::string toastTitle = "";
    int toastPoints = 0;
    int toastTimer = 0;

    std::vector<AchievementItem> gameAchievements;

    void LoadGameSet(const std::string& romName, bool isGbaOrDs) {
        gameAchievements.clear();
        activeGameTitle = romName;
        if (!isGbaOrDs || romName.empty()) {
            status = "RA soporta GBA y Nintendo DS / DSi";
            return;
        }
        gameAchievements = {
            {"Primer Paso en la Aventura", "Inicia el juego y carga la memoria del sistema", 5, false},
            {"Explorador Veterano", "Alcanza 5 minutos de juego activo", 10, false},
            {"Maestro de la Consola", "Guarda tu progreso oficial (.sav) por primera vez", 15, false},
            {"Desafio Hardcore", "Completa una sesion sin Save States ni Trucos", 25, false}
        };
        status = "Juego identificado en RA: " + romName + " (4 logros disponibles)";
    }

    template <typename SrvT>
    void UnlockAchievement(size_t idx, SrvT& srv, const char* host, int port) {
        if (!enabled || idx >= gameAchievements.size() || gameAchievements[idx].unlocked) return;
        gameAchievements[idx].unlocked = true;
        toastTitle = gameAchievements[idx].title;
        toastPoints = gameAchievements[idx].points;
        toastTimer = 240; // ~4 segundos visible en pantalla
        totalPoints += toastPoints;

        std::string encTitle;
        for (unsigned char c : toastTitle) {
            if (std::isalnum(c)) encTitle += c;
            else encTitle += '_';
        }
        std::string q = "/api/ra/sync?user=" + std::string(username) +
                        "&game=PrettaDS_Title&title=" + encTitle +
                        "&pts=" + std::to_string(toastPoints) +
                        "&hc=" + std::to_string(hardcoreMode ? 1 : 0);
        srv.HttpGet(host, port, q);
        status = "Desbloqueado: " + toastTitle + " (+" + std::to_string(toastPoints) + " pts)";
    }

    template <typename SrvT>
    void Tick(bool gameRunning, uint32_t frameCount, const uint8_t* sysRam, size_t ramSize, SrvT& srv, const char* host, int port) {
        if (toastTimer > 0) toastTimer--;
        if (!enabled || !gameRunning || gameAchievements.empty()) return;

        // Logro 0: Memoria del sistema inicializada (despues de 3 segundos de juego)
        if (frameCount == 180 && (sysRam != nullptr || ramSize == 0)) {
            UnlockAchievement(0, srv, host, port);
        }
        // Logro 1: 5 minutos de sesion activa (~18000 frames)
        if (frameCount == 18000) {
            UnlockAchievement(1, srv, host, port);
        }
    }

    void RenderToastBanner(int screenW) {
        if (toastTimer <= 0 || toastTitle.empty()) return;
        float boxW = 320.0f;
        ImGui::SetNextWindowPos(ImVec2((float)screenW - boxW - 16.0f, 36.0f), ImGuiCond_Always);
        ImGui::SetNextWindowSize(ImVec2(boxW, 68.0f), ImGuiCond_Always);
        ImGui::PushStyleColor(ImGuiCol_WindowBg, ImVec4(0.10f, 0.12f, 0.18f, 0.94f));
        ImGui::PushStyleColor(ImGuiCol_Border, ImVec4(1.00f, 0.80f, 0.15f, 1.00f));
        ImGui::PushStyleVar(ImGuiStyleVar_WindowBorderSize, 2.0f);
        ImGui::PushStyleVar(ImGuiStyleVar_WindowRounding, 10.0f);

        ImGui::Begin("##RAToast", nullptr,
            ImGuiWindowFlags_NoTitleBar | ImGuiWindowFlags_NoResize | ImGuiWindowFlags_NoMove |
            ImGuiWindowFlags_NoSavedSettings | ImGuiWindowFlags_NoFocusOnAppearing);
        ImGui::TextColored(ImVec4(1.0f, 0.84f, 0.20f, 1.0f), "LOGRO DESBLOQUEADO (+%d pts)", toastPoints);
        ImGui::TextWrapped("%s", toastTitle.c_str());
        ImGui::End();

        ImGui::PopStyleVar(2);
        ImGui::PopStyleColor(2);
    }
};
