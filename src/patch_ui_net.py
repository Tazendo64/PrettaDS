with open("src/main.cpp", "r") as f:
    m = f.read()

if "netplay_lan.hpp" not in m:
    m = m.replace('#include "libretro_loader.hpp"', '#include "libretro_loader.hpp"\n#include "netplay_lan.hpp"')
    m = m.replace('char customDns[64] = "127.0.0.1";',
        'char customDns[64] = "167.86.108.126";\n'
        '    char lanIp[64] = "192.168.1.100";\n'
        '    int lanPort = 55435;\n'
        '    bool wifiOn = true, bootBios = false;\n'
        '    LanMultiplayer lan;')

# Sincronizar variables de red y BIOS antes de lanzar juego
m = m.replace(
    'if (s.core.LoadCoreAndRom(c, s.romFolder + "/" + s.selectedRom, err))',
    'LibretroCore::customDns = s.customDns;\n'
    '    LibretroCore::useDsiMode = s.dsiMode;\n'
    '    LibretroCore::bootToBios = s.bootBios;\n'
    '    LibretroCore::wifiEnabled = s.wifiOn;\n'
    '    if (s.core.LoadCoreAndRom(c, s.romFolder + "/" + s.selectedRom, err))'
)

# Sincronizar paquetes LAN en cada fotograma
old_frame = """        if (s.core.gameRunning && s.core.retro_run) {
            for (int ff = 0; ff < s.fastForward; ++ff) {"""

new_frame = """        s.lan.PollNetwork();
        LibretroCore::remotePadMask = s.lan.remoteButtons;
        if (s.core.gameRunning && s.core.retro_run) {
            uint16_t localMask = 0;
            for (int b = 0; b < 16; ++b) if (LibretroCore::virtualButtons[b]) localMask |= (1 << b);
            s.lan.SendButtons(localMask);
            for (int ff = 0; ff < s.fastForward; ++ff) {"""
m = m.replace(old_frame, new_frame)

# Agregar secciones de Wi-Fi/Network, LAN/Multiplayer y Gestor de BIOS en el Panel MultiEmu
target_sec = 'if (ImGui::CollapsingHeader("Estilo de Botones Tactiles"))'
net_bios_ui = """if (ImGui::CollapsingHeader("Wi-Fi, Network y DNS (DS / DSi / 3DS)")) {
                ImGui::Checkbox("Activar Antena Wi-Fi / WFC", &s.wifiOn);
                ImGui::InputText("DNS Primario", s.customDns, 64);
                if (ImGui::Button("Wiimmfi", {95, 28})) std::strcpy(s.customDns, "167.86.108.126");
                ImGui::SameLine();
                if (ImGui::Button("Kaeru WFC", {100, 28})) std::strcpy(s.customDns, "178.62.43.212");
                ImGui::SameLine();
                if (ImGui::Button("Local", {75, 28})) std::strcpy(s.customDns, "127.0.0.1");
                if (ImGui::Checkbox("Forzar modo DSi", &s.dsiMode))
                    s.currentConsole = s.dsiMode ? ConsoleType::DSi : ConsoleType::DS;
            }
            if (ImGui::CollapsingHeader("Multijugador Local / LAN")) {
                ImGui::TextWrapped("Estado: %s", s.lan.status.c_str());
                ImGui::InputText("IP Host LAN", s.lanIp, 64);
                ImGui::InputInt("Puerto", &s.lanPort);
                if (ImGui::Button("Crear Sala (Host)", {150, 32})) s.lan.StartHost(s.lanPort);
                ImGui::SameLine();
                if (ImGui::Button("Unirse (Cliente)", {150, 32})) s.lan.ConnectToHost(s.lanIp, s.lanPort);
                if (s.lan.mode != NetMode::Offline && ImGui::Button("Desconectar LAN", {-1, 28})) s.lan.Stop();
            }
            if (ImGui::CollapsingHeader("Sistema y BIOS (~/MultiEmu/system)")) {
                ImGui::Checkbox("Arrancar con BIOS / Menu de Consola", &s.bootBios);
                std::string sys = s.homeDir + "/MultiEmu/system/";
                auto chk = [&](const char* lbl, const char* fn) {
                    bool ok = fs::exists(sys + fn);
                    ImGui::TextColored(ok ? ImVec4(0.3f,1.0f,0.4f,1) : ImVec4(1.0f,0.4f,0.4f,1), "%s: %s", lbl, ok ? "OK" : "Falta");
                };
                chk("GBA (gba_bios.bin)", "gba_bios.bin");
                chk("DS BIOS7 (bios7.bin)", "bios7.bin");
                chk("DS BIOS9 (bios9.bin)", "bios9.bin");
                chk("DS Firmware (firmware.bin)", "firmware.bin");
                chk("DSi NAND (dsi_nand.bin)", "dsi_nand.bin");
                chk("3DS Keys (aes_keys.bin)", "aes_keys.bin");
                if (ImGui::Button("Iniciar Menu de Consola (Solo BIOS)", {-1, 32})) {
                    LibretroCore::bootToBios = true; LibretroCore::useDsiMode = s.dsiMode; LibretroCore::customDns = s.customDns;
                    std::string c = s.coreFolder + (s.currentConsole == ConsoleType::GBA ? "/mgba_libretro_android.so" :
                                   (s.currentConsole == ConsoleType::N3DS ? "/citra_libretro_android.so" : "/melondsds_libretro_android.so"));
                    std::string err;
                    if (s.core.LoadCoreAndRom(c, "", err)) { s.statusMsg = "Ejecutando BIOS/Firmware"; s.showMenu = false; }
                    else s.statusMsg = "BIOS: " + err;
                }
            }
            """ + target_sec

m = m.replace(target_sec, net_bios_ui)

with open("src/main.cpp", "w") as f:
    f.write(m)
print("UI de Wi-Fi, LAN, Multiplayer y BIOS agregada OK")
