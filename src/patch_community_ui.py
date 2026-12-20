with open("src/console_services.hpp", "r") as f:
    c = f.read()

if "SyncSpotPassNews" not in c:
    sp_fn = '''    std::string spotpassNews = "SpotPass en espera";
    bool SyncSpotPassNews(const char* host, int port = 8080) {
        std::string body = HttpGet(host, port, "/api/spotpass/news");
        if (body.empty()) { spotpassNews = "SpotPass sin conexion al host"; return false; }
        size_t pos = body.find("\\"message\\": \\"");
        if (pos != std::string::npos) {
            pos += 12;
            size_t end = body.find("\\"", pos);
            if (end != std::string::npos) spotpassNews = body.substr(pos, end - pos);
        }
        return true;
    }

    bool SyncEshopCatalog'''
    c = c.replace("bool SyncEshopCatalog", sp_fn)
    with open("src/console_services.hpp", "w") as f:
        f.write(c)

with open("src/main.cpp", "r") as f:
    m = f.read()

if "spotpassNews" not in m:
    old_call = "state.srv.SyncEshopCatalog(state.onlineServer, 8080);"
    new_call = "state.srv.SyncEshopCatalog(state.onlineServer, 8080);\n                    state.srv.SyncSpotPassNews(state.onlineServer, 8080);"
    m = m.replace(old_call, new_call)

    old_stat = 'ImGui::TextWrapped("Estado: %s", state.srv.eshopStatus.c_str());'
    new_stat = 'ImGui::TextWrapped("Estado: %s", state.srv.eshopStatus.c_str());\n                ImGui::TextColored({0.4f, 0.9f, 1.0f, 1.0f}, "SpotPass: %s", state.srv.spotpassNews.c_str());'
    m = m.replace(old_stat, new_stat)

    with open("src/main.cpp", "w") as f:
        f.write(m)

print("Sincronizacion SpotPass y Comunidad agregada OK")
