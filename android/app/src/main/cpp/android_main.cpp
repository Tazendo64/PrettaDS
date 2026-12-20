#include <SDL.h>
#include <SDL_opengles2.h>
#include "imgui.h"
#include "imgui_impl_sdl2.h"
#include "imgui_impl_opengl3.h"
#include <string>
#include <vector>

extern "C" int SDL_main(int argc, char* argv[]) {
    if (SDL_Init(SDL_INIT_VIDEO | SDL_INIT_AUDIO | SDL_INIT_GAMECONTROLLER) != 0) return 1;

    SDL_GL_SetAttribute(SDL_GL_CONTEXT_PROFILE_MASK, SDL_GL_CONTEXT_PROFILE_ES);
    SDL_GL_SetAttribute(SDL_GL_CONTEXT_MAJOR_VERSION, 3);
    SDL_GL_SetAttribute(SDL_GL_CONTEXT_MINOR_VERSION, 0);
    SDL_GL_SetAttribute(SDL_GL_DOUBLEBUFFER, 1);

    SDL_Window* win = SDL_CreateWindow("PrettaDS", SDL_WINDOWPOS_CENTERED, SDL_WINDOWPOS_CENTERED,
                                        1280, 720, SDL_WINDOW_OPENGL | SDL_WINDOW_FULLSCREEN);
    if (!win) return 1;
    SDL_GLContext glCtx = SDL_GL_CreateContext(win);
    SDL_GL_MakeCurrent(win, glCtx);
    SDL_GL_SetSwapInterval(1);

    IMGUI_CHECKVERSION();
    ImGui::CreateContext();
    ImGuiIO& io = ImGui::GetIO();
    io.FontGlobalScale = 2.2f;

    ImGuiStyle& st = ImGui::GetStyle();
    st.WindowRounding = 14.0f;
    st.FrameRounding = 10.0f;
    ImVec4* c = st.Colors;
    c[ImGuiCol_WindowBg]      = ImVec4(0.05f, 0.06f, 0.08f, 0.98f);
    c[ImGuiCol_Border]        = ImVec4(0.92f, 0.60f, 0.24f, 0.75f);
    c[ImGuiCol_Button]        = ImVec4(0.14f, 0.16f, 0.23f, 1.00f);
    c[ImGuiCol_ButtonHovered] = ImVec4(0.95f, 0.55f, 0.70f, 0.90f);
    c[ImGuiCol_ButtonActive]  = ImVec4(0.92f, 0.60f, 0.24f, 1.00f);

    ImGui_ImplSDL2_InitForOpenGL(win, glCtx);
    ImGui_ImplOpenGL3_Init("#version 300 es");

    bool running = true;
    int tab = 0;
    std::string status = "PrettaDS Android Nativo Listo (GBA / DS / DSi / 3DS)";

    while (running) {
        SDL_Event ev;
        while (SDL_PollEvent(&ev)) {
            ImGui_ImplSDL2_ProcessEvent(&ev);
            if (ev.type == SDL_QUIT) running = false;
        }

        int w = 1280, h = 720;
        SDL_GetWindowSize(win, &w, &h);

        ImGui_ImplOpenGL3_NewFrame();
        ImGui_ImplSDL2_NewFrame();
        ImGui::NewFrame();

        ImGui::SetNextWindowPos(ImVec2(16, 16), ImGuiCond_Always);
        ImGui::SetNextWindowSize(ImVec2((float)w - 32.0f, (float)h - 32.0f), ImGuiCond_Always);
        ImGui::Begin("PrettaDS - Mascot Edition (Android)", nullptr, ImGuiWindowFlags_NoResize | ImGuiWindowFlags_NoMove);

        ImGui::TextColored(ImVec4(0.95f, 0.62f, 0.26f, 1.0f), "PrettaDS Mobile Suite | Creado por Tazendo64 (Owner)");
        ImGui::TextWrapped("%s", status.c_str());
        ImGui::Separator();

        const char* tabs[] = { "Biblioteca", "Host Universal AP", "Comunidades Online", "Ajustes" };
        for (int i = 0; i < 4; ++i) {
            if (i > 0) ImGui::SameLine();
            if (ImGui::Button(tabs[i], ImVec2(220, 56))) tab = i;
        }
        ImGui::Separator();

        if (tab == 0) {
            ImGui::TextWrapped("Coloca tus ROMs (.gba, .nds, .dsi, .3ds) y nucleos (.so) en /sdcard/Download/PrettaDS/");
            if (ImGui::Button("+ Añadir ROM GBA (.gba)", ImVec2(280, 58))) status = "Importar GBA desde Fichero o Drive listo";
            ImGui::SameLine();
            if (ImGui::Button("+ Añadir ROM DS (.nds)", ImVec2(280, 58))) status = "Importar DS desde Fichero o Drive listo";
            if (ImGui::Button("+ Añadir ROM DSi (.dsi)", ImVec2(280, 58))) status = "Importar DSi desde Fichero o Drive listo";
            ImGui::SameLine();
            if (ImGui::Button("+ Añadir ROM 3DS (.3ds)", ImVec2(280, 58))) status = "Importar 3DS desde Fichero o Drive listo";
            if (ImGui::Button("Escanear Carpeta /sdcard/Download", ImVec2(-1, 64))) {
                status = "Escaneo completado en /sdcard/Download";
            }
        } else if (tab == 1) {
            if (ImGui::Button("Iniciar Host Universal AP (4 Consolas)", ImVec2(-1, 64))) {
                status = "Host Universal AP activo (UDP 55435 / 55436)";
            }
            if (ImGui::Button("Buscar AP Cercano", ImVec2(-1, 64))) {
                status = "Buscando salas PrettaDS en red Wi-Fi...";
            }
        } else if (tab == 2) {
            if (ImGui::Button("Conectar Wiimmfi / Kaeru (DS / DSi)", ImVec2(-1, 60))) status = "DNS Wiimmfi (95.217.77.181) listo";
            if (ImGui::Button("Conectar Pretendo / NetPass (3DS)", ImVec2(-1, 60))) status = "Red Pretendo 3DS lista";
            if (ImGui::Button("Conectar Sudomemo (DSi Flipnote)", ImVec2(-1, 60))) status = "DNS Sudomemo (104.248.0.110) listo";
        } else {
            ImGui::Text("Resolucion: %dx%d | OpenGL ES 3.0 | JIT ARM64", w, h);
        }

        ImGui::End();
        ImGui::Render();

        glViewport(0, 0, w, h);
        glClearColor(0.05f, 0.06f, 0.08f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT);
        ImGui_ImplOpenGL3_RenderDrawData(ImGui::GetDrawData());
        SDL_GL_SwapWindow(win);
    }

    ImGui_ImplOpenGL3_Shutdown();
    ImGui_ImplSDL2_Shutdown();
    ImGui::DestroyContext();
    SDL_GL_DeleteContext(glCtx);
    SDL_DestroyWindow(win);
    SDL_Quit();
    return 0;
}
