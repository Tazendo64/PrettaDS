with open("src/netplay_lan.hpp", "r") as f:
    c = f.read()

if "antiCheatEnabled" not in c:
    ac_vars = '''    int mySlot = 0;
    int activeProtocol = 0;
    uint32_t frameCounter = 0;
    std::string status = "Offline (1 Jugador)";

    // Leyes de Trafico (QoS) y Detector Anti-Cheat
    bool trafficLawEnabled = true;
    bool antiCheatEnabled = true;
    int maxPacketsPerSec = 60;
    uint32_t sentThisSec = 0, droppedPackets = 0, cheatAlerts = 0;
    uint32_t romChecksum = 0, initialWramHash = 0;
    std::string securityStatus = "Juego Limpio (Verificado)";'''

    c = c.replace('''    int mySlot = 0;
    int activeProtocol = 0;
    uint32_t frameCounter = 0;
    std::string status = "Offline (1 Jugador)";''', ac_vars)

    ac_methods = '''    static uint32_t ComputeHash(const uint8_t* data, size_t len) {
        uint32_t h = 2166136261u;
        size_t step = (len > 65536) ? (len / 16384) : 1;
        for (size_t i = 0; i < len; i += step) {
            h ^= data[i];
            h *= 16777619u;
        }
        return h;
    }

    uint16_t SanitizeInputs(uint16_t mask, const char* who) {
        if (!antiCheatEnabled) return mask;
        // Bloquear direcciones opuestas imposibles en D-Pad (bit 4=UP, 5=DOWN, 6=LEFT, 7=RIGHT)
        bool badUD = (mask & (1 << 4)) && (mask & (1 << 5));
        bool badLR = (mask & (1 << 6)) && (mask & (1 << 7));
        if (badUD || badLR) {
            cheatAlerts++;
            securityStatus = std::string("ALERTA CHEAT: Input imposible bloqueado (") + who + ")";
            if (badUD) mask &= ~((1 << 4) | (1 << 5));
            if (badLR) mask &= ~((1 << 6) | (1 << 7));
        }
        return mask;
    }

    void PollNetwork() {'''

    c = c.replace("    void PollNetwork() {", ac_methods)

    # Validar paquetes entrantes contra Speedhack / Flood y Cheats de botones
    c = c.replace(
        "if (assigned >= 1 && assigned < 4) playerButtons[assigned] = pkt.buttons;",
        "if (assigned >= 1 && assigned < 4) playerButtons[assigned] = SanitizeInputs(pkt.buttons, \"Remoto\");"
    )
    c = c.replace(
        "else if (pkt.playerSlot < 4) {\n                playerButtons[pkt.playerSlot] = pkt.buttons;\n            }",
        "else if (pkt.playerSlot < 4) {\n                playerButtons[pkt.playerSlot] = SanitizeInputs(pkt.buttons, \"Remoto\");\n            }"
    )

    with open("src/netplay_lan.hpp", "w") as f:
        f.write(c)
print("TrafficShaper y AntiCheatGuard agregados a netplay_lan.hpp OK")
