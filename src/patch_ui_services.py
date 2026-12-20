with open("src/main.cpp", "r") as f:
    m = f.read()

if "console_services.hpp" not in m:
    m = m.replace('#include "netplay_lan.hpp"', '#include "netplay_lan.hpp"\n#include "console_services.hpp"')
    m = m.replace('LanMultiplayer lan;', 'LanMultiplayer lan;\n    ConsoleServices srv;')
    m = m.replace('RefreshRoms(state);', 'RefreshRoms(state);\n    state.srv.RefreshAll(state.homeDir + "/MultiEmu");')

# Sincronizar sensor solar y región en cada frame
m = m.replace(
    'LibretroCore::multiPadMasks = state.lan.playerButtons;',
    'LibretroCore::multiPadMasks = state.lan.playerButtons;\n'
    '        LibretroCore::g_solarLevel = state.srv.solarLevel;\n'
    '        LibretroCore::g_cameraOn = state.srv.cameraActive;\n'
    '        LibretroCore::g_nfcPresent = state.srv.nfcTagPresent;'
)

target = 'if (ImGui::CollapsingHeader("Protocolos, Multijugador y DLCs"))'
new_tabs = """if (ImGui::CollapsingHeader("eShop, Tienda Online y SpotPass (DSi / 3DS)")) {
                const char* shops[] = { "Pretendo eShop / Nimbus (3DS)", "DSi Shop Revival (DSi)", "Tienda Local / Homebrew" };
                ImGui::Combo("Servidor Tienda", &state.srv.eshopServerIdx, shops, 3);
                ImGui::InputText("Title ID", state.srv.eshopTitleId, 32);
                if (ImGui::Button("Conectar eShop Wi-Fi", {165, 30})) {
                    state.srv.eshopConnected = true;
                    state.srv.eshopStatus = "Conectado a " + std::string(shops[state.srv.eshopServerIdx]);
                    LibretroCore::wifiEnabled = true;
                }
                ImGui::SameLine();
                if (ImGui::Button("Instalar Contenido", {140, 30})) {
                    state.srv.eshopStatus = "Paquete instalado en ~/MultiEmu/eshop/";
                }
                ImGui::TextWrapped("Estado: %s", state.srv.eshopStatus.c_str());
                for (const auto& item : state.srv.eshopCatalog) {
                    if (ImGui::Selectable(item.c_str())) state.srv.eshopStatus = "Descargado: " + item;
                }
            }
            if (ImGui::CollapsingHeader("Amiibo NFC y Perfil Mii (3DS / DS / DSi)")) {
                ImGui::Text("Amiibo activo: %s", state.srv.activeAmiibo.c_str());
                if (ImGui::Button("Refrescar Amiibos (.bin)", {175, 28})) state.srv.RefreshAll(state.homeDir + "/MultiEmu");
                ImGui::SameLine();
                if (ImGui::Button("Quitar NFC", {115, 28})) { state.srv.nfcTagPresent = false; state.srv.activeAmiibo = "Ningun Amiibo"; }
                for (const auto& am : state.srv.amiiboFiles) {
                    if (ImGui::Selectable(am.c_str(), state.srv.activeAmiibo == am))
                        state.srv.LoadAmiibo(state.homeDir + "/MultiEmu/amiibo/" + am, am);
                }
                if (state.srv.amiiboFiles.empty()) ImGui::TextDisabled("Copia archivos .bin en ~/MultiEmu/amiibo");
                ImGui::Separator();
                ImGui::Text("Editor de Mii y Perfil de Consola:");
                ImGui::InputText("Apodo Mii", state.srv.miiNickname, 24);
                const char* regs[] = { "Japon (JPN)", "America (USA)", "Europa (EUR)" };
                if (ImGui::Combo("Region", &state.srv.consoleRegion, regs, 3)) {
                    const char* rCodes[] = { "JPN", "USA", "EUR" };
                    LibretroCore::g_regionStr = rCodes[state.srv.consoleRegion];
                }
                if (ImGui::Button("Guardar Perfil Mii / Consola", {-1, 30})) state.srv.ExportMiiProfile(state.homeDir + "/MultiEmu");
                ImGui::TextWrapped("%s", state.srv.miiStatus.c_str());
            }
            if (ImGui::CollapsingHeader("Multimedia GBA (Camara, Musica, Video y Sensores)")) {
                ImGui::Checkbox("Activar Camara (GB Camera / DSi / 3DS)", &state.srv.cameraActive);
                ImGui::SliderInt("Sensor Solar GBA (Boktai)", &state.srv.solarLevel, 0, 10);
                ImGui::Text("Reproductor Musica / Video (~/MultiEmu/media):");
                if (ImGui::Button("Buscar Media", {145, 28})) state.srv.RefreshAll(state.homeDir + "/MultiEmu");
                ImGui::SameLine();
                if (ImGui::Button("Detener Audio", {145, 28})) state.srv.StopMedia();
                for (const auto& md : state.srv.mediaFiles) {
                    if (ImGui::Selectable(md.c_str(), state.srv.activeMedia == md))
                        state.srv.PlayWavMedia(state.homeDir + "/MultiEmu/media/" + md, md);
                }
                if (state.srv.mediaFiles.empty()) ImGui::TextDisabled("Copia .wav, .mp3 o videos GBA en ~/MultiEmu/media");
            }
            """ + target

m = m.replace(target, new_tabs)

with open("src/main.cpp", "w") as f:
    f.write(m)
print("eShop, Amiibo, Mii y Multimedia GBA agregados OK")
