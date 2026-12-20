with open("src/libretro_loader.hpp", "r") as f:
    c = f.read()

if "jitEnabled" not in c:
    c = c.replace(
        "static inline bool shutdownRevival = true;",
        "static inline bool shutdownRevival = true;\n"
        "    static inline bool jitEnabled = true;\n"
        "    static inline std::string macAddress = \"00:09:BF:4A:7C:12\";\n"
        "    static inline std::string userName = \"Jugador\";\n"
        "    static inline std::string userBio = \"Jugando en MultiEmu\";\n"
        "    static inline std::string sysLang = \"Spanish\";\n"
        "    static inline int favColor = 2, birthDay = 15, birthMonth = 6;"
    )

    old_var = 'if (k.find("friends") != std::string::npos || k.find("nimbus") != std::string::npos) { var->value = "pretendo"; return true; }'
    new_var = '''if (k.find("friends") != std::string::npos || k.find("nimbus") != std::string::npos) { var->value = "pretendo"; return true; }
            if (k.find("jit") != std::string::npos || k.find("dynarec") != std::string::npos) { var->value = jitEnabled ? "enabled" : "disabled"; return true; }
            if (k.find("mac") != std::string::npos) { var->value = macAddress.c_str(); return true; }
            if (k.find("username") != std::string::npos || k.find("nickname") != std::string::npos) { var->value = userName.c_str(); return true; }
            if (k.find("language") != std::string::npos) { var->value = sysLang.c_str(); return true; }'''

    c = c.replace(old_var, new_var)
    with open("src/libretro_loader.hpp", "w") as f:
        f.write(c)

with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "macBuf" not in m:
    m = m.replace(
        '#include <algorithm>',
        '#include <algorithm>\n#include <random>'
    )

    m = m.replace(
        "bool crossDs3ds = true, dualSlotMp = true, revivalOn = true;",
        'bool crossDs3ds = true, dualSlotMp = true, revivalOn = true, jitOn = true;\n'
        '    char macBuf[32] = "00:09:BF:4A:7C:12";\n'
        '    char userNameBuf[24] = "Jugador";\n'
        '    char userBioBuf[48] = "Jugando en MultiEmu";\n'
        '    int sysLangIdx = 0, favColorIdx = 2, bDay = 15, bMonth = 6;\n'
        '    std::string sysCfgStatus = "JIT ARM64 Activo | Perfil de 4 consolas listo";'
    )

    target_sys = 'if (ImGui::CollapsingHeader("Sistema y BIOS (~/MultiEmu/system)")) {'
    # Si el encabezado de BIOS tiene otro nombre o posicion, lo insertamos justo antes de Estilo de Botones Tactiles
    if target_sys not in m:
        target_sys = 'if (ImGui::CollapsingHeader("Estilo de Botones Tactiles")) {'

    jit_mac_ui = f"""if (ImGui::CollapsingHeader("JIT, MAC Randomizer y Usuario (4 Consolas)")) {{
                if (ImGui::Checkbox("Activar Recompilador Dinamico JIT (ARM64)", &{var_name}.jitOn)) {{
                    LibretroCore::jitEnabled = {var_name}.jitOn;
                    {var_name}.sysCfgStatus = {var_name}.jitOn ? "JIT Dinamico ACTIVADO (Max FPS)" : "Modo Interprete (Precision)";
                }}
                ImGui::Separator();
                ImGui::Text("Direccion MAC Wi-Fi / Red:");
                ImGui::InputText("MAC", {var_name}.macBuf, 32);
                if (ImGui::Button("Aleatorizar MAC (Nintendo OUI)", {{-1, 30}})) {{
                    const char* ouis[] = {{ "00:09:BF", "00:16:56", "00:1B:EA", "40:F4:07" }};
                    std::random_device rd; std::mt19937 gen(rd());
                    std::uniform_int_distribution<> dOUI(0, 3), dByte(0, 255);
                    std::snprintf({var_name}.macBuf, 32, "%s:%02X:%02X:%02X", ouis[dOUI(gen)], dByte(gen), dByte(gen), dByte(gen));
                    LibretroCore::macAddress = {var_name}.macBuf;
                    std::ofstream mf({var_name}.homeDir + "/MultiEmu/system/network_mac.cfg");
                    if (mf) mf << {var_name}.macBuf << "\\n";
                    {var_name}.sysCfgStatus = std::string("Nueva MAC generada: ") + {var_name}.macBuf;
                }}
                ImGui::Separator();
                ImGui::Text("Informacion de Usuario (GBA / DS / DSi / 3DS):");
                ImGui::InputText("Nombre", {var_name}.userNameBuf, 24);
                ImGui::InputText("Mensaje / Bio", {var_name}.userBioBuf, 48);
                const char* langs[] = {{ "Spanish", "English", "Japanese", "French", "German", "Italian" }};
                ImGui::Combo("Idioma Consola", &{var_name}.sysLangIdx, langs, 6);
                ImGui::SliderInt("Color Favorito", &{var_name}.favColorIdx, 0, 15);
                ImGui::SliderInt("Dia Cumple", &{var_name}.bDay, 1, 31);
                ImGui::SliderInt("Mes Cumple", &{var_name}.bMonth, 1, 12);
                if (ImGui::Button("Guardar Perfil y Configuracion (4 Consolas)", {{-1, 32}})) {{
                    LibretroCore::userName = {var_name}.userNameBuf;
                    LibretroCore::userBio = {var_name}.userBioBuf;
                    LibretroCore::sysLang = langs[{var_name}.sysLangIdx];
                    LibretroCore::favColor = {var_name}.favColorIdx;
                    LibretroCore::birthDay = {var_name}.bDay;
                    LibretroCore::birthMonth = {var_name}.bMonth;
                    LibretroCore::macAddress = {var_name}.macBuf;
                    std::ofstream pf({var_name}.homeDir + "/MultiEmu/system/user_profile.cfg");
                    if (pf) {{
                        pf << "USER=" << {var_name}.userNameBuf << "\\nBIO=" << {var_name}.userBioBuf
                           << "\\nLANG=" << langs[{var_name}.sysLangIdx] << "\\nCOLOR=" << {var_name}.favColorIdx
                           << "\\nBIRTH=" << {var_name}.bDay << "/" << {var_name}.bMonth
                           << "\\nMAC=" << {var_name}.macBuf << "\\nJIT=" << ({var_name}.jitOn ? 1 : 0) << "\\n";
                    }}
                    {var_name}.sysCfgStatus = "Perfil guardado y sincronizado en GBA, DS, DSi y 3DS";
                }}
                ImGui::TextWrapped("%s", {var_name}.sysCfgStatus.c_str());
            }}
            """ + target_sys

    m = m.replace(target_sys, jit_mac_ui)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("JIT, Aleatorizador MAC y Perfil de Usuario (4 Consolas) integrados OK")
