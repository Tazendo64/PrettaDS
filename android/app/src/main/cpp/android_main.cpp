#include <SDL.h>
#include <SDL_opengles2.h>
#include "imgui.h"
#include "imgui_impl_sdl2.h"
#include "imgui_impl_opengl3.h"
#include "pretta_logo_embedded.hpp"
#include <string>
#include <vector>
#include <filesystem>
#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <sys/socket.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <unistd.h>

namespace fs = std::filesystem;

struct FoundRom {
    std::string name;
    std::string fullPath;
    std::string consoleTag;
    int consoleType; // 0=GBA, 1=DS, 2=DSi, 3=3DS
    float sizeMB;
};

static GLuint CreatePrettaLogoTexture() {
    GLuint tex = 0;
    glGenTextures(1, &tex);
    glBindTexture(GL_TEXTURE_2D, tex);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, PRETTA_LOGO_W, PRETTA_LOGO_H, 0, GL_RGBA, GL_UNSIGNED_BYTE, g_prettaLogoRgba);
    return tex;
}

static void ScanDirectoryRecursive(const fs::path& dir, int depth, std::vector<FoundRom>& out, const std::string& filterExt) {
    if (depth > 3) return;
    std::error_code ec;
    if (!fs::exists(dir, ec) || !fs::is_directory(dir, ec)) return;

    for (const auto& entry : fs::directory_iterator(dir, fs::directory_options::skip_permission_denied, ec)) {
        if (entry.is_directory(ec)) {
            std::string dname = entry.path().filename().string();
            if (!dname.empty() && dname[0] != '.' && dname != "Android") {
                ScanDirectoryRecursive(entry.path(), depth + 1, out, filterExt);
            }
            continue;
        }
        if (!entry.is_regular_file(ec)) continue;
        std::string ext = entry.path().extension().string();
        for (char& ch : ext) ch = (char)std::tolower((unsigned char)ch);

        std::string tag;
        int ctype = 0;
        if (ext == ".gba") { tag = "GBA"; ctype = 0; }
        else if (ext == ".nds") { tag = "NDS"; ctype = 1; }
        else if (ext == ".dsi") { tag = "DSi"; ctype = 2; }
        else if (ext == ".3ds" || ext == ".cci") { tag = "3DS"; ctype = 3; }
        else continue;

        if (!filterExt.empty() && ext != filterExt) continue;

        std::string fname = entry.path().filename().string();
        bool dup = false;
        for (const auto& item : out) if (item.name == fname) dup = true;
        if (!dup) {
            float mb = (float)entry.file_size(ec) / (1024.0f * 1024.0f);
            out.push_back({fname, entry.path().string(), tag, ctype, mb});
        }
    }
}

static std::vector<FoundRom> DeepScanDeviceStorage(const std::string& customFolder = "", const std::string& filterExt = "") {
    std::vector<FoundRom> list;
    std::vector<std::string> roots = {
        "/sdcard/Download",
        "/sdcard/ROMs",
        "/sdcard/Games",
        "/sdcard/Documents",
        "/storage/emulated/0/Download",
        "/storage/emulated/0/ROMs"
    };
    if (!customFolder.empty()) roots.insert(roots.begin(), customFolder);

    for (const auto& r : roots) {
        ScanDirectoryRecursive(r, 0, list, filterExt);
    }
    return list;
}

static std::string ExtractGoogleDriveId(const std::string& url) {
    size_t pos = url.find("/d/");
    if (pos != std::string::npos) {
        size_t end = url.find('/', pos + 3);
        return (end != std::string::npos) ? url.substr(pos + 3, end - (pos + 3)) : url.substr(pos + 3);
    }
    pos = url.find("id=");
    if (pos != std::string::npos) {
        size_t end = url.find('&', pos + 3);
        return (end != std::string::npos) ? url.substr(pos + 3, end - (pos + 3)) : url.substr(pos + 3);
    }
    return "";
}

static bool DrawTouchCircle(ImDrawList* dl, const char* id, const char* label, ImVec2 center, float radius,
                            ImU32 fillCol, ImU32 borderCol, ImU32 activeCol) {
    ImGui::SetCursorScreenPos(ImVec2(center.x - radius, center.y - radius));
    ImGui::InvisibleButton(id, ImVec2(radius * 2.0f, radius * 2.0f));
    bool pressed = ImGui::IsItemActive();

    dl->AddCircleFilled(ImVec2(center.x, center.y + 4.0f), radius, IM_COL32(0, 0, 0, 115), 32);
    dl->AddCircleFilled(center, radius, pressed ? activeCol : fillCol, 32);
    dl->AddCircle(center, radius, pressed ? IM_COL32(255, 255, 255, 240) : borderCol, 32, 2.5f);

    ImVec2 ts = ImGui::CalcTextSize(label);
    dl->AddText(ImVec2(center.x - ts.x * 0.5f, center.y - ts.y * 0.5f), IM_COL32(255, 255, 255, 245), label);
    return pressed;
}

static void DrawPrettaCitraMelonOverlay(int w, int h, float btnScale, float btnAlpha, int themeIdx,
                                        bool is3dsMode, std::string& lastInput) {
    ImGui::SetNextWindowPos(ImVec2(0, 0), ImGuiCond_Always);
    ImGui::SetNextWindowSize(ImVec2((float)w, (float)h), ImGuiCond_Always);
    ImGui::PushStyleColor(ImGuiCol_WindowBg, ImVec4(0, 0, 0, 0));
    ImGui::Begin("##PrettaTouchOverlay", nullptr,
        ImGuiWindowFlags_NoTitleBar | ImGuiWindowFlags_NoResize | ImGuiWindowFlags_NoMove |
        ImGuiWindowFlags_NoScrollbar | ImGuiWindowFlags_NoSavedSettings | ImGuiWindowFlags_NoBringToFrontOnFocus);

    ImDrawList* dl = ImGui::GetWindowDrawList();
    int a = (int)(btnAlpha * 255.0f);
    if (a < 50) a = 50;

    ImU32 fillCol   = IM_COL32(20, 22, 30, a);
    ImU32 borderCol = IM_COL32(235, 155, 60, 225);
    ImU32 activeCol = IM_COL32(242, 139, 178, 240);

    if (themeIdx == 1) {
        fillCol   = IM_COL32(38, 40, 48, a);
        borderCol = IM_COL32(245, 125, 40, 235);
        activeCol = IM_COL32(255, 150, 60, 245);
    } else if (themeIdx == 2) {
        fillCol   = IM_COL32(22, 32, 46, a);
        borderCol = IM_COL32(45, 175, 245, 235);
        activeCol = IM_COL32(80, 210, 255, 245);
    }

    float baseR = (float)std::min(w, h) * 0.062f * btnScale;
    if (baseR < 26.0f) baseR = 26.0f;
    float marginX = baseR * 1.45f;
    float bottomY = (float)h - baseR * 2.5f;

    if (DrawTouchCircle(dl, "##btnL", "L", ImVec2(marginX + baseR * 0.4f, baseR * 1.6f), baseR * 0.95f, fillCol, borderCol, activeCol)) lastInput = "L";
    if (DrawTouchCircle(dl, "##btnR", "R", ImVec2((float)w - marginX - baseR * 0.4f, baseR * 1.6f), baseR * 0.95f, fillCol, borderCol, activeCol)) lastInput = "R";

    if (is3dsMode) {
        ImVec2 padCenter(marginX + baseR * 1.55f, bottomY - baseR * 3.3f);
        float padOuterR = baseR * 1.45f;
        ImGui::SetCursorScreenPos(ImVec2(padCenter.x - padOuterR, padCenter.y - padOuterR));
        ImGui::InvisibleButton("##CirclePad3DS", ImVec2(padOuterR * 2.0f, padOuterR * 2.0f));
        ImVec2 knobPos = padCenter;
        if (ImGui::IsItemActive()) {
            ImVec2 mp = ImGui::GetIO().MousePos;
            float dx = mp.x - padCenter.x;
            float dy = mp.y - padCenter.y;
            float dist = std::sqrt(dx * dx + dy * dy);
            float maxDist = padOuterR * 0.55f;
            if (dist > maxDist && dist > 0.001f) { dx = (dx / dist) * maxDist; dy = (dy / dist) * maxDist; }
            knobPos = ImVec2(padCenter.x + dx, padCenter.y + dy);
            lastInput = "CirclePad 3DS";
        }
        dl->AddCircleFilled(padCenter, padOuterR, IM_COL32(16, 18, 24, a - 20), 36);
        dl->AddCircle(padCenter, padOuterR, borderCol, 36, 2.2f);
        dl->AddCircleFilled(knobPos, baseR * 0.78f, ImGui::IsItemActive() ? activeCol : fillCol, 32);
        dl->AddCircle(knobPos, baseR * 0.78f, IM_COL32(255, 255, 255, 200), 32, 2.0f);
    }

    float step = baseR * 1.55f;
    ImVec2 dpadC(marginX + step, bottomY);
    dl->AddRectFilled(ImVec2(dpadC.x - baseR * 0.65f, dpadC.y - step - baseR * 0.65f),
                      ImVec2(dpadC.x + baseR * 0.65f, dpadC.y + step + baseR * 0.65f), fillCol, 12.0f);
    dl->AddRectFilled(ImVec2(dpadC.x - step - baseR * 0.65f, dpadC.y - baseR * 0.65f),
                      ImVec2(dpadC.x + step + baseR * 0.65f, dpadC.y + baseR * 0.65f), fillCol, 12.0f);
    if (DrawTouchCircle(dl, "##up", "^", ImVec2(dpadC.x, dpadC.y - step), baseR * 0.85f, fillCol, borderCol, activeCol)) lastInput = "Arriba";
    if (DrawTouchCircle(dl, "##dn", "v", ImVec2(dpadC.x, dpadC.y + step), baseR * 0.85f, fillCol, borderCol, activeCol)) lastInput = "Abajo";
    if (DrawTouchCircle(dl, "##lt", "<", ImVec2(dpadC.x - step, dpadC.y), baseR * 0.85f, fillCol, borderCol, activeCol)) lastInput = "Izquierda";
    if (DrawTouchCircle(dl, "##rt", ">", ImVec2(dpadC.x + step, dpadC.y), baseR * 0.85f, fillCol, borderCol, activeCol)) lastInput = "Derecha";

    ImVec2 abxyC((float)w - marginX - step, bottomY);
    if (DrawTouchCircle(dl, "##btnX", "X", ImVec2(abxyC.x, abxyC.y - step), baseR * 0.92f, fillCol, borderCol, IM_COL32(70, 165, 255, 235))) lastInput = "X";
    if (DrawTouchCircle(dl, "##btnB", "B", ImVec2(abxyC.x, abxyC.y + step), baseR * 0.92f, fillCol, borderCol, IM_COL32(245, 195, 55, 235))) lastInput = "B";
    if (DrawTouchCircle(dl, "##btnY", "Y", ImVec2(abxyC.x - step, abxyC.y), baseR * 0.92f, fillCol, borderCol, IM_COL32(75, 215, 125, 235))) lastInput = "Y";
    if (DrawTouchCircle(dl, "##btnA", "A", ImVec2(abxyC.x + step, abxyC.y), baseR * 0.92f, fillCol, borderCol, IM_COL32(242, 139, 178, 245))) lastInput = "A (Pretta)";

    if (DrawTouchCircle(dl, "##sel", "SEL", ImVec2((float)w * 0.5f - baseR * 1.4f, (float)h - baseR * 0.95f), baseR * 0.72f, fillCol, borderCol, activeCol)) lastInput = "SELECT";
    if (DrawTouchCircle(dl, "##sta", "STA", ImVec2((float)w * 0.5f + baseR * 1.4f, (float)h - baseR * 0.95f), baseR * 0.72f, fillCol, borderCol, activeCol)) lastInput = "START";

    ImGui::End();
    ImGui::PopStyleColor();
}

extern "C" int SDL_main(int argc, char* argv[]) {
    if (SDL_Init(SDL_INIT_VIDEO | SDL_INIT_AUDIO | SDL_INIT_GAMECONTROLLER) != 0) return 1;

    SDL_GL_SetAttribute(SDL_GL_CONTEXT_PROFILE_MASK, SDL_GL_CONTEXT_PROFILE_ES);
    SDL_GL_SetAttribute(SDL_GL_CONTEXT_MAJOR_VERSION, 3);
python3 - << 'EOF'
ns = "http://schemas.android." + "com/apk/res/android"
manifest = f'''











'''
with open("android/app/src/main/AndroidManifest.xml", "w") as f:
f.write(manifest)
