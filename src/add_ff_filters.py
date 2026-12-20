with open("src/main.cpp", "r") as f:
    code = f.read()

# 1. Añadir variables de velocidad (1x, 2x, 4x) y filtro gráfico (0=Pixelado, 1=Suavizado, 2=Scanlines)
if "fastForward" not in code:
    code = code.replace(
        "int saveSlot = 1, autoSaveTimer = 0;",
        "int saveSlot = 1, autoSaveTimer = 0, fastForward = 1, filterMode = 0;"
    )

# 2. Ejecutar retro_run() tantas veces por frame como indique fastForward (1x, 2x, 4x)
old_run = """        if (s.core.gameRunning && s.core.retro_run) {
            s.core.retro_run();
            if (++s.autoSaveTimer >= 600) { s.core.SaveSRAM(); s.autoSaveTimer = 0; }
        }"""

new_run = """        if (s.core.gameRunning && s.core.retro_run) {
            for (int ff = 0; ff < s.fastForward; ++ff) {
                s.core.retro_run();
                if (++s.autoSaveTimer >= 600) { s.core.SaveSRAM(); s.autoSaveTimer = 0; }
            }
        }"""
code = code.replace(old_run, new_run)

# 3. Añadir botones de Velocidad y Filtro en la barra superior de menú
old_menu = """            if (ImGui::MenuItem(s.showTouch ? "Botones: ON" : "Botones: OFF")) s.showTouch = !s.showTouch;"""
new_menu = """            char ffLabel[16]; std::snprintf(ffLabel, sizeof(ffLabel), "Vel: %dx", s.fastForward);
            if (ImGui::MenuItem(ffLabel)) s.fastForward = (s.fastForward == 1) ? 2 : (s.fastForward == 2 ? 4 : 1);
            const char* fltNames[] = { "Filtro: Nitido", "Filtro: Suave", "Filtro: Scanlines" };
            if (ImGui::MenuItem(fltNames[s.filterMode])) s.filterMode = (s.filterMode + 1) % 3;
            if (ImGui::MenuItem(s.showTouch ? "Botones: ON" : "Botones: OFF")) s.showTouch = !s.showTouch;"""
code = code.replace(old_menu, new_menu)

# 4. Aplicar filtro de textura OpenGL (GL_NEAREST vs GL_LINEAR) y efecto Scanlines CRT/LCD
old_draw = """void DrawQuad(GLuint tex, float x, float y, float w, float h, float u0, float v0, float u1, float v1) {
    glEnable(GL_TEXTURE_2D); glBindTexture(GL_TEXTURE_2D, tex); glColor3f(1,1,1);"""

new_draw = """int g_filterMode = 0;
void DrawQuad(GLuint tex, float x, float y, float w, float h, float u0, float v0, float u1, float v1) {
    glEnable(GL_TEXTURE_2D); glBindTexture(GL_TEXTURE_2D, tex);
    GLint fType = (g_filterMode == 1) ? GL_LINEAR : GL_NEAREST;
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, fType);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, fType);
    glColor3f(1,1,1);"""
code = code.replace(old_draw, new_draw)

old_end_quad = """    glEnd(); glDisable(GL_TEXTURE_2D);
}"""

new_end_quad = """    glEnd(); glDisable(GL_TEXTURE_2D);
    if (g_filterMode == 2) {
        glEnable(GL_BLEND); glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glColor4f(0.0f, 0.0f, 0.0f, 0.28f);
        glBegin(GL_LINES);
        for (float sy = y; sy < y + h; sy += 3.0f) { glVertex2f(x, sy); glVertex2f(x + w, sy); }
        glEnd();
        glDisable(GL_BLEND);
    }
}"""
code = code.replace(old_end_quad, new_end_quad)
code = code.replace("if (s.core.gameRunning && LibretroCore::videoTex)", "g_filterMode = s.filterMode;\n        if (s.core.gameRunning && LibretroCore::videoTex)")

with open("src/main.cpp", "w") as f:
    f.write(code)
print("Fast Forward y Filtros agregados OK")
