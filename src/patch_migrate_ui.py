with open("src/console_services.hpp", "r") as f:
    c = f.read()

if "MigrateUploadFile" not in c:
    mig_methods = '''    std::string migrateStatus = "Migracion Wi-Fi lista";

    bool MigrateUploadFile(const char* host, int port, const std::string& fullPath) {
        if (fullPath.empty() || !fs::exists(fullPath)) {
            migrateStatus = "Selecciona una ROM primero para migrar";
            return false;
        }
        std::ifstream f(fullPath, std::ios::binary | std::ios::ate);
        if (!f) return false;
        size_t sz = f.tellg(); f.seekg(0);
        std::vector<char> buf(sz); f.read(buf.data(), sz);

        int sock = socket(AF_INET, SOCK_STREAM, 0);
        if (sock < 0) return false;
        hostent* he = gethostbyname(host);
        if (!he) { close(sock); return false; }
        sockaddr_in addr; std::memset(&addr, 0, sizeof(addr));
        addr.sin_family = AF_INET; addr.sin_port = htons(port);
        std::memcpy(&addr.sin_addr, he->h_addr_list[0], he->h_length);
        if (connect(sock, (sockaddr*)&addr, sizeof(addr)) < 0) {
            close(sock); migrateStatus = "No se pudo conectar al servidor Wi-Fi"; return false;
        }

        std::string fname = fs::path(fullPath).filename().string();
        std::string hdr = "POST /api/migrate/upload HTTP/1.1\\r\\nHost: " + std::string(host) +
                          "\\r\\nX-Filename: " + fname +
                          "\\r\\nContent-Length: " + std::to_string(sz) + "\\r\\nConnection: close\\r\\n\\r\\n";
        send(sock, hdr.c_str(), hdr.size(), 0);
        send(sock, buf.data(), buf.size(), 0);

        char rbuf[512]; recv(sock, rbuf, sizeof(rbuf), 0);
        close(sock);
        migrateStatus = "Enviado por Wi-Fi: " + fname + " (" + std::to_string(sz / 1024) + " KB)";
        return true;
    }

    bool MigratePullFile(const char* host, int port, const std::string& baseDir) {
        int sock = socket(AF_INET, SOCK_STREAM, 0);
        if (sock < 0) return false;
        hostent* he = gethostbyname(host);
        if (!he) { close(sock); return false; }
        sockaddr_in addr; std::memset(&addr, 0, sizeof(addr));
        addr.sin_family = AF_INET; addr.sin_port = htons(port);
        std::memcpy(&addr.sin_addr, he->h_addr_list[0], he->h_length);
        if (connect(sock, (sockaddr*)&addr, sizeof(addr)) < 0) {
            close(sock); migrateStatus = "Servidor Wi-Fi sin respuesta"; return false;
        }

        std::string req = "GET /api/migrate/pull HTTP/1.1\\r\\nHost: " + std::string(host) + "\\r\\nConnection: close\\r\\n\\r\\n";
        send(sock, req.c_str(), req.size(), 0);

        std::string resp;
        char buf[4096];
        ssize_t n;
        while ((n = recv(sock, buf, sizeof(buf), 0)) > 0) resp.append(buf, n);
        close(sock);

        size_t hdrEnd = resp.find("\\r\\n\\r\\n");
        if (hdrEnd == std::string::npos || resp.find("200 OK") == std::string::npos) {
            migrateStatus = "No hay juegos pendientes en la red Wi-Fi";
            return false;
        }
        std::string headers = resp.substr(0, hdrEnd);
        std::string body = resp.substr(hdrEnd + 4);
        std::string fname = "migrated_game.gba";
        size_t fnPos = headers.find("X-Filename: ");
        if (fnPos != std::string::npos) {
            fnPos += 12;
            size_t fnEnd = headers.find("\\r\\n", fnPos);
            if (fnEnd != std::string::npos) fname = headers.substr(fnPos, fnEnd - fnPos);
        }

        std::string destFolder = (fname.find(".sav") != std::string::npos) ? (baseDir + "/saves/") : (baseDir + "/roms/");
        fs::create_directories(destFolder);
        std::ofstream out(destFolder + fname, std::ios::binary);
        if (out) {
            out.write(body.data(), body.size());
            migrateStatus = "Migrado con exito: " + fname + " (" + std::to_string(body.size() / 1024) + " KB)";
            return true;
        }
        return false;
    }

    bool eshopConnected = false;'''
    c = c.replace("bool eshopConnected = false;", mig_methods)
    with open("src/console_services.hpp", "w") as f:
        f.write(c)

with open("src/main.cpp", "r") as f:
    m = f.read()

var_name = "state" if "state.srv" in m else "s"

if "Slot-2 GBA" not in m:
    m = m.replace(
        "int saveSlot = 1, autoSaveTimer = 0",
        "int slot2Idx = 0;\n    int saveSlot = 1, autoSaveTimer = 0"
    )

    target_ui = 'if (ImGui::CollapsingHeader("Leyes de Trafico y Anti-Cheat (Online / LAN)"))'
    slot2_migrate_ui = f"""if (ImGui::CollapsingHeader("Funciones GBA en DS (Slot-2) y Migracion Wi-Fi")) {{
                ImGui::Text("Ranura GBA (Slot-2 / Pal Park en DS):");
                std::vector<std::string> gbaList = {{ "Ninguno (Slot-2 Vacio)" }};
                for (const auto& r : {var_name}.romFiles) if (r.find(".gba") != std::string::npos || r.find(".GBA") != std::string::npos) gbaList.push_back(r);
                if ({var_name}.slot2Idx >= (int)gbaList.size()) {var_name}.slot2Idx = 0;
                if (ImGui::BeginCombo("Cartucho GBA", gbaList[{var_name}.slot2Idx].c_str())) {{
                    for (int i = 0; i < (int)gbaList.size(); ++i) {{
                        if (ImGui::Selectable(gbaList[i].c_str(), {var_name}.slot2Idx == i)) {{
                            {var_name}.slot2Idx = i;
                            LibretroCore::slot2GbaPath = (i == 0) ? "" : ({var_name}.romFolder + "/" + gbaList[i]);
                            LibretroCore::slot2SavPath = (i == 0) ? "" : ({var_name}.homeDir + "/MultiEmu/saves/" + fs::path(gbaList[i]).stem().string() + ".sav");
                        }}
                    }}
                    ImGui::EndCombo();
                }}
                ImGui::Separator();
                ImGui::Text("Migracion y Transferencia por Red Wi-Fi:");
                if (ImGui::Button("Enviar ROM por Wi-Fi", {{155, 30}})) {{
                    std::string fullRom = {var_name}.selectedRom.empty() ? "" : ({var_name}.romFolder + "/" + {var_name}.selectedRom);
                    {var_name}.srv.MigrateUploadFile({var_name}.onlineServer, 8080, fullRom);
                }}
                ImGui::SameLine();
                if (ImGui::Button("Recibir de Wi-Fi", {{140, 30}})) {{
                    if ({var_name}.srv.MigratePullFile({var_name}.onlineServer, 8080, {var_name}.homeDir + "/MultiEmu")) RefreshRoms({var_name});
                }}
                ImGui::TextWrapped("%s", {var_name}.srv.migrateStatus.c_str());
            }}
            """ + target_ui
    m = m.replace(target_ui, slot2_migrate_ui)
    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Funciones GBA en DS (Slot-2) y Migracion Wi-Fi agregadas OK")
