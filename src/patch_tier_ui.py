with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "hardware_tier.hpp" not in m:
    m = m.replace('#include "media_profiles.hpp"', '#include "media_profiles.hpp"\n#include "hardware_tier.hpp"')
    m = m.replace('MediaAndProfiles mp;', 'MediaAndProfiles mp;\n    PerformanceTierManager tier;')

    # Detectar RAM y CPU al arrancar y aplicar perfil optimo automatico
    old_init = f'RefreshRoms({var_name});'
    new_init = f'''RefreshRoms({var_name});
    {var_name}.tier.DetectHardware();
    {var_name}.tier.ApplyTierProfile({var_name}.targetFps, {var_name}.hw.internalScale, {var_name}.vis.shaderIdx,
        {var_name}.mp.customTexturesEnabled, {var_name}.hw.rewindEnabled, {var_name}.hw.maxRewindFrames,
        {var_name}.vis.showBezel, {var_name}.jitOn);
    LibretroCore::hdScaleFactor = {var_name}.hw.internalScale;'''
    m = m.replace(old_init, new_init)

    # Limitar memoria de Rewind dinamicamente si se cambia de gama en caliente
    old_rw = f"if ({var_name}.hw.rewindBuffer.size() > {var_name}.hw.maxRewindFrames)"
    new_rw = f"while ({var_name}.hw.rewindBuffer.size() > {var_name}.hw.maxRewindFrames)"
    m = m.replace(old_rw, new_rw)

    # Selector de Gama en la barra superior y dentro del panel principal
    old_ui_btn = f'const char* devNames[] = {{ "UI: Auto", "UI: Celular", "UI: Tablet", "UI: PC", "UI: TV" }};'
    tier_bar = f'''const char* tierNames[] = {{ "Gama: Auto", "Gama: Baja", "Gama: Media", "Gama: Alta" }};
            if (ImGui::MenuItem(tierNames[{var_name}.tier.tierMode])) {{
                {var_name}.tier.tierMode = ({var_name}.tier.tierMode + 1) % 4;
                {var_name}.tier.ApplyTierProfile({var_name}.targetFps, {var_name}.hw.internalScale, {var_name}.vis.shaderIdx,
                    {var_name}.mp.customTexturesEnabled, {var_name}.hw.rewindEnabled, {var_name}.hw.maxRewindFrames,
                    {var_name}.vis.showBezel, {var_name}.jitOn);
                LibretroCore::hdScaleFactor = {var_name}.hw.internalScale;
                LibretroCore::jitEnabled = {var_name}.jitOn;
            }}
            ''' + old_ui_btn
    m = m.replace(old_ui_btn, tier_bar)

    # Mostrar informacion de hardware detectado en el panel principal
    old_status = f'ImGui::TextWrapped("%s", {var_name}.statusMsg.c_str());'
    new_status = f'''ImGui::TextWrapped("%s", {var_name}.statusMsg.c_str());
            ImGui::TextColored({{0.45f, 0.95f, 0.65f, 1.0f}}, "%s (%d Nucleos)", {var_name}.tier.tierStatus.c_str(), {var_name}.tier.detectedCores);'''
    m = m.replace(old_status, new_status)

    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Motor de compatibilidad Gama Baja / Media / Alta integrado OK")
