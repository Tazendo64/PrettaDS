#pragma once
#include "imgui.h"
#include <string>
#include <algorithm>

inline void ApplyPrettaModernTheme() {
    ImGuiStyle& st = ImGui::GetStyle();
    st.WindowRounding = 12.0f;
    st.ChildRounding = 10.0f;
    st.FrameRounding = 8.0f;
    st.PopupRounding = 10.0f;
    st.ScrollbarRounding = 10.0f;
    st.GrabRounding = 8.0f;
    st.TabRounding = 8.0f;
    st.WindowPadding = ImVec2(14, 14);
    st.FramePadding = ImVec2(12, 8);
    st.ItemSpacing = ImVec2(10, 10);
    st.WindowBorderSize = 1.0f;
    st.FrameBorderSize = 0.0f;

    ImVec4* c = st.Colors;
    c[ImGuiCol_WindowBg]         = ImVec4(0.08f, 0.10f, 0.14f, 0.96f);
    c[ImGuiCol_ChildBg]          = ImVec4(0.11f, 0.13f, 0.18f, 0.90f);
    c[ImGuiCol_PopupBg]          = ImVec4(0.10f, 0.12f, 0.17f, 0.98f);
    c[ImGuiCol_Border]           = ImVec4(0.22f, 0.27f, 0.36f, 0.60f);
    c[ImGuiCol_FrameBg]          = ImVec4(0.15f, 0.18f, 0.25f, 1.00f);
    c[ImGuiCol_FrameBgHovered]   = ImVec4(0.20f, 0.25f, 0.34f, 1.00f);
    c[ImGuiCol_FrameBgActive]    = ImVec4(0.25f, 0.31f, 0.42f, 1.00f);
    c[ImGuiCol_TitleBg]          = ImVec4(0.07f, 0.09f, 0.12f, 1.00f);
    c[ImGuiCol_TitleBgActive]    = ImVec4(0.10f, 0.13f, 0.18f, 1.00f);
    c[ImGuiCol_MenuBarBg]        = ImVec4(0.07f, 0.09f, 0.13f, 0.98f);
    c[ImGuiCol_Button]           = ImVec4(0.18f, 0.22f, 0.30f, 1.00f);
    c[ImGuiCol_ButtonHovered]    = ImVec4(0.95f, 0.48f, 0.16f, 0.90f); // Acento Naranja Citra
    c[ImGuiCol_ButtonActive]     = ImVec4(0.18f, 0.65f, 0.95f, 1.00f); // Acento Azul melonDS
    c[ImGuiCol_Header]           = ImVec4(0.20f, 0.25f, 0.35f, 0.85f);
    c[ImGuiCol_HeaderHovered]    = ImVec4(0.95f, 0.48f, 0.16f, 0.75f);
    c[ImGuiCol_HeaderActive]     = ImVec4(0.18f, 0.65f, 0.95f, 0.95f);
    c[ImGuiCol_Header]              = ImVec4(0.13f, 0.16f, 0.22f, 1.00f);
    c[ImGuiCol_HeaderHovered]       = ImVec4(0.95f, 0.48f, 0.16f, 0.85f);
    c[ImGuiCol_HeaderActive]        = ImVec4(0.92f, 0.44f, 0.14f, 1.00f);
    c[ImGuiCol_CheckMark]        = ImVec4(0.25f, 0.75f, 1.00f, 1.00f);
    c[ImGuiCol_SliderGrab]       = ImVec4(0.95f, 0.48f, 0.16f, 1.00f);
    c[ImGuiCol_SliderGrabActive] = ImVec4(0.25f, 0.75f, 1.00f, 1.00f);
}

// Dibuja un boton circular moderno estilo Citra / melonDS Android
inline void DrawCirclePadBtn(ImDrawList* dl, const char* label, int retroId, ImVec2 center, float radius,
                             ImU32 fillCol, ImU32 activeCol, bool* virtualButtons) {
    ImVec2 pMin(center.x - radius, center.y - radius);
    ImVec2 pMax(center.x + radius, center.y + radius);
    ImGui::SetCursorScreenPos(pMin);
    ImGui::InvisibleButton(label, ImVec2(radius * 2.0f, radius * 2.0f));
    bool pressed = ImGui::IsItemActive();
    if (pressed) virtualButtons[retroId] = true;

    dl->AddCircleFilled(ImVec2(center.x, center.y + 3.0f), radius, IM_COL32(0, 0, 0, 90), 32);
    dl->AddCircleFilled(center, radius, pressed ? activeCol : fillCol, 32);
    dl->AddCircle(center, radius, IM_COL32(255, 255, 255, pressed ? 220 : 95), 32, 2.0f);

    ImVec2 txtSz = ImGui::CalcTextSize(label);
    dl->AddText(ImVec2(center.x - txtSz.x * 0.5f, center.y - txtSz.y * 0.5f), IM_COL32(255, 255, 255, 240), label);
}
