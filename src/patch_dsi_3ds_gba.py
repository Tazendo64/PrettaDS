with open("src/libretro_loader.hpp", "r") as f:
    c = f.read()

# Sincronizar puente GBA (ROM + .sav) hacia el directorio de sistema de DSi y 3DS al cargar juego
old_sub = "if (!slot2GbaPath.empty() && fs::exists(slot2GbaPath) && retro_load_game_special) {"
new_sub = '''if (!slot2GbaPath.empty() && fs::exists(slot2GbaPath)) {
            // Crear puente compartido para DSi y 3DS (VC GBA / Poke Trasladador / SD Virtual)
            std::string bridgeDir = sysDir + "/gba_bridge";
            fs::create_directories(bridgeDir);
            std::error_code ec;
            fs::copy_file(slot2GbaPath, bridgeDir + "/linked_cart.gba", fs::copy_options::overwrite_existing, ec);
            if (!slot2SavPath.empty() && fs::exists(slot2SavPath)) {
                fs::copy_file(slot2SavPath, bridgeDir + "/linked_cart.sav", fs::copy_options::overwrite_existing, ec);
            }
        }
        if (!slot2GbaPath.empty() && fs::exists(slot2GbaPath) && retro_load_game_special) {'''

c = c.replace(old_sub, new_sub)
with open("src/libretro_loader.hpp", "w") as f:
    f.write(c)

with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

old_hdr = 'if (ImGui::CollapsingHeader("Funciones GBA en DS (Slot-2) y Migracion Wi-Fi")) {'
new_hdr = '''if (ImGui::CollapsingHeader("Puente GBA (DS / DSi / 3DS) y Migracion Wi-Fi")) {
                ImGui::TextWrapped("Vincula un cartucho GBA y su .sav a DS (Slot-2), DSi o 3DS (VC/Trasladador):");'''

m = m.replace(old_hdr + '\n                ImGui::Text("Ranura GBA (Slot-2 / Pal Park en DS):");', new_hdr)

# Añadir boton para enviar tambien la partida (.sav) por red Wi-Fi en DS, DSi y 3DS
old_btn_wifi = f'''                if (ImGui::Button("Enviar ROM por Wi-Fi", {{155, 30}})) {{
                    std::string fullRom = {var_name}.selectedRom.empty() ? "" : ({var_name}.romFolder + "/" + {var_name}.selectedRom);
                    {var_name}.srv.MigrateUploadFile({var_name}.onlineServer, 8080, fullRom);
                }}'''

new_btn_wifi = old_btn_wifi + f'''
                if (ImGui::Button("Enviar Partida (.sav) Wi-Fi", {{-1, 30}})) {{
                    std::string savFile = {var_name}.selectedRom.empty() ? "" : ({var_name}.homeDir + "/MultiEmu/saves/" + fs::path({var_name}.selectedRom).stem().string() + ".sav");
                    {var_name}.srv.MigrateUploadFile({var_name}.onlineServer, 8080, savFile);
                }}'''

m = m.replace(old_btn_wifi, new_btn_wifi)
with open("src/main.cpp", "w") as f:
    f.write(m)

print("Puente GBA universal (DS/DSi/3DS) y Migracion Wi-Fi de partidas OK")
