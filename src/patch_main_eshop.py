with open("src/main.cpp", "r") as f:
    m = f.read()

old_btn1 = '''                if (ImGui::Button("Conectar eShop Wi-Fi", {165, 30})) {
                    state.srv.eshopConnected = true;
                    state.srv.eshopStatus = "Conectado a " + std::string(shops[state.srv.eshopServerIdx]);
                    LibretroCore::wifiEnabled = true;
                }'''

new_btn1 = '''                if (ImGui::Button("Conectar eShop Wi-Fi", {165, 30})) {
                    LibretroCore::wifiEnabled = true;
                    state.srv.SyncEshopCatalog(state.onlineServer, 8080);
                }'''

old_btn2 = '''                if (ImGui::Button("Instalar Contenido", {140, 30})) {
                    state.srv.eshopStatus = "Paquete instalado en ~/MultiEmu/eshop/";
                }'''

new_btn2 = '''                if (ImGui::Button("Instalar Contenido", {140, 30})) {
                    state.srv.DownloadEshopPackage(state.onlineServer, 8080, state.homeDir + "/MultiEmu");
                }'''

m = m.replace(old_btn1, new_btn1).replace(old_btn2, new_btn2)
with open("src/main.cpp", "w") as f:
    f.write(m)
print("Botones eShop conectados al servidor HTTP 8080 OK")
