#pragma once
#include <SDL.h>
#include <SDL_opengl.h>
#include <vector>
#include <string>
#include <cmath>
#include <filesystem>

namespace fs = std::filesystem;

struct VisualEngine {
    int shaderIdx = 0;      // 0=Nitido, 1=Suave, 2=Matriz LCD, 3=CRT Scanlines, 4=Realce HD
    int wallpaperIdx = 1;   // 0=Oscuro Puro, 1=Galaxia 3DS, 2=Indigo GBA, 3=Aqua DSi, 4=Personalizado
    bool showBezel = true;  // Mostrar render/carcasa de la consola alrededor de las pantallas
    float brightness = 1.0f;
    GLuint wallpaperTex = 0;
    int lastGeneratedWp = -1;
        std::vector<std::string> communityPacks = {
        "[Shader] Matriz LCD Retroiluminada GBA/DSi",
        "[Render] Carcasas Edicion Especial (GBA SP / New 3DS)",
        "[Wallpaper] Aurora & Estrellas 3DS HD"
    };
    int selectedPackIdx = 0;
    std::string syncStatus = "Listo para actualizar desde red";

    template <typename SrvT>
    void UpdateFromCommunity(SrvT& srv, const char* host, int port, const std::string& baseDir) {
        std::string cat = srv.HttpGet(host, port, "/api/visuals/catalog");
        if (cat.empty()) {
            syncStatus = "Sin conexion con servidor visual (puerto 8080)";
            return;
        }
        std::vector<std::string> names;
        size_t pos = 0;
        while ((pos = cat.find("\"name\": \"", pos)) != std::string::npos) {
            pos += 9;
            size_t end = cat.find("\"", pos);
            if (end != std::string::npos) {
                names.push_back(cat.substr(pos, end - pos));
                pos = end + 1;
            }
        }
        if (!names.empty()) communityPacks = names;

        std::string blob = srv.HttpGet(host, port, "/api/visuals/download?id=community_pack");
        if (!blob.empty()) {
            fs::create_directories(baseDir + "/wallpapers");
            fs::create_directories(baseDir + "/shaders");
            std::ofstream f1(baseDir + "/wallpapers/community_aurora.pack", std::ios::binary);
            if (f1) f1.write(blob.data(), blob.size());
            std::ofstream f2(baseDir + "/shaders/lcd_pro_v2.glsl", std::ios::binary);
            if (f2) f2.write(blob.data(), blob.size());
            wallpaperIdx = 4; // Activa automaticamente el nuevo wallpaper descargado
            lastGeneratedWp = -1;
            syncStatus = "Actualizado (" + std::to_string(communityPacks.size()) + " packs instalados)";
        }
    }

    std::string wpStatus = "Shaders y Renders OpenGL activos";

    void GenerateCommunityWallpaper(int styleId) {
        if (wallpaperTex != 0 && lastGeneratedWp == styleId) return;
        const int W = 256, H = 256;
        std::vector<uint32_t> pixels(W * H);

        for (int y = 0; y < H; ++y) {
            float ny = (float)y / (float)H;
            for (int x = 0; x < W; ++x) {
                float nx = (float)x / (float)W;
                uint8_t r = 15, g = 18, b = 24;

                if (styleId == 1) { // Galaxia 3DS (Azul profundo + nebulosa violeta y estrellas)
                    float wave = std::sin(nx * 6.28f + ny * 3.14f) * 0.5f + 0.5f;
                    r = (uint8_t)(18 + wave * 45);
                    g = (uint8_t)(22 + (1.0f - ny) * 35);
                    b = (uint8_t)(55 + ny * 95);
                    if (((x * 73 + y * 151) % 997) == 0) { r = 240; g = 245; b = 255; }
                } else if (styleId == 2) { // Indigo Clasico GBA + rejilla sutil
                    r = (uint8_t)(42 + (1.0f - ny) * 28);
                    g = (uint8_t)(30 + (1.0f - ny) * 20);
                    b = (uint8_t)(95 + ny * 45);
                    if ((x % 16 == 0) || (y % 16 == 0)) { r += 8; g += 8; b += 12; }
                } else if (styleId == 4) { // Pack Comunitario Descargado (Aurora / Sunset)
                    float wave = std::cos(nx * 5.0f - ny * 4.0f) * 0.5f + 0.5f;
                    r = (uint8_t)(28 + wave * 95);
                    g = (uint8_t)(45 + (1.0f - nx) * 85);
                    b = (uint8_t)(90 + ny * 110);
                    if (((x * 37 + y * 91) % 613) == 0) { r = 255; g = 230; b = 180; }
                } else if (styleId == 3) { // Aqua / Cian Nintendo DSi & StreetPass
                    float diag = (nx + ny) * 0.5f;
                    r = (uint8_t)(12 + diag * 25);
                    g = (uint8_t)(65 + (1.0f - diag) * 75);
                    b = (uint8_t)(95 + diag * 85);
                }
                pixels[y * W + x] = (0xFF << 24) | (b << 16) | (g << 8) | r;
            }
        }

        if (wallpaperTex == 0) glGenTextures(1, &wallpaperTex);
        glBindTexture(GL_TEXTURE_2D, wallpaperTex);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, W, H, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels.data());
        lastGeneratedWp = styleId;
    }

    void RenderWallpaper(int w, int h) {
        if (wallpaperIdx == 0) return;
        GenerateCommunityWallpaper(wallpaperIdx);
        glEnable(GL_TEXTURE_2D);
        glBindTexture(GL_TEXTURE_2D, wallpaperTex);
        glColor3f(0.85f, 0.85f, 0.90f);
        glBegin(GL_QUADS);
        glTexCoord2f(0, 0); glVertex2f(0, 0);
        glTexCoord2f(1, 0); glVertex2f((float)w, 0);
        glTexCoord2f(1, 1); glVertex2f((float)w, (float)h);
        glTexCoord2f(0, 1); glVertex2f(0, (float)h);
        glEnd();
        glDisable(GL_TEXTURE_2D);
    }

    // Dibuja el render / carcasa estetica alrededor de la consola (0=GBA, 1=DS, 2=DSi, 3=3DS)
    void RenderConsoleBezel(int consoleType, float x, float y, float w, float h, bool isBottom = false) {
        if (!showBezel) return;
        float pad = 12.0f;
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);

        if (consoleType == 0) glColor4f(0.26f, 0.20f, 0.52f, 0.92f);      // GBA Indigo
        else if (consoleType == 1) glColor4f(0.72f, 0.74f, 0.78f, 0.92f); // DS Plata Clasico
        else if (consoleType == 2) glColor4f(0.14f, 0.15f, 0.18f, 0.95f); // DSi Negro Mate
        else glColor4f(0.10f, 0.28f, 0.58f, 0.94f);                       // 3DS Azul Cosmico

        glBegin(GL_QUADS);
        glVertex2f(x - pad, y - pad);
        glVertex2f(x + w + pad, y - pad);
        glVertex2f(x + w + pad, y + h + pad);
        glVertex2f(x - pad, y + h + pad);
        glEnd();

        // Lente de camara decorativa en pantalla superior de DSi y 3DS
        if (!isBottom && (consoleType == 2 || consoleType == 3)) {
            float cx = x + w * 0.5f, cy = y + h + 6.0f;
            glColor4f(0.05f, 0.05f, 0.08f, 1.0f);
            glPointSize(6.0f);
            glBegin(GL_POINTS); glVertex2f(cx, cy); glEnd();
        }
        glDisable(GL_BLEND);
    }

    void ApplyPostShader(float x, float y, float w, float h) {
        if (shaderIdx == 2) { // Matriz LCD Portatil (GBA / DS / DSi)
            glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
            glColor4f(0.0f, 0.0f, 0.0f, 0.22f);
            glBegin(GL_LINES);
            for (float sy = y; sy < y + h; sy += 3.0f) { glVertex2f(x, sy); glVertex2f(x + w, sy); }
            for (float sx = x; sx < x + w; sx += 3.0f) { glVertex2f(sx, y); glVertex2f(sx, y + h); }
            glEnd();
            glDisable(GL_BLEND);
        } else if (shaderIdx == 3) { // CRT Scanlines Retro
            glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
            glColor4f(0.0f, 0.0f, 0.0f, 0.35f);
            glBegin(GL_LINES);
            for (float sy = y; sy < y + h; sy += 2.5f) { glVertex2f(x, sy); glVertex2f(x + w, sy); }
            glEnd();
            glDisable(GL_BLEND);
        }
    }
};
