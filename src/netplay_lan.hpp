#pragma once
#include "platform_compat.hpp"




#include <fcntl.h>

#include <cstring>
#include <cstdint>
#include <string>
#include <array>

enum class NetMode { Offline, HostLAN, ClientLAN, OnlineRoom };

struct NetPacket {
    uint32_t magic = 0x4D454D34; // "MEM4" (Soporte hasta 4 jugadores GBA/DS/3DS)
    uint8_t playerSlot = 0;      // 0..3 (P1 a P4)
    uint8_t protocolId = 0;      // 0=GBA Link, 1=DS NiFi/WFC, 2=3DS Local/Pretendo
    uint32_t frame = 0;
    uint16_t buttons = 0;
    int16_t touchX = 0;
    int16_t touchY = 0;
    uint8_t touchDown = 0;
    char roomCode[16] = {0};
    uint32_t romHash = 0;        // verificacion basica de misma ROM (modo verificado)
    uint8_t flags = 0;           // bit0=heartbeat, bit1=verified
};

class LanMultiplayer {
public:
    int sock = -1;
    NetMode mode = NetMode::Offline;
    std::array<sockaddr_in, 4> peers{};
    std::array<bool, 4> slotConnected{true, false, false, false};
    std::array<uint16_t, 4> playerButtons{0, 0, 0, 0};
    int mySlot = 0;
    int activeProtocol = 0;
    uint32_t frameCounter = 0;
    std::string status = "Offline (1 Jugador)";

    // Leyes de Trafico (QoS) y Detector Anti-Cheat
    bool trafficLawEnabled = true;
    bool antiCheatEnabled = true;
    bool verifiedMode = false;       // online verificado: sin cheats/FF/rewind/state-load
    bool requireSameRomHash = true;  // en verificado exige misma ROM
    int maxPacketsPerSec = 60;
    uint32_t sentThisSec = 0, droppedPackets = 0, cheatAlerts = 0;
    uint32_t romChecksum = 0, initialWramHash = 0;
    uint32_t localRomHash = 0, remoteRomHash = 0;
    std::string securityStatus = "Juego Limpio (Verificado)";

    void Stop() {
        if (sock >= 0) { CloseSocketCompat(sock); sock = -1; }
        mode = NetMode::Offline;
        slotConnected = {true, false, false, false};
        playerButtons = {0, 0, 0, 0};
        mySlot = 0;
        status = "Offline (1 Jugador)";
    }

    bool InitSocket(int bindPort) {
        Stop();
        sock = socket(AF_INET, SOCK_DGRAM, 0);
        if (sock < 0) { status = "Error creando socket UDP"; return false; }
        #ifdef _WIN32
        { u_long nb = 1; ioctlsocket(sock, FIONBIO, &nb); }
#else
        fcntl(sock, F_SETFL, O_NONBLOCK);
#endif
        if (bindPort > 0) {
            sockaddr_in addr{};
            addr.sin_family = AF_INET;
            addr.sin_addr.s_addr = INADDR_ANY;
            addr.sin_port = htons(bindPort);
            if (bind(sock, (sockaddr*)&addr, sizeof(addr)) < 0) {
                Stop(); status = "Puerto ocupado: " + std::to_string(bindPort); return false;
            }
        }
        return true;
    }

    bool StartHost(int port = 55435, int proto = 0) {
        if (!InitSocket(port)) return false;
        mode = NetMode::HostLAN;
        activeProtocol = proto;
        mySlot = 0;
        status = "Host LAN/Online activo (Puerto " + std::to_string(port) + ") - Esperando P2..P4";
        return true;
    }

    bool ConnectRemote(const char* hostOrDomain, int port = 55435, bool isOnline = false, const char* room = "GBA01") {
        lastTargetHost = hostOrDomain; lastTargetPort = port; lastWasOnline = isOnline; lastRoomCode = room;
        if (!InitSocket(0)) return false;
        hostent* he = gethostbyname(hostOrDomain);
        if (!he) { Stop(); status = "No se pudo resolver servidor/IP"; return false; }

        peers[0].sin_family = AF_INET;
        peers[0].sin_port = htons(port);
        std::memcpy(&peers[0].sin_addr, he->h_addr_list[0], he->h_length);

        mode = isOnline ? NetMode::OnlineRoom : NetMode::ClientLAN;
        mySlot = 1;
        slotConnected[0] = true;
        slotConnected[1] = true;
        status = std::string(isOnline ? "Online Sala [" : "Conectado LAN [") + room + "] -> " + hostOrDomain;
        SendInputs(0, room);
        return true;
    }

    void SendInputs(uint16_t localMask, const char* room = "GBA01") {
        if (mode == NetMode::Offline || sock < 0) return;
        playerButtons[mySlot] = localMask;
        NetPacket pkt{};
        pkt.playerSlot = (uint8_t)mySlot;
        pkt.protocolId = (uint8_t)activeProtocol;
        pkt.frame = ++frameCounter;
        pkt.buttons = localMask;
        std::strncpy(pkt.roomCode, room, 15);
        pkt.romHash = localRomHash;
        pkt.flags = (uint8_t)((antiDropEnabled ? 1 : 0) | (verifiedMode ? 2 : 0));

        if (mode == NetMode::HostLAN) {
            for (int i = 1; i < 4; ++i) {
                if (slotConnected[i]) sendto(sock, (const char*)&pkt, sizeof(pkt), 0, (sockaddr*)&peers[i], sizeof(peers[i]));
            }
        } else {
            sendto(sock, (const char*)&pkt, sizeof(pkt), 0, (sockaddr*)&peers[0], sizeof(peers[0]));
        }
    }

    static uint32_t ComputeHash(const uint8_t* data, size_t len) {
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

    std::string apName = "PrettaDS_Universal_AP";
    bool antiDropEnabled = true;
    bool autoPromoteHost = true;
    uint32_t lastRxTick = 0;
    uint32_t lastReconnectTick = 0;
    int reconnectAttempts = 0;
    std::string lastTargetHost = "127.0.0.1";
    int lastTargetPort = 55435;
    bool lastWasOnline = false;
    std::string lastRoomCode = "AP_UNIV";
    std::string sessionToken = ""; // token de sesion verificada (servidor)
    bool sessionVerified = false;
    bool sessionKicked = false;
    uint32_t lastSessionHeartbeatMs = 0;

    bool StartUniversalAP(int port = 55435) {
        if (!StartHost(port, 0)) return false;
        status = "AP UNIVERSAL ACTIVO [" + apName + "] -> GBA/DS/DSi/3DS listos";
        return true;
    }

    bool DiscoverAndJoinAP(int discoveryPort = 55436, const char* room = "AP_UNIV") {
        int dsock = socket(AF_INET, SOCK_DGRAM, 0);
        if (dsock < 0) return false;
        int bc = 1;
        setsockopt(dsock, SOL_SOCKET, SO_BROADCAST, (const char*)&bc, sizeof(bc));
        timeval tv{0, 400000}; // 400ms timeout
        setsockopt(dsock, SOL_SOCKET, SO_RCVTIMEO, (const char*)&tv, sizeof(tv));

        sockaddr_in baddr{};
        baddr.sin_family = AF_INET;
        baddr.sin_port = htons(discoveryPort);
        baddr.sin_addr.s_addr = INADDR_BROADCAST;

        const char* probe = "DISCOVER_PRETTADS_AP";
        sendto(dsock, probe, std::strlen(probe), 0, (sockaddr*)&baddr, sizeof(baddr));

        char buf[256] = {0};
        sockaddr_in sender{};
        socklen_t slen = sizeof(sender);
        ssize_t n = recvfrom(dsock, buf, sizeof(buf) - 1, 0, (sockaddr*)&sender, &slen);
        CloseSocketCompat(dsock);

        if (n > 0 && std::string(buf).find("PRETTADS_AP") != std::string::npos) {
            const char* foundIp = inet_ntoa(sender.sin_addr);
            return ConnectRemote(foundIp, 55435, false, room);
        }
        status = "No se encontro Host AP cercano (activa Zona Wi-Fi o Host AP)";
        return false;
    }

    void TickAntiDrop() {
        if (!antiDropEnabled || mode == NetMode::Offline) return;
        uint32_t now = (uint32_t)time(nullptr);
        if (lastRxTick == 0) lastRxTick = now;

        // Si es cliente y pasan > 3 segundos sin respuesta del Host AP
        if ((mode == NetMode::ClientLAN || mode == NetMode::OnlineRoom) && (now - lastRxTick) >= 3) {
            if ((now - lastReconnectTick) >= 2) {
                lastReconnectTick = now;
                reconnectAttempts++;
                if (reconnectAttempts <= 3) {
                    status = "ANTI-CAIDA: Reconectando al Host AP (" + std::to_string(reconnectAttempts) + "/3)...";
                    if (!DiscoverAndJoinAP(55436, lastRoomCode.c_str())) {
                        ConnectRemote(lastTargetHost.c_str(), lastTargetPort, lastWasOnline, lastRoomCode.c_str());
                    }
                } else if (autoPromoteHost) {
                    // Migracion de Host: este dispositivo asume el rol de Host Universal AP para no cortar la partida
                    StartUniversalAP(lastTargetPort);
                    status = "FAILOVER ACTIVO: Promovido a Host Universal AP (Partida a salvo)";
                    reconnectAttempts = 0;
                    lastRxTick = now;
                }
            }
        }
    }

    void PollNetwork() {
        if (mode == NetMode::Offline || sock < 0) return;
        NetPacket pkt{};
        sockaddr_in sender{};
        socklen_t len = sizeof(sender);
        while (recvfrom(sock, (char*)&pkt, sizeof(pkt), 0, (sockaddr*)&sender, &len) == sizeof(pkt)) {
            if (pkt.magic != 0x4D454D34) continue;
            lastRxTick = (uint32_t)time(nullptr); reconnectAttempts = 0;
            // Verificacion basica de sala/ROM (anti-desync / modo verificado)
            if (verifiedMode && requireSameRomHash && localRomHash != 0 && pkt.romHash != 0 && pkt.romHash != localRomHash) {
                cheatAlerts++;
                securityStatus = "Desync bloqueado: ROM distinta al host/sala";
                continue;
            }
            remoteRomHash = pkt.romHash;
            if (mode == NetMode::HostLAN) {
                int assigned = -1;
                for (int i = 1; i < 4; ++i) {
                    if (slotConnected[i] && peers[i].sin_addr.s_addr == sender.sin_addr.s_addr && peers[i].sin_port == sender.sin_port) {
                        assigned = i; break;
                    }
                }
                if (assigned == -1) {
                    for (int i = 1; i < 4; ++i) {
                        if (!slotConnected[i]) {
                            assigned = i; slotConnected[i] = true; peers[i] = sender;
                            status = "Jugador " + std::to_string(i + 1) + " unido desde " + inet_ntoa(sender.sin_addr);
                            break;
                        }
                    }
                }
                if (assigned >= 1 && assigned < 4) playerButtons[assigned] = SanitizeInputs(pkt.buttons, "Remoto");
            } else if (pkt.playerSlot < 4) {
                playerButtons[pkt.playerSlot] = SanitizeInputs(pkt.buttons, "Remoto");
            }
        }
    }
};
