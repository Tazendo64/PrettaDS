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
    int consoleType;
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
            if (!dname.empty() && dname[0] != '.' && dname != "Android") ScanDirectoryRecursive(entry.path(), depth + 1, out, filterExt);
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
        if (!dup) out.push_back({fname, entry.path().string(), tag, ctype, (float)entry.file_size(ec) / (1024.0f * 1024.0f)});
    }
}

static std::vector<FoundRom> DeepScanDeviceStorage(const std::string& customFolder = "", const std::string& filterExt = "") {
    std::vector<FoundRom> list;
    std::vector<std::string> roots = { "/sdcard/Download", "/sdcard/ROMs", "/sdcard/Games", "/sdcard/Documents", "/storage/emulated/0/Download", "/storage/emulated/0/ROMs" };
    if (!customFolder.empty()) roots.insert(roots.begin(), customFolder);
    for (const auto& r : roots) ScanDirectoryRecursive(r, 0, list, filterExt);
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

static bool DrawTouchCircle(ImDrawList* dl, const char* id, const char* label, ImVec2 center, float radius, ImU32 fillCol, ImU32 borderCol, ImU32 activeCol) {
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

static void DrawPrettaCitraMelonOverlay(int w, int h, float btnScale, float btnAlpha, int themeIdx, bool is3dsMode, std::string& lastInput) {
    ImGui::SetNextWindowPos(ImVec2(0, 0), ImGuiCond_Always);
    ImGui::SetNextWindowSize(ImVec2((float)w, (float)h), ImGuiCond_Always);
    ImGui::PushStyleColor(ImGuiCol_WindowBg, ImVec4(0, 0, 0, 0));
    ImGui::Begin("##PrettaTouchOverlay", nullptr, ImGuiWindowFlags_NoTitleBar | ImGuiWindowFlags_NoResize | ImGuiWindowFlags_NoMove | ImGuiWindowFlags_NoScrollbar | ImGuiWindowFlags_NoSavedSettings | ImGuiWindowFlags_NoBringToFrontOnFocus);
    ImDrawList* dl = ImGui::GetWindowDrawList();
    int a = std::max(50, (int)(btnAlpha * 255.0f));
    ImU32 fillCol = (themeIdx == 1) ? IM_COL32(38, 40, 48, a) : (themeIdx == 2 ? IM_COL32(22, 32, 46, a) : IM_COL32(20, 22, 30, a));
    ImU32 borderCol = (themeIdx == 1) ? IM_COL32(245, 125, 40, 235) : (themeIdx == 2 ? IM_COL32(45, 175, 245, 235) : IM_COL32(235, 155, 60, 225));
    ImU32 activeCol = (themeIdx == 1) ? IM_COL32(255, 150, 60, 245) : (themeIdx == 2 ? IM_COL32(80, 210, 255, 245) : IM_COL32(242, 139, 178, 240));
    float baseR = std::max(26.0f, (float)std::min(w, h) * 0.062f * btnScale);
    float marginX = baseR * 1.45f, bottomY = (float)h - baseR * 2.5f;
    if (DrawTouchCircle(dl, "##btnL", "L", ImVec2(marginX + baseR * 0.4f, baseR * 1.6f), baseR * 0.95f, fillCol, borderCol, activeCol)) lastInput = "L";
    if (DrawTouchCircle(dl, "##btnR", "R", ImVec2((float)w - marginX - baseR * 0.4f, baseR * 1.6f), baseR * 0.95f, fillCol, borderCol, activeCol)) lastInput = "R";
    if (is3dsMode) {
        ImVec2 padC(marginX + baseR * 1.55f, bottomY - baseR * 3.3f);
        float padOuterR = baseR * 1.45f;
        ImGui::SetCursorScreenPos(ImVec2(padC.x - padOuterR, padC.y - padOuterR));
        ImGui::InvisibleButton("##CirclePad3DS", ImVec2(padOuterR * 2.0f, padOuterR * 2.0f));
        ImVec2 knob = padC;
        if (ImGui::IsItemActive()) {
            ImVec2 mp = ImGui::GetIO().MousePos;
            float dx = mp.x - padC.x, dy = mp.y - padC.y, dist = std::sqrt(dx*dx + dy*dy), maxD = padOuterR * 0.55f;
            if (dist > maxD && dist > 0.001f) { dx = (dx/dist)*maxD; dy = (dy/dist)*maxD; }
            knob = ImVec2(padC.x + dx, padC.y + dy);
            lastInput = "CirclePad 3DS";
        }
        dl->AddCircleFilled(padC, padOuterR, IM_COL32(16, 18, 24, a - 20), 36);
        dl->AddCircle(padC, padOuterR, borderCol, 36, 2.2f);
        dl->AddCircleFilled(knob, baseR * 0.78f, ImGui::IsItemActive() ? activeCol : fillCol, 32);
    }
    float step = baseR * 1.55f;
    ImVec2 dpadC(marginX + step, bottomY);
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
    SDL_GL_SetAttribute(SDL_GL_CONTEXT_MINOR_VERSION, 0);
    SDL_GL_SetAttribute(SDL_GL_DOUBLEBUFFER, 1);

    SDL_Window* win = SDL_CreateWindow("PrettaDS", SDL_WINDOWPOS_CENTERED, SDL_WINDOWPOS_CENTERED, 1280, 720, SDL_WINDOW_OPENGL | SDL_WINDOW_FULLSCREEN);
    if (!win) return 1;
    SDL_GLContext glCtx = SDL_GL_CreateContext(win);
    SDL_GL_MakeCurrent(win, glCtx);
    SDL_GL_SetSwapInterval(1);

    GLuint prettaLogoTex = CreatePrettaLogoTexture();
    IMGUI_CHECKVERSION();
    ImGui::CreateContext();
    ImGuiIO& io = ImGui::GetIO();

    ImGuiStyle& st = ImGui::GetStyle();
    st.WindowRounding = 16.0f; st.ChildRounding = 12.0f; st.FrameRounding = 10.0f;
    st.ItemSpacing = ImVec2(12, 12); st.FramePadding = ImVec2(14, 10); st.WindowBorderSize = 1.5f;
    ImVec4* c = st.Colors;
    c[ImGuiCol_WindowBg] = ImVec4(0.05f, 0.06f, 0.09f, 0.98f);
    c[ImGuiCol_ChildBg] = ImVec4(0.09f, 0.11f, 0.16f, 0.94f);
    c[ImGuiCol_Border] = ImVec4(0.92f, 0.60f, 0.24f, 0.70f);
    c[ImGuiCol_Button] = ImVec4(0.14f, 0.17f, 0.25f, 1.00f);
    c[ImGuiCol_ButtonHovered] = ImVec4(0.95f, 0.55f, 0.70f, 0.92f);
    c[ImGuiCol_ButtonActive] = ImVec4(0.92f, 0.60f, 0.24f, 1.00f);

    ImGui_ImplSDL2_InitForOpenGL(win, glCtx);
    ImGui_ImplOpenGL3_Init("#version 300 es");

    bool running = true, playScreenActive = false, showTouchControls = true;
    int tab = 0, touchTheme = 0, consoleFilterIdx = 0;
    float touchScale = 1.0f, touchAlpha = 0.78f;
    char customScanPath[256] = "/sdcard/Download";
    char driveUrlBuf[256] = "";
    char driveFileNameBuf[64] = "juego_drive.nds";

    std::string lastBtn = "Ninguno", selectedRom = "", selectedName = "Ninguna ROM cargada";
    std::vector<FoundRom> roms = DeepScanDeviceStorage();
    std::string status = "Bienvenido a PrettaDS | Juegos: " + std::to_string(roms.size());

    while (running) {
        SDL_Event ev;
        while (SDL_PollEvent(&ev)) {
            ImGui_ImplSDL2_ProcessEvent(&ev);
            if (ev.type == SDL_QUIT) running = false;
        }
        int w = 1280, h = 720;
        SDL_GetWindowSize(win, &w, &h);
        io.FontGlobalScale = std::clamp((float)std::min(w, h) / 430.0f, 1.35f, 2.4f);

        ImGui_ImplOpenGL3_NewFrame();
        ImGui_ImplSDL2_NewFrame();
        ImGui::NewFrame();

        if (playScreenActive) {
            ImDrawList* bg = ImGui::GetBackgroundDrawList();
            float scrW = (float)h * 0.62f, scrH = (float)h * 0.44f, cx = (float)w * 0.5f;
            bg->AddRectFilled(ImVec2(cx - scrW * 0.5f, 20.0f), ImVec2(cx + scrW * 0.5f, 20.0f + scrH), IM_COL32(14, 18, 26, 255), 14.0f);
            bg->AddRect(ImVec2(cx - scrW * 0.5f, 20.0f), ImVec2(cx + scrW * 0.5f, 20.0f + scrH), IM_COL32(235, 155, 60, 220), 14.0f, 0, 3.0f);
            bg->AddRectFilled(ImVec2(cx - scrW * 0.45f, 34.0f + scrH), ImVec2(cx + scrW * 0.45f, (float)h - 20.0f), IM_COL32(18, 22, 32, 255), 14.0f);
            bg->AddRect(ImVec2(cx - scrW * 0.45f, 34.0f + scrH), ImVec2(cx + scrW * 0.45f, (float)h - 20.0f), IM_COL32(242, 139, 178, 220), 14.0f, 0, 3.0f);

            ImGui::SetNextWindowPos(ImVec2(cx - 160.0f, 28.0f), ImGuiCond_Always);
            ImGui::SetNextWindowSize(ImVec2(320.0f, 102.0f), ImGuiCond_Always);
            ImGui::Begin("##PlayHUD", nullptr, ImGuiWindowFlags_NoTitleBar | ImGuiWindowFlags_NoResize | ImGuiWindowFlags_NoMove);
            ImGui::TextColored(ImVec4(0.95f, 0.62f, 0.26f, 1.0f), "%s", selectedName.c_str());
            ImGui::Text("Input: %s", lastBtn.c_str());
            if (ImGui::Button("Volver a Biblioteca", ImVec2(-1, 36.0f))) playScreenActive = false;
            ImGui::End();

            if (showTouchControls) {
                bool is3ds = (selectedRom.find(".3ds") != std::string::npos || selectedRom.find(".cci") != std::string::npos);
                DrawPrettaCitraMelonOverlay(w, h, touchScale, touchAlpha, touchTheme, is3ds, lastBtn);
            }
        } else {
            ImGui::SetNextWindowPos(ImVec2(14, 14), ImGuiCond_Always);
            ImGui::SetNextWindowSize(ImVec2((float)w - 28.0f, (float)h - 28.0f), ImGuiCond_Always);
            ImGui::Begin("##MainConsoleUI", nullptr, ImGuiWindowFlags_NoTitleBar | ImGuiWindowFlags_NoResize | ImGuiWindowFlags_NoMove);

            ImGui::BeginChild("##TopHeaderCard", ImVec2(-1, 78.0f), true);
            ImGui::Image((ImTextureID)(intptr_t)prettaLogoTex, ImVec2(54.0f, 54.0f));
            ImGui::SameLine();
            ImGui::BeginGroup();
            ImGui::TextColored(ImVec4(0.95f, 0.62f, 0.26f, 1.0f), "PrettaDS — Multi-Console Suite");
            ImGui::TextColored(ImVec4(0.95f, 0.55f, 0.70f, 1.0f), "Owner: Tazendo64  |  %s", status.c_str());
            ImGui::EndGroup();
            ImGui::EndChild();

            float availW = ImGui::GetContentRegionAvail().x;
            float tabW = (availW - 36.0f) / 4.0f;
            const char* tabs[4] = { "Biblioteca", "Almacenamiento & Drive", "Red & Comunidades", "Controles" };
            for (int i = 0; i < 4; ++i) {
                if (i > 0) ImGui::SameLine();
                if (tab == i) ImGui::PushStyleColor(ImGuiCol_Button, ImVec4(0.92f, 0.60f, 0.24f, 1.0f));
                if (ImGui::Button(tabs[i], ImVec2(tabW, 54.0f))) tab = i;
                if (tab == i) ImGui::PopStyleColor();
            }

            if (tab == 0) {
                const char* cFilters[5] = { "Todas", "GBA", "NDS", "DSi", "3DS" };
                const char* exts[5] = { "", ".gba", ".nds", ".dsi", ".3ds" };
                float fBtnW = (availW - 60.0f) / 6.0f;
                for (int f = 0; f < 5; ++f) {
                    if (f > 0) ImGui::SameLine();
                    if (consoleFilterIdx == f) ImGui::PushStyleColor(ImGuiCol_Button, ImVec4(0.95f, 0.55f, 0.70f, 0.90f));
                    if (ImGui::Button(cFilters[f], ImVec2(fBtnW, 46.0f))) { consoleFilterIdx = f; roms = DeepScanDeviceStorage(customScanPath, exts[f]); }
                    if (consoleFilterIdx == f) ImGui::PopStyleColor();
                }
                ImGui::SameLine();
                ImGui::PushStyleColor(ImGuiCol_Button, ImVec4(0.20f, 0.65f, 0.95f, 0.95f));
                if (ImGui::Button("Vista Tactil", ImVec2(fBtnW, 46.0f))) playScreenActive = true;
                ImGui::PopStyleColor();

                ImGui::BeginChild("##GameCardsGrid", ImVec2(-1, -1), true);
                if (roms.empty()) {
                    ImGui::TextWrapped("No hay juegos visibles aun. Ve a 'Almacenamiento & Drive' para escanear tu dispositivo o descargar desde Google Drive.");
                } else {
                    int cols = (w > 800) ? 2 : 1;
                    float cardW = (ImGui::GetContentRegionAvail().x - (cols - 1) * 12.0f) / (float)cols;
                    for (size_t idx = 0; idx < roms.size(); ++idx) {
                        if (cols > 1 && (idx % cols) != 0) ImGui::SameLine();
                        const auto& r = roms[idx];
                        ImVec4 acc = (r.consoleType == 3) ? ImVec4(0.95f, 0.45f, 0.16f, 0.95f) : (r.consoleType == 0 ? ImVec4(0.45f, 0.35f, 0.88f, 0.95f) : ImVec4(0.18f, 0.65f, 0.95f, 0.95f));
                        ImGui::PushID((int)idx);
                        ImGui::PushStyleColor(ImGuiCol_Button, ImVec4(0.13f, 0.16f, 0.23f, 1.0f));
                        ImGui::PushStyleColor(ImGuiCol_Border, acc);
                        char lbl[256];
                        std::snprintf(lbl, sizeof(lbl), "[%s]  %s  (%.1f MB)", r.consoleTag.c_str(), r.name.c_str(), r.sizeMB);
                        if (ImGui::Button(lbl, ImVec2(cardW, 64.0f))) { selectedRom = r.fullPath; selectedName = r.name; status = "Iniciando: " + r.name; playScreenActive = true; }
                        ImGui::PopStyleColor(2);
                        ImGui::PopID();
                    }
                }
                ImGui::EndChild();
            } else if (tab == 1) {
                ImGui::BeginChild("##StorageAndDrivePane", ImVec2(-1, -1), true);
                ImGui::TextColored(ImVec4(0.95f, 0.62f, 0.26f, 1.0f), "1. Analizador de Almacenamiento del Dispositivo");
                ImGui::InputText("Carpeta", customScanPath, 256);
                if (ImGui::Button("Analizar Almacenamiento Interno (Subcarpetas)", ImVec2(-1, 56.0f))) {
                    roms = DeepScanDeviceStorage(customScanPath);
                    status = roms.empty() ? "0 ROMs halladas (Activa permiso Archivos en Ajustes -> Apps -> PrettaDS)" : ("Analisis OK: " + std::to_string(roms.size()) + " juego(s)");
                    if (!roms.empty()) tab = 0;
                }
                ImGui::Separator();
                ImGui::TextColored(ImVec4(0.95f, 0.55f, 0.70f, 1.0f), "2. Importar Directo desde Google Drive");
                ImGui::InputText("Enlace Drive", driveUrlBuf, 256);
                ImGui::InputText("Nombre Archivo", driveFileNameBuf, 64);
                if (ImGui::Button("Descargar ROM desde Google Drive", ImVec2(-1, 56.0f))) {
                    std::string fid = ExtractGoogleDriveId(driveUrlBuf);
                    if (fid.empty()) status = "Pega un enlace valido de Google Drive (/file/d/ID/view)";
                    else {
                        fs::create_directories("/sdcard/Download/PrettaDS");
                        std::string outP = std::string("/sdcard/Download/PrettaDS/") + driveFileNameBuf;
                        std::string cmd = "curl -sL 'https://usercontent.google." + std::string("com/download?id=") + fid + "&export=download&confirm=t' -o '" + outP + "'";
                        if (std::system(cmd.c_str()) == 0 && fs::exists(outP) && fs::file_size(outP) > 1024) {

roms = DeepScanDeviceStorage(customScanPath); status = "Descargado OK: " + std::string(driveFileNameBuf); tab = 0;
} else status = "Verifica que el enlace de Drive sea publico";
}
}
ImGui::EndChild();
} else if (tab == 2) {
ImGui::BeginChild("##NetPane", ImVec2(-1, -1), true);
if (ImGui::Button("Iniciar Host Universal AP (UDP 55435/55436)", ImVec2(-1, 56.0f))) {
int s = socket(AF_INET, SOCK_DGRAM, 0);
if (s >= 0) {
int bc = 1; setsockopt(s, SOL_SOCKET, SO_BROADCAST, &bc, sizeof(bc));
sockaddr_in dst{}; dst.sin_family = AF_INET; dst.sin_port = htons(55436); inet_pton(AF_INET, "255.255.255.255", &dst.sin_addr);
sendto(s, "PRETTADS_AP_HOST_ONLINE", 23, 0, (sockaddr*)&dst, sizeof(dst)); close(s);
}
status = "Host Universal AP activo en red Wi-Fi / Hotspot";
}
if (ImGui::Button("DS / DSi: Comunidad Wiimmfi (95.217.77.181)", ImVec2(-1, 52.0f))) status = "DNS Wiimmfi activo";
if (ImGui::Button("DS / DSi: Comunidad Kaeru WFC (178.62.43.212)", ImVec2(-1, 52.0f))) status = "DNS Kaeru activo";
if (ImGui::Button("DSi: Comunidad Sudomemo (104.248.0.110)", ImVec2(-1, 52.0f))) status = "DNS Sudomemo activo";
if (ImGui::Button("3DS: Comunidad Pretendo & NetPass", ImVec2(-1, 52.0f))) status = "Red Pretendo 3DS activa";
ImGui::EndChild();
} else {
ImGui::BeginChild("##ControlsPane", ImVec2(-1, -1), true);
ImGui::Checkbox("Mostrar Controles Tactiles", &showTouchControls);
const char* themeNames[3] = { "Pretta Edition (Negro + Ambar + Rosa)", "Citra 3DS (Naranja + CirclePad)", "melonDS (Azul Cian + D-Pad)" };
ImGui::Combo("Tema Controles", &touchTheme, themeNames, 3);
ImGui::SliderFloat("Tamano Botones", &touchScale, 0.7f, 1.4f, "%.2fx");
ImGui::SliderFloat("Opacidad Botones", &touchAlpha, 0.25f, 1.0f, "%.0f%%");
if (ImGui::Button("Probar Controles en Pantalla", ImVec2(-1, 56.0f))) playScreenActive = true;
ImGui::EndChild();
}
ImGui::End();
}
ImGui::Render();
glViewport(0, 0, w, h); glClearColor(0.05f, 0.06f, 0.09f, 1.0f); glClear(GL_COLOR_BUFFER_BIT);
ImGui_ImplOpenGL3_RenderDrawData(ImGui::GetDrawData());
SDL_GL_SwapWindow(win);
}
ImGui_ImplOpenGL3_Shutdown(); ImGui_ImplSDL2_Shutdown(); ImGui::DestroyContext();
SDL_GL_DeleteContext(glCtx); SDL_DestroyWindow(win); SDL_Quit();
return 0;
}
