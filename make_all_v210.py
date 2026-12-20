# 1. Escribir seedless_widgets.hpp completo
widgets_hpp = r'''#pragma once
#include "imgui.h"
#include <cstdio>
#include <string>

inline void ApplySeedlessPrettaStyle(bool lightMode = false) {
    ImGuiStyle& st = ImGui::GetStyle();
    st.WindowBorderSize = 0.0f;
    st.ChildBorderSize = 0.0f;
    st.FrameBorderSize = 0.0f;
    st.WindowPadding = ImVec2(0, 0);
    st.FrameRounding = 12.0f;
    st.ChildRounding = 14.0f;
    st.GrabRounding = 12.0f;

    ImVec4* c = st.Colors;
    if (lightMode) {
        c[ImGuiCol_WindowBg]      = ImVec4(0.95f, 0.94f, 0.91f, 1.00f);
        c[ImGuiCol_ChildBg]       = ImVec4(0.95f, 0.94f, 0.91f, 1.00f);
        c[ImGuiCol_Button]        = ImVec4(0.90f, 0.89f, 0.86f, 1.00f);
        c[ImGuiCol_ButtonHovered] = ImVec4(0.86f, 0.85f, 0.82f, 1.00f);
        c[ImGuiCol_Text]          = ImVec4(0.12f, 0.13f, 0.15f, 1.00f);
    } else {
        c[ImGuiCol_WindowBg]      = ImVec4(0.08f, 0.09f, 0.10f, 1.00f);
        c[ImGuiCol_ChildBg]       = ImVec4(0.08f, 0.09f, 0.10f, 1.00f);
        c[ImGuiCol_Button]        = ImVec4(0.13f, 0.14f, 0.16f, 1.00f);
        c[ImGuiCol_ButtonHovered] = ImVec4(0.17f, 0.18f, 0.21f, 1.00f);
        c[ImGuiCol_Text]          = ImVec4(0.94f, 0.95f, 0.96f, 1.00f);
    }
}

inline bool SeedlessCategoryCard(const char* id, const char* badge, ImU32 badgeCol,
                                 const char* title, const char* subtitle, float w, bool selected, bool lightMode) {
    ImGui::PushID(id);
    ImVec2 p = ImGui::GetCursorScreenPos();
    float h = 86.0f;
    bool clicked = ImGui::InvisibleButton("##cat", ImVec2(w, h));
    ImDrawList* dl = ImGui::GetWindowDrawList();

    ImU32 bgCol = lightMode ? IM_COL32(238, 236, 230, 255) : IM_COL32(30, 32, 36, 255);
    if (ImGui::IsItemHovered()) bgCol = lightMode ? IM_COL32(230, 228, 222, 255) : IM_COL32(38, 41, 47, 255);

    dl->AddRectFilled(p, ImVec2(p.x + w, p.y + h), bgCol, 14.0f);
    if (selected || ImGui::IsItemHovered()) {
        dl->AddRect(p, ImVec2(p.x + w, p.y + h), IM_COL32(235, 85, 75, 235), 14.0f, 0, 2.2f);
    }

    dl->AddRectFilled(ImVec2(p.x + 16.0f, p.y + 23.0f), ImVec2(p.x + 56.0f, p.y + 63.0f), badgeCol, 10.0f);
    ImVec2 bSz = ImGui::CalcTextSize(badge);
    dl->AddText(ImVec2(p.x + 36.0f - bSz.x * 0.5f, p.y + 43.0f - bSz.y * 0.5f), IM_COL32(255, 255, 255, 255), badge);

    ImU32 tCol = lightMode ? IM_COL32(25, 28, 32, 255) : IM_COL32(242, 244, 248, 255);
    ImU32 sCol = lightMode ? IM_COL32(105, 110, 118, 255) : IM_COL32(142, 147, 156, 255);
    dl->AddText(ImVec2(p.x + 72.0f, p.y + 18.0f), tCol, title);
    dl->AddText(ImVec2(p.x + 72.0f, p.y + 46.0f), sCol, subtitle);
    dl->AddText(ImVec2(p.x + w - 26.0f, p.y + 34.0f), sCol, ">");

    ImGui::PopID();
    return clicked;
}

inline bool SeedlessToggleRow(const char* id, const char* title, const char* subtitle, bool* val, float w, bool lightMode) {
    ImGui::PushID(id);
    ImVec2 p = ImGui::GetCursorScreenPos();
    float h = 76.0f;
    bool clicked = ImGui::InvisibleButton("##tgl", ImVec2(w, h));
    if (clicked) *val = !(*val);

    ImDrawList* dl = ImGui::GetWindowDrawList();
    ImU32 bgCol = lightMode ? IM_COL32(238, 236, 230, 255) : IM_COL32(30, 32, 36, 255);
    dl->AddRectFilled(p, ImVec2(p.x + w, p.y + h), bgCol, 14.0f);
    if (ImGui::IsItemHovered()) dl->AddRect(p, ImVec2(p.x + w, p.y + h), IM_COL32(235, 85, 75, 220), 14.0f, 0, 2.0f);

    ImU32 tCol = lightMode ? IM_COL32(25, 28, 32, 255) : IM_COL32(242, 244, 248, 255);
    ImU32 sCol = lightMode ? IM_COL32(105, 110, 118, 255) : IM_COL32(142, 147, 156, 255);
    dl->AddText(ImVec2(p.x + 18.0f, p.y + 15.0f), tCol, title);
    dl->AddText(ImVec2(p.x + 18.0f, p.y + 42.0f), sCol, subtitle);

    float swW = 54.0f, swH = 30.0f;
    ImVec2 swMin(p.x + w - swW - 20.0f, p.y + (h - swH) * 0.5f);
    ImVec2 swMax(swMin.x + swW, swMin.y + swH);
    ImU32 trackCol = *val ? IM_COL32(82, 196, 108, 255) : IM_COL32(72, 76, 84, 255);
    dl->AddRectFilled(swMin, swMax, trackCol, swH * 0.5f);
    float knobX = *val ? (swMax.x - swH * 0.5f) : (swMin.x + swH * 0.5f);
    dl->AddCircleFilled(ImVec2(knobX, swMin.y + swH * 0.5f), swH * 0.38f, IM_COL32(255, 255, 255, 255), 24);

    ImGui::PopID();
    return clicked;
}

inline bool SeedlessChoiceRow(const char* id, const char* title, const char* subtitle, const char* valueText, float w, bool lightMode) {
    ImGui::PushID(id);
    ImVec2 p = ImGui::GetCursorScreenPos();
    float h = 76.0f;
    bool clicked = ImGui::InvisibleButton("##chc", ImVec2(w, h));

    ImDrawList* dl = ImGui::GetWindowDrawList();
    ImU32 bgCol = lightMode ? IM_COL32(238, 236, 230, 255) : IM_COL32(30, 32, 36, 255);
    dl->AddRectFilled(p, ImVec2(p.x + w, p.y + h), bgCol, 14.0f);
    if (ImGui::IsItemHovered()) dl->AddRect(p, ImVec2(p.x + w, p.y + h), IM_COL32(235, 85, 75, 220), 14.0f, 0, 2.0f);

    ImU32 tCol = lightMode ? IM_COL32(25, 28, 32, 255) : IM_COL32(242, 244, 248, 255);
    ImU32 sCol = lightMode ? IM_COL32(105, 110, 118, 255) : IM_COL32(142, 147, 156, 255);
    dl->AddText(ImVec2(p.x + 18.0f, p.y + 15.0f), tCol, title);
    dl->AddText(ImVec2(p.x + 18.0f, p.y + 42.0f), sCol, subtitle);

    std::string valLabel = std::string(valueText) + " >";
    ImVec2 vSz = ImGui::CalcTextSize(valLabel.c_str());
    dl->AddText(ImVec2(p.x + w - vSz.x - 20.0f, p.y + (h - vSz.y) * 0.5f), IM_COL32(82, 196, 108, 255), valLabel.c_str());

    ImGui::PopID();
    return clicked;
}

inline bool SeedlessStepperRow(const char* id, const char* title, const char* subtitle, int* val, int minV, int maxV, const char* unit, float w, bool lightMode) {
    ImGui::PushID(id);
    ImVec2 p = ImGui::GetCursorScreenPos();
    float h = 76.0f;
    ImDrawList* dl = ImGui::GetWindowDrawList();
    ImU32 bgCol = lightMode ? IM_COL32(238, 236, 230, 255) : IM_COL32(30, 32, 36, 255);
    dl->AddRectFilled(p, ImVec2(p.x + w, p.y + h), bgCol, 14.0f);

    ImU32 tCol = lightMode ? IM_COL32(25, 28, 32, 255) : IM_COL32(242, 244, 248, 255);
    ImU32 sCol = lightMode ? IM_COL32(105, 110, 118, 255) : IM_COL32(142, 147, 156, 255);
    dl->AddText(ImVec2(p.x + 18.0f, p.y + 15.0f), tCol, title);
    dl->AddText(ImVec2(p.x + 18.0f, p.y + 42.0f), sCol, subtitle);

    bool changed = false;
    ImGui::SetCursorScreenPos(ImVec2(p.x + w - 185.0f, p.y + 18.0f));
    if (ImGui::Button("-", ImVec2(40, 40))) { if (*val > minV) { (*val)--; changed = true; } }
    ImGui::SameLine();
    char buf[32];
    std::snprintf(buf, sizeof(buf), "%d %s", *val, unit);
    ImGui::SetCursorPosY(ImGui::GetCursorPosY() + 8.0f);
    ImGui::Text("%s", buf);
    ImGui::SameLine();
    ImGui::SetCursorPosY(ImGui::GetCursorPosY() - 8.0f);
    if (ImGui::Button("+", ImVec2(40, 40))) { if (*val < maxV) { (*val)++; changed = true; } }

    ImGui::PopID();
    return changed;
}
'''

with open("android/app/src/main/cpp/seedless_widgets.hpp", "w") as f:
    f.write(widgets_hpp)

# 2. Escribir android_main.cpp completo (Biblioteca Grid/List + Splash Loading + Settings SeedlessDS + Juego)
android_cpp = r'''#include <SDL.h>
#include <SDL_opengles2.h>
#include <jni.h>
#include "imgui.h"
#include "imgui_impl_sdl2.h"
#include "imgui_impl_opengl3.h"
#include "pretta_logo_embedded.hpp"
#include "seedless_widgets.hpp"
#include <string>
#include <vector>
#include <filesystem>
#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <mutex>

namespace fs = std::filesystem;

struct RomItem {
    std::string title;
    std::string filename;
    std::string fullPath;
    std::string consoleTag;
    bool isFavorite = false;
    int bootMode = 0;
    int micSource = 0;
    int padLayout = 0;
    std::string gbaSlot = "None";
};

static std::mutex g_romMtx;
static std::vector<RomItem> g_roms;

static void AddRomIfNew(const fs::path& p, const std::string& filterTag = "") {
    std::error_code ec;
    if (!fs::exists(p, ec) || !fs::is_regular_file(p, ec)) return;
    std::string ext = p.extension().string();
    for (char& ch : ext) ch = (char)std::tolower((unsigned char)ch);
    std::string tag;
    if (ext == ".gba") tag = "GBA";
    else if (ext == ".nds") tag = "NDS";
    else if (ext == ".dsi" || ext == ".app") tag = "DSi";
    else if (ext == ".3ds" || ext == ".cci") tag = "3DS";
    else if (ext == ".zip") tag = "ZIP";
    else return;

    if (!filterTag.empty() && filterTag != "ALL" && filterTag != "FAVORITES" && filterTag != "RA" && tag != filterTag) return;
    std::string fn = p.filename().string();
    for (const auto& r : g_roms) if (r.filename == fn) return;
    g_roms.push_back({p.stem().string(), fn, p.string(), tag, false});
}

static void ScanFolderDepth(const fs::path& dir, int depth, const std::string& filterTag) {
    if (depth > 3) return;
    std::error_code ec;
    if (!fs::exists(dir, ec) || !fs::is_directory(dir, ec)) return;
    for (const auto& e : fs::directory_iterator(dir, fs::directory_options::skip_permission_denied, ec)) {
        if (e.is_directory(ec)) {
            std::string dn = e.path().filename().string();
            if (!dn.empty() && dn[0] != '.' && dn != "Android") ScanFolderDepth(e.path(), depth + 1, filterTag);
        } else {
            AddRomIfNew(e.path(), filterTag);
        }
    }
}

static void RefreshLibrary(const std::string& internalDir, const std::string& filterTag = "ALL") {
    std::lock_guard<std::mutex> lk(g_romMtx);
    g_roms.clear();
    if (!internalDir.empty()) ScanFolderDepth(internalDir, 0, filterTag);
    ScanFolderDepth("/sdcard/Download", 0, filterTag);
    ScanFolderDepth("/sdcard/ROMs", 0, filterTag);
    ScanFolderDepth("/storage/emulated/0/Download", 0, filterTag);
}

extern "C" JNIEXPORT void JNICALL
Java_com_prettads_emu_PrettaActivity_nativeOnRomImported(JNIEnv* env, jclass, jstring jpath) {
    const char* p = env->GetStringUTFChars(jpath, nullptr);
    if (p) {
cd ~/PrettaDS
python3 - << 'EOF'
import os

# 1. seedless_widgets.hpp completo
w_code = '''#pragma once
#include "imgui.h"
#include <cstdio>
#include <string>
#include <algorithm>

inline void ApplySeedlessPrettaStyle(bool lightMode = false) {
    ImGuiStyle& st = ImGui::GetStyle();
    st.WindowBorderSize = 0.0f; st.ChildBorderSize = 0.0f; st.FrameBorderSize = 0.0f;
    st.WindowPadding = ImVec2(0, 0); st.FrameRounding = 12.0f; st.ChildRounding = 14.0f; st.GrabRounding = 12.0f;
    ImVec4* c = st.Colors;
    if (lightMode) {
        c[ImGuiCol_WindowBg] = ImVec4(0.95f, 0.94f, 0.91f, 1.00f); c[ImGuiCol_ChildBg] = ImVec4(0.95f, 0.94f, 0.91f, 1.00f);
        c[ImGuiCol_Button] = ImVec4(0.90f, 0.89f, 0.86f, 1.00f); c[ImGuiCol_ButtonHovered] = ImVec4(0.86f, 0.85f, 0.82f, 1.00f);
        c[ImGuiCol_Text] = ImVec4(0.12f, 0.13f, 0.15f, 1.00f);
    } else {
        c[ImGuiCol_WindowBg] = ImVec4(0.08f, 0.09f, 0.10f, 1.00f); c[ImGuiCol_ChildBg] = ImVec4(0.08f, 0.09f, 0.10f, 1.00f);
        c[ImGuiCol_Button] = ImVec4(0.13f, 0.14f, 0.16f, 1.00f); c[ImGuiCol_ButtonHovered] = ImVec4(0.17f, 0.18f, 0.21f, 1.00f);
        c[ImGuiCol_Text] = ImVec4(0.94f, 0.95f, 0.96f, 1.00f);
    }
}

inline bool SeedlessCategoryCard(const char* id, const char* badge, ImU32 badgeCol, const char* title, const char* sub, float w, bool sel, bool light) {
    ImGui::PushID(id); ImVec2 p = ImGui::GetCursorScreenPos(); float h = 84.0f;
    bool clk = ImGui::InvisibleButton("##cat", ImVec2(w, h)); ImDrawList* dl = ImGui::GetWindowDrawList();
    ImU32 bg = light ? IM_COL32(238,236,230,255) : IM_COL32(30,32,36,255);
    dl->AddRectFilled(p, ImVec2(p.x+w, p.y+h), bg, 14.0f);
    if (sel || ImGui::IsItemHovered()) dl->AddRect(p, ImVec2(p.x+w, p.y+h), IM_COL32(235,85,75,235), 14.0f, 0, 2.2f);
    dl->AddRectFilled(ImVec2(p.x+16, p.y+22), ImVec2(p.x+56, p.y+62), badgeCol, 10.0f);
    ImVec2 bS = ImGui::CalcTextSize(badge);
    dl->AddText(ImVec2(p.x+36-bS.x*0.5f, p.y+42-bS.y*0.5f), IM_COL32(255,255,255,255), badge);
    dl->AddText(ImVec2(p.x+72, p.y+17), light ? IM_COL32(25,28,32,255) : IM_COL32(242,244,248,255), title);
    dl->AddText(ImVec2(p.x+72, p.y+45), IM_COL32(142,147,156,255), sub);
    dl->AddText(ImVec2(p.x+w-26, p.y+33), IM_COL32(142,147,156,255), ">");
    ImGui::PopID(); return clk;
}

inline bool SeedlessToggleRow(const char* id, const char* title, const char* sub, bool* val, float w, bool light) {
    ImGui::PushID(id); ImVec2 p = ImGui::GetCursorScreenPos(); float h = 74.0f;
    bool clk = ImGui::InvisibleButton("##tgl", ImVec2(w, h)); if (clk) *val = !(*val);
    ImDrawList* dl = ImGui::GetWindowDrawList();
    dl->AddRectFilled(p, ImVec2(p.x+w, p.y+h), light ? IM_COL32(238,236,230,255) : IM_COL32(30,32,36,255), 14.0f);
    if (ImGui::IsItemHovered()) dl->AddRect(p, ImVec2(p.x+w, p.y+h), IM_COL32(235,85,75,220), 14.0f, 0, 2.0f);
    dl->AddText(ImVec2(p.x+18, p.y+14), light ? IM_COL32(25,28,32,255) : IM_COL32(242,244,248,255), title);
    dl->AddText(ImVec2(p.x+18, p.y+41), IM_COL32(142,147,156,255), sub);
    float swW = 54.0f, swH = 30.0f; ImVec2 sMin(p.x+w-swW-20, p.y+(h-swH)*0.5f), sMax(sMin.x+swW, sMin.y+swH);
    dl->AddRectFilled(sMin, sMax, *val ? IM_COL32(82,196,108,255) : IM_COL32(72,76,84,255), swH*0.5f);
    dl->AddCircleFilled(ImVec2(*val ? (sMax.x-swH*0.5f) : (sMin.x+swH*0.5f), sMin.y+swH*0.5f), swH*0.38f, IM_COL32(255,255,255,255), 24);
    ImGui::PopID(); return clk;
}

inline bool SeedlessChoiceRow(const char* id, const char* title, const char* sub, const char* valTxt, float w, bool light) {
    ImGui::PushID(id); ImVec2 p = ImGui::GetCursorScreenPos(); float h = 74.0f;
    bool clk = ImGui::InvisibleButton("##chc", ImVec2(w, h)); ImDrawList* dl = ImGui::GetWindowDrawList();
    dl->AddRectFilled(p, ImVec2(p.x+w, p.y+h), light ? IM_COL32(238,236,230,255) : IM_COL32(30,32,36,255), 14.0f);
    if (ImGui::IsItemHovered()) dl->AddRect(p, ImVec2(p.x+w, p.y+h), IM_COL32(235,85,75,220), 14.0f, 0, 2.0f);
    dl->AddText(ImVec2(p.x+18, p.y+14), light ? IM_COL32(25,28,32,255) : IM_COL32(242,244,248,255), title);
    dl->AddText(ImVec2(p.x+18, p.y+41), IM_COL32(142,147,156,255), sub);
    std::string vl = std::string(valTxt) + " >"; ImVec2 vS = ImGui::CalcTextSize(vl.c_str());
    dl->AddText(ImVec2(p.x+w-vS.x-20, p.y+(h-vS.y)*0.5f), IM_COL32(82,196,108,255), vl.c_str());
    ImGui::PopID(); return clk;
}

inline bool SeedlessStepperRow(const char* id, const char* title, const char* sub, int* val, int minV, int maxV, const char* unit, float w, bool light) {
    ImGui::PushID(id); ImVec2 p = ImGui::GetCursorScreenPos(); float h = 74.0f; ImDrawList* dl = ImGui::GetWindowDrawList();
    dl->AddRectFilled(p, ImVec2(p.x+w, p.y+h), light ? IM_COL32(238,236,230,255) : IM_COL32(30,32,36,255), 14.0f);
    dl->AddText(ImVec2(p.x+18, p.y+14), light ? IM_COL32(25,28,32,255) : IM_COL32(242,244,248,255), title);
    dl->AddText(ImVec2(p.x+18, p.y+41), IM_COL32(142,147,156,255), sub);
    bool chg = false; ImGui::SetCursorScreenPos(ImVec2(p.x+w-185, p.y+17));
    if (ImGui::Button("-", ImVec2(40,40))) { if (*val > minV) { (*val)--; chg = true; } }
    ImGui::SameLine(); char b[32]; std::snprintf(b, 32, "%d %s", *val, unit);
    ImGui::SetCursorPosY(ImGui::GetCursorPosY()+8); ImGui::Text("%s", b); ImGui::SameLine(); ImGui::SetCursorPosY(ImGui::GetCursorPosY()-8);
    if (ImGui::Button("+", ImVec2(40,40))) { if (*val < maxV) { (*val)++; chg = true; } }
    ImGui::PopID(); return chg;
}
'''
os.makedirs("android/app/src/main/cpp", exist_ok=True)
open("android/app/src/main/cpp/seedless_widgets.hpp", "w").write(w_code)
print("Parte A (widgets) OK")
