#pragma once
#include "imgui.h"
#include <SDL.h>
#include <SDL_opengl.h>
#include <filesystem>
#include <string>

#define STB_IMAGE_IMPLEMENTATION
#include "stb_image.h"

namespace fs = std::filesystem;

inline GLuint g_mascotTex = 0;
inline bool g_mascotLoaded = false;

inline std::string FindMascotPath() {
    const char* home = getenv("HOME");
    std::string candidates[4] = {
        "assets/mascot.png",
        "../assets/mascot.png",
        home ? (std::string(home) + "/PrettaDS/assets/mascot.png") : "",
        home ? (std::string(home) + "/PrettaDS/system/mascot.png") : ""
    };
    for (const auto& p : candidates) {
        if (!p.empty() && fs::exists(p)) return p;
    }
    return "";
}

inline void SetPrettaWindowIcon(SDL_Window* win) {
    std::string p = FindMascotPath();
    if (p.empty() || !win) return;
    int w = 0, h = 0, ch = 0;
    unsigned char* data = stbi_load(p.c_str(), &w, &h, &ch, 4);
    if (!data) return;
    // Escalar icono a 64x64 con muestreo pixel-art para compatibilidad total con X11 / Windows / macOS
    unsigned char icon64[64 * 64 * 4];
    for (int y = 0; y < 64; ++y) {
        int sy = (y * h) / 64;
        for (int x = 0; x < 64; ++x) {
            int sx = (x * w) / 64;
            for (int k = 0; k < 4; ++k) icon64[(y * 64 + x) * 4 + k] = data[(sy * w + sx) * 4 + k];
        }
    }
    SDL_Surface* icon = SDL_CreateRGBSurfaceWithFormatFrom(icon64, 64, 64, 32, 64 * 4, SDL_PIXELFORMAT_RGBA32);
    if (icon) {
        SDL_SetWindowIcon(win, icon);
        SDL_FreeSurface(icon);
    }
    stbi_image_free(data);
}

inline GLuint GetCustomMascotTexture() {
    if (g_mascotLoaded) return g_mascotTex;
    g_mascotLoaded = true;
    std::string p = FindMascotPath();
    if (p.empty()) return 0;

    int w = 0, h = 0, ch = 0;
    unsigned char* data = stbi_load(p.c_str(), &w, &h, &ch, 4);
    if (!data) return 0;

    glGenTextures(1, &g_mascotTex);
    glBindTexture(GL_TEXTURE_2D, g_mascotTex);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, data);
    stbi_image_free(data);
    return g_mascotTex;
}

inline void DrawPrettaMascotBadge(ImDrawList* dl, ImVec2 center, float scale = 1.0f, int alpha = 255) {
    GLuint tex = GetCustomMascotTexture();
    if (tex != 0) {
        float r = 36.0f * scale;
        dl->AddImage((ImTextureID)(intptr_t)tex,
            ImVec2(center.x - r, center.y - r),
            ImVec2(center.x + r, center.y + r),
            ImVec2(0, 0), ImVec2(1, 1), IM_COL32(255, 255, 255, alpha));
    }
}

inline void ApplyPrettaMascotColors() {
    ImVec4* c = ImGui::GetStyle().Colors;
    c[ImGuiCol_WindowBg]         = ImVec4(0.05f, 0.06f, 0.08f, 0.97f);
    c[ImGuiCol_ChildBg]          = ImVec4(0.08f, 0.09f, 0.13f, 0.92f);
    c[ImGuiCol_Border]           = ImVec4(0.92f, 0.60f, 0.24f, 0.55f);
    c[ImGuiCol_Button]           = ImVec4(0.13f, 0.15f, 0.21f, 1.00f);
    c[ImGuiCol_ButtonHovered]    = ImVec4(0.95f, 0.55f, 0.70f, 0.88f);
    c[ImGuiCol_ButtonActive]     = ImVec4(0.92f, 0.60f, 0.24f, 1.00f);
    c[ImGuiCol_Header]           = ImVec4(0.15f, 0.17f, 0.24f, 0.90f);
    c[ImGuiCol_HeaderHovered]    = ImVec4(0.95f, 0.55f, 0.70f, 0.75f);
    c[ImGuiCol_HeaderActive]     = ImVec4(0.92f, 0.60f, 0.24f, 0.95f);
    c[ImGuiCol_CheckMark]        = ImVec4(0.95f, 0.55f, 0.70f, 1.00f);
    c[ImGuiCol_SliderGrab]       = ImVec4(0.92f, 0.60f, 0.24f, 1.00f);
    c[ImGuiCol_SliderGrabActive] = ImVec4(0.95f, 0.55f, 0.70f, 1.00f);
}
