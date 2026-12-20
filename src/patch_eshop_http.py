with open("src/console_services.hpp", "r") as f:
    c = f.read()

if "<sys/socket.h>" not in c:
    c = "#include <sys/socket.h>\n#include <netinet/in.h>\n#include <arpa/inet.h>\n#include <netdb.h>\n#include <unistd.h>\n" + c

http_methods = '''    std::string HttpGet(const char* host, int port, const std::string& path) {
        int sock = socket(AF_INET, SOCK_STREAM, 0);
        if (sock < 0) return "";
        hostent* he = gethostbyname(host);
        if (!he) { close(sock); return ""; }
        sockaddr_in addr{};
        addr.sin_family = AF_INET;
        addr.sin_port = htons(port);
        std::memcpy(&addr.sin_addr, he->h_addr_list[0], he->h_length);
        if (connect(sock, (sockaddr*)&addr, sizeof(addr)) < 0) { close(sock); return ""; }

        std::string req = "GET " + path + " HTTP/1.1\\r\\nHost: " + std::string(host) + "\\r\\nConnection: close\\r\\n\\r\\n";
        send(sock, req.c_str(), req.size(), 0);

        std::string resp;
        char buf[1024];
        ssize_t n;
        while ((n = recv(sock, buf, sizeof(buf), 0)) > 0) resp.append(buf, n);
        close(sock);

        size_t bodyPos = resp.find("\\r\\n\\r\\n");
        return (bodyPos != std::string::npos) ? resp.substr(bodyPos + 4) : "";
    }

    bool SyncEshopCatalog(const char* host, int port = 8080) {
        std::string body = HttpGet(host, port, "/api/eshop/catalog");
        if (body.empty()) {
            eshopStatus = "Error: Servidor eShop no responde en puerto " + std::to_string(port);
            return false;
        }
        std::vector<std::string> parsed;
        size_t pos = 0;
        while ((pos = body.find("\\"name\\": \\"", pos)) != std::string::npos) {
            pos += 9;
            size_t end = body.find("\\"", pos);
            if (end != std::string::npos) {
                parsed.push_back(body.substr(pos, end - pos));
                pos = end + 1;
            }
        }
        if (!parsed.empty()) {
            eshopCatalog = parsed;
            eshopConnected = true;
            eshopStatus = "Catalogo sincronizado (" + std::to_string(parsed.size()) + " items reales)";
            return true;
        }
        eshopStatus = "Conectado, pero catalogo vacio.";
        return false;
    }

    bool DownloadEshopPackage(const char* host, int port, const std::string& baseDir) {
        std::string data = HttpGet(host, port, "/api/eshop/download?id=" + std::string(eshopTitleId));
        if (data.empty()) {
            eshopStatus = "Fallo al descargar Title ID " + std::string(eshopTitleId);
            return false;
        }
        fs::create_directories(baseDir + "/eshop/packages");
        std::string outPath = baseDir + "/eshop/packages/" + std::string(eshopTitleId) + ".cia";
        std::ofstream out(outPath, std::ios::binary);
        if (out) {
            out.write(data.data(), data.size());
            eshopStatus = "Instalado: " + std::string(eshopTitleId) + ".cia (" + std::to_string(data.size()) + " B)";
            return true;
        }
        return false;
    }
};'''

c = c.replace("};\n", http_methods + "\n")
with open("src/console_services.hpp", "w") as f:
    f.write(c)
print("Cliente HTTP eShop agregado a console_services.hpp OK")
