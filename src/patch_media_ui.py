with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "media_profiles.hpp" not in m:
    m = m.replace('#include "retro_achievements.hpp"', '#include "retro_achievements.hpp"\n#include "media_profiles.hpp"')
    m = m.replace('RetroAchievementsManager ra;', 'RetroAchievementsManager ra;\n    MediaAndProfiles mp;')
    m = m.replace('RefreshRoms(state);', 'RefreshRoms(state);\n    state.mp.ScanTexturePacks(state.homeDir + "/PrettaDS");')

    # Sincronizar controles de audio y texturas en cada frame
    m = m.replace(
        f"LibretroCore::micBlowActive = {var_name}.hw.micBlowing;",
        f"LibretroCore::micBlowActive = {var_name}.hw.micBlowing;\n"
        f"        LibretroCore::g_masterVol = {var_name}.mp.masterVolume;\n"
        f"        LibretroCore::audioMute = {var_name}.mp.audioMuted;\n"
        f"        LibretroCore::audioBassBoost = {var_name}.mp.bassBoost;\n"
        f"        LibretroCore::customTexturesOn = {var_name}.mp.customTexturesEnabled;"
    )

    # Cargar perfil individual por juego automaticamente al seleccionar una ROM
    old_sel = f'if (ImGui::Selectable(r.c_str(), {var_name}.selectedRom == r)) {{ {var_name}.selectedRom = r; AutoDetect({var_name}, r); }}'
    new_sel = f'''if (ImGui::Selectable(r.c_str(), {var_name}.selectedRom == r)) {{
                    {var_name}.selectedRom = r;
                    AutoDetect({var_name}, r);
                    int lay = (int){var_name}.layout;
                    if ({var_name}.mp.LoadGameProfile({var_name}.homeDir + "/PrettaDS", r,
                        {var_name}.targetFps, {var_name}.vis.shaderIdx, {var_name}.hw.internalScale, lay, {var_name}.mp.masterVolume)) {{
                        {var_name}.layout = (LayoutMode)lay;
                        LibretroCore::hdScaleFactor = {var_name}.hw.internalScale;
                    }}
                }}'''
    m = m.replace(old_sel, new_sel)

    # Agregar pestaña de Texturas HD, Perfiles por Juego y Mezclador de Audio en el Panel PrettaDS
    target_tab = 'if (ImGui::CollapsingHeader("Renders, Shaders y Wallpapers (GBA / DS / DSi / 3DS)")) {'
    mp_panel = f"""if (ImGui::CollapsingHeader("Texturas HD, Perfiles por Juego y Audio")) {{
                if (ImGui::Checkbox("Activar Texturas HD Personalizadas", &{var_name}.mp.customTexturesEnabled)) {{
                    LibretroCore::customTexturesOn = {var_name}.mp.customTexturesEnabled;
                }}
                if (ImGui::Button("Escanear Texturas (~/PrettaDS/textures)", {{-1, 28}})) {{
                    {var_name}.mp.ScanTexturePacks({var_name}.homeDir + "/PrettaDS");
                }}
                ImGui::TextWrapped("%s", {var_name}.mp.texStatus.c_str());
                for (const auto& tp : {var_name}.mp.texturePacks) ImGui::BulletText("%s", tp.c_str());
                ImGui::Separator();
                ImGui::Text("Mezclador de Audio:");
                ImGui::SliderFloat("Volumen", &{var_name}.mp.masterVolume, 0.0f, 1.5f, "%.2fx");
                ImGui::Checkbox("Silenciar (Mute)", &{var_name}.mp.audioMuted);
                ImGui::SameLine();
                ImGui::Checkbox("Refuerzo Graves", &{var_name}.mp.bassBoost);
                ImGui::Separator();
                ImGui::Text("Perfil Individual de ROM:");
                if (ImGui::Button("Guardar Ajustes para esta ROM", {{-1, 30}})) {{
                    {var_name}.mp.SaveGameProfile({var_name}.homeDir + "/PrettaDS", {var_name}.selectedRom,
                        {var_name}.targetFps, {var_name}.vis.shaderIdx, {var_name}.hw.internalScale, (int){var_name}.layout, {var_name}.mp.masterVolume);
                }}
                ImGui::TextWrapped("%s", {var_name}.mp.profileStatus.c_str());
            }}
            """ + target_tab

    m = m.replace(target_tab, mp_panel)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Texturas HD, Perfiles por Juego y Mezclador de Audio integrados OK")
