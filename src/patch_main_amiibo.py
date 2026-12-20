with open("src/main.cpp", "r") as f:
    m = f.read()

old_amiibo_ui = 'if (state.srv.amiiboFiles.empty()) ImGui::TextDisabled("Copia archivos .bin en ~/MultiEmu/amiibo");'
new_amiibo_ui = '''if (state.srv.amiiboFiles.empty()) ImGui::TextDisabled("Copia tus .bin o genera uno abajo:");
                ImGui::Text("Generar Amiibo Virtual NFC (.bin 540B):");
                std::string bDir = state.homeDir + "/MultiEmu";
                if (ImGui::Button("Mario", {90, 28})) state.srv.CreateVirtualAmiibo(bDir, "Mario_NFC", "0000000000000002");
                ImGui::SameLine();
                if (ImGui::Button("Link", {90, 28})) state.srv.CreateVirtualAmiibo(bDir, "Link_NFC", "0100000000040002");
                ImGui::SameLine();
                if (ImGui::Button("Kirby", {95, 28})) state.srv.CreateVirtualAmiibo(bDir, "Kirby_NFC", "1F00000000190002");
                if (ImGui::Button("Pikachu", {90, 28})) state.srv.CreateVirtualAmiibo(bDir, "Pikachu_NFC", "19000000000C0002");
                ImGui::SameLine();
                if (ImGui::Button("Samus", {90, 28})) state.srv.CreateVirtualAmiibo(bDir, "Samus_NFC", "0500000000060002");
                ImGui::SameLine();
                if (ImGui::Button("Canela", {95, 28})) state.srv.CreateVirtualAmiibo(bDir, "Canela_NFC", "0003000000340102");'''

m = m.replace(old_amiibo_ui, new_amiibo_ui)
with open("src/main.cpp", "w") as f:
    f.write(m)
print("Interfaz Amiibo NFC actualizada OK")
