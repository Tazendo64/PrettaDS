with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "pretta_mascot.hpp" not in m:
    m = m.replace('#include "modern_theme.hpp"', '#include "modern_theme.hpp"\n#include "pretta_mascot.hpp"')
    m = m.replace("ApplyPrettaModernTheme();", "ApplyPrettaModernTheme();\n    ApplyPrettaMascotColors();")

    # Dibujar el emblema vectorial de Pretta junto al encabezado del Panel PrettaDS
    old_panel = 'ImGui::Begin("Panel PrettaDS",'
    new_panel = '''ImGui::Begin("Panel PrettaDS",'''
    m = m.replace(old_panel, new_panel)

    old_st = f'ImGui::TextWrapped("%s", {var_name}.statusMsg.c_str());'
    new_st = f'''{{
                ImVec2 pPos = ImGui::GetCursorScreenPos();
                DrawPrettaMascotBadge(ImGui::GetWindowDrawList(), ImVec2(pPos.x + 24.0f, pPos.y + 24.0f), 1.05f);
                ImGui::SetCursorPosX(ImGui::GetCursorPosX() + 56.0f);
                ImGui::TextColored(ImVec4(0.95f, 0.62f, 0.26f, 1.0f), "PrettaDS Mascot Edition");
                ImGui::SetCursorPosX(ImGui::GetCursorPosX() + 56.0f);
                ImGui::TextWrapped("%s", {var_name}.statusMsg.c_str());
            }}'''
    m = m.replace(old_st, new_st, 1)

    # Hacer que los botones tactiles por defecto usen los colores de Pretta (negro azabache + borde ambar + rosa pastel)
    m = m.replace(
        "ImU32 baseCol = IM_COL32(30, 36, 48, alpha);\n    ImU32 actCol  = IM_COL32(242, 122, 40, 215); // Naranja Citra al pulsar",
        "ImU32 baseCol = IM_COL32(18, 20, 26, alpha + 30);\n    ImU32 actCol  = IM_COL32(242, 139, 178, 225); // Rosa pastel + Ambar Pretta"
    )

    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Identidad visual inspirada en Pretta integrada OK")
