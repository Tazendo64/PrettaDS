with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "visual_shaders.hpp" not in m:
    m = m.replace('#include "console_services.hpp"', '#include "console_services.hpp"\n#include "visual_shaders.hpp"')
    m = m.replace('ConsoleServices srv;', 'ConsoleServices srv;\n    VisualEngine vis;')

    # 1. Reemplazar DrawQuad para aplicar Shaders OpenGL (Brillo, LCD Matrix, CRT, Suave/Nitido)
    old_dq = '''void DrawQuad(GLuint tex, float x, float y, float w, float h, float u0, float v0, float u1, float v1) {'''
    new_dq = '''VisualEngine* g_visPtr = nullptr;
void DrawQuad(GLuint tex, float x, float y, float w, float h, float u0, float v0, float u1, float v1) {'''
    m = m.replace(old_dq, new_dq)

    m = m.replace(
        'GLint fType = (g_filterMode == 1) ? GL_LINEAR : GL_NEAREST;',
        'int sh = g_visPtr ? g_visPtr->shaderIdx : g_filterMode;\n'
        '    GLint fType = (sh == 1 || sh == 4) ? GL_LINEAR : GL_NEAREST;'
    )
    m = m.replace(
        'glColor3f(1,1,1);',
        'float br = g_visPtr ? g_visPtr->brightness : 1.0f;\n    glColor3f(br, br, br);'
    )
    m = m.replace(
        'if (g_filterMode == 2) {',
        'if (g_visPtr) g_visPtr->ApplyPostShader(x, y, w, h);\n    if (false && g_filterMode == 2) {'
    )

    # 2. Dibujar Wallpaper de fondo y Carcasas / Bezels de consola alrededor de las pantallas
    old_render_bg = 'glClear(GL_COLOR_BUFFER_BIT);\n        glMatrixMode(GL_PROJECTION);'
    new_render_bg = f'''glClear(GL_COLOR_BUFFER_BIT);
        glMatrixMode(GL_PROJECTION); glLoadIdentity(); glOrtho(0, w, 0, h, -1, 1);
        glMatrixMode(GL_MODELVIEW); glLoadIdentity();
        g_visPtr = &{var_name}.vis;
        {var_name}.vis.RenderWallpaper(w, h);
        if (false) {{'''
    m = m.replace(old_render_bg, new_render_bg)
    m = m.replace('glMatrixMode(GL_MODELVIEW); glLoadIdentity();\n        int ah = h - 28;', '}\n        int ah = h - 28;')

    # Añadir marcos de consola (Bezel) antes de dibujar las pantallas
    m = m.replace(
        'DrawQuad(LibretroCore::videoTex, w*0.15f, ah*0.08f, w*0.70f, ah*0.84f, 0, 0, 1, s.currentConsole == ConsoleType::GBA ? 1.0f : 0.5f);',
        '{ int ct = (int)s.currentConsole; s.vis.RenderConsoleBezel(ct, w*0.15f, ah*0.08f, w*0.70f, ah*0.84f, false); }\n'
        '                DrawQuad(LibretroCore::videoTex, w*0.15f, ah*0.08f, w*0.70f, ah*0.84f, 0, 0, 1, s.currentConsole == ConsoleType::GBA ? 1.0f : 0.5f);'
    )
    m = m.replace(
        'DrawQuad(LibretroCore::videoTex, w*0.25f, ah*0.52f, w*0.50f, ah*0.44f, 0, 0, 1, 0.5f);',
        '{ int ct = (int)s.currentConsole; s.vis.RenderConsoleBezel(ct, w*0.25f, ah*0.52f, w*0.50f, ah*0.44f, false);\n'
        '                  s.vis.RenderConsoleBezel(ct, w*0.28f, ah*0.04f, w*0.44f, ah*0.44f, true); }\n'
        '                DrawQuad(LibretroCore::videoTex, w*0.25f, ah*0.52f, w*0.50f, ah*0.44f, 0, 0, 1, 0.5f);'
    )
    if var_name == "state":
        m = m.replace("s.currentConsole", "state.currentConsole").replace("s.vis.", "state.vis.")

    # 3. Agregar pestaña de Renders, Shaders y Wallpapers en el Panel MultiEmu
    target_tab = 'if (ImGui::CollapsingHeader("Estilo de Botones Tactiles")) {'
    vis_tab = f"""if (ImGui::CollapsingHeader("Renders, Shaders y Wallpapers (GBA / DS / DSi / 3DS)")) {{
                const char* shaders[] = {{ "Pixel Puro (Nitido)", "Suavizado Bilineal", "Matriz LCD Portatil (GBA/DS)", "CRT Scanlines Retro", "Realce HD / Contraste" }};
                ImGui::Combo("Shader OpenGL", &{var_name}.vis.shaderIdx, shaders, 5);
                ImGui::SliderFloat("Brillo Pantalla", &{var_name}.vis.brightness, 0.60f, 1.40f, "%.2fx");
                ImGui::Checkbox("Mostrar Carcasa / Render de Consola", &{var_name}.vis.showBezel);
                const char* wps[] = {{ "Fondo Oscuro Puro", "Galaxia 3DS (Comunidad)", "Indigo Clasico GBA", "Aqua DSi / StreetPass" }};
                ImGui::Combo("Wallpaper", &{var_name}.vis.wallpaperIdx, wps, 4);
            }}
            """ + target_tab
    m = m.replace(target_tab, vis_tab)

    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Renders, Shaders OpenGL y Wallpapers integrados OK")
