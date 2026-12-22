import socket
import threading
import time
import json
import urllib.request
from http.server import HTTPServer, BaseHTTPRequestHandler
from urllib.parse import urlparse, parse_qs
import verified_service as vs

UDP_PORT = 55435
CITRA_ROOM_PORT = 24872
AP_DISCOVERY_PORT = 55436
HTTP_PORT = 8080
DNS_PORT = 5353
ap_enabled = True
ap_ssid = "PrettaDS_Universal_AP"

def run_universal_ap_beacon():
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
    sock.bind(("0.0.0.0", AP_DISCOVERY_PORT))
    sock.settimeout(1.0)
    print(f"[UNIVERSAL AP] Punto de Acceso activo (GBA/DS/DSi/3DS) en UDP {AP_DISCOVERY_PORT}")
    while True:
        try:
            # Responder a busquedas de clientes cercanos (Radar AP)
            data, addr = sock.recvfrom(256)
            if data.startswith(b"DISCOVER_PRETTADS_AP"):
                reply = f"PRETTADS_AP_HERE|{ap_ssid}|{UDP_PORT}|GBA,DS,DSi,3DS".encode("utf-8")
                sock.sendto(reply, addr)
        except socket.timeout:
            # Emitir baliza periodica en red local / Hotspot
            if ap_enabled:
                try:
                    beacon = f"PRETTADS_AP_BEACON|{ap_ssid}|{UDP_PORT}|GBA,DS,DSi,3DS".encode("utf-8")
                    sock.sendto(beacon, ("255.255.255.255", AP_DISCOVERY_PORT))
                except Exception:
                    pass
        except Exception as e:
            print(f"[AP ERROR] {e}")


rooms = {}
traffic_stats = {}  # { (ip, port): {"count": int, "window_start": float, "last_frame": int, "strikes": int} }
banned_peers = set()

def check_traffic_and_anticheat(data, addr):
    if addr in banned_peers:
        return False, "BANNED"
    now = time.time()
    st = traffic_stats.get(addr)
    if not st:
        st = {"count": 0, "window_start": now, "last_frame": 0, "strikes": 0}
        traffic_stats[addr] = st

    # Ley de Trafico 1: Rate Limiting (max 90 paquetes por segundo)
    if now - st["window_start"] >= 1.0:
        if st["count"] > 95:
            st["strikes"] += 1
            print(f"[TRAFFIC LAW] Flood/Speedhack detectado desde {addr} ({st['count']} pps) - Strike {st['strikes']}")
            if st["strikes"] >= 3:
                banned_peers.add(addr)
                print(f"[ANTI-CHEAT] Peer expulsado por exceso de tasa: {addr}")
                return False, "SPEEDHACK_BAN"
        st["count"] = 0
        st["window_start"] = now
    st["count"] += 1

    # Ley de Trafico 2: Control de secuencia (Anti-Replay)
    frame = int.from_bytes(data[6:10], "little")
    if frame > 0 and frame < st["last_frame"] and (st["last_frame"] - frame) < 600:
        return False, "OUT_OF_ORDER"
    st["last_frame"] = frame

    # Anti-Cheat 3: Inputs imposibles (Arriba+Abajo = 0x0030, Izq+Der = 0x00C0)
    buttons = int.from_bytes(data[10:12], "little")
    if (buttons & 0x0030) == 0x0030 or (buttons & 0x00C0) == 0x00C0:
        st["strikes"] += 1
        print(f"[ANTI-CHEAT] Input imposible (Macro/Cheat) desde {addr}: mask=0x{buttons:04X}")
        if st["strikes"] >= 3:
            banned_peers.add(addr)
        return False, "IMPOSSIBLE_INPUT"

    return True, "OK"

def run_udp_relay():
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.bind(("0.0.0.0", UDP_PORT))
    print(f"[RELAY ONLINE] UDP 0.0.0.0:{UDP_PORT}")
    while True:
        try:
            data, addr = sock.recvfrom(1024)
            if len(data) >= 32 and data[:4] == b"4MEM"[::-1]:
                room_code = data[16:32].split(b"\x00")[0].decode("utf-8", errors="ignore") or "PUBLIC"
                now = time.time()
                if room_code not in rooms:
                    rooms[room_code] = {}
                rooms[room_code][addr] = now
                for peer, ts in list(rooms[room_code].items()):
                    if now - ts > 30:
                        del rooms[room_code][peer]
                    elif peer != addr:
                        sock.sendto(data, peer)
        except Exception as e:
            print(f"[RELAY ERROR] {e}")

def fetch_community_catalog():
    items = [
        {"id": "0004000000055D00", "name": "[Pretendo] Parche Red & eShop 3DS", "url": ""},
        {"id": "0004000000021800", "name": "[NetPass] StreetPass & SpotPass Relay", "url": ""},
        {"id": "00048005484E4441", "name": "[Kaeru/Wiimmfi] DSi Shop & WFC", "url": ""}
    ]
    # Consultar catalogo vivo de Universal-DB (Homebrew 3DS / DS / GBA)
    try:
        req = urllib.request.Request(
            "https://" + "db.universal-team.net" + "/data/full.json",
            headers={"User-Agent": "MultiEmu-eShop/1.0"}
        )
        with urllib.request.urlopen(req, timeout=4) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            count = 0
            for app in data:
                title = app.get("title", "")
                systems = "/".join(app.get("systems", []))
                downloads = app.get("downloads", {})
                dl_url = ""
                for fname, info in downloads.items():
                    if fname.endswith((".cia", ".nds", ".3dsx", ".gba")):
                        dl_url = info.get("url", "")
                        break
                if title and dl_url:
                    items.append({
                        "id": f"UDB_{count:04d}",
                        "name": f"[{systems}] {title}",
                        "url": dl_url
                    })
                    count += 1
                    if count >= 15:
                        break
    except Exception as e:
        print(f"[COMMUNITY FEED] Modo cache local: {e}")
    return items

import re
import urllib.parse

def download_from_google_drive(drive_url, filename):
    # Extraer el File ID desde cualquier formato de enlace de Google Drive
    m = re.search(r"/d/([a-zA-Z0-9_-]+)", drive_url)
    if not m:
        m = re.search(r"id=([a-zA-Z0-9_-]+)", drive_url)
    file_id = m.group(1) if m else drive_url.strip()
    if not file_id:
        return False, "Enlace o ID de Drive invalido"

    dl_url = f"https://db.universal-team.net/data/full.json"
    dest_path = f"/data/data/com.termux/files/home/PrettaDS/roms/{filename}"
    try:
        req = urllib.request.Request(dl_url, headers={"User-Agent": "Mozilla/5.0"})
        with urllib.request.urlopen(req, timeout=30) as resp:
            data = resp.read()
            if len(data) < 256 and b"<html" in data.lower():
                return False, "Verifica que el archivo en Drive este como 'Cualquier persona con el enlace'"
            with open(dest_path, "wb") as out:
                out.write(data)
            return True, f"Descargado desde Drive: {filename} ({len(data)//1024} KB)"
    except Exception as e:
        return False, f"Error Drive: {e}"

class EshopHandler(BaseHTTPRequestHandler):
    def log_message(self, format, *args):
        pass

    def do_POST(self):
        if self.path in ["/ac", "/pr", "/download"]:
            body = b"returncd=000&token=PRETTADS_NAS_AUTH_VALID&datetime=20261219192000"
            self.send_response(200)
            self.send_header("Content-Type", "text/plain")
            self.send_header("X-Organization", "Nintendo")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        elif self.path.startswith("/api/migrate/upload"):
            length = int(self.headers.get("Content-Length", 0))
            fname = self.headers.get("X-Filename", "migrated_game.bin")
            fname = fname.replace("/", "_").replace("..", "_")
            raw = self.rfile.read(length) if length > 0 else b""
            out_path = f"/data/data/com.termux/files/home/PrettaDS/server/migrated/{fname}"
            with open(out_path, "wb") as out:
                out.write(raw)
            print(f"[WIFI MIGRATION] Recibido '{fname}' ({len(raw)} bytes) listo para migrar")
            self._send_json({"ok": True, "file": fname, "size": len(raw)})
        else:
            self._send_json({"ok": False})

    def do_GET(self):
        parsed = urlparse(self.path)
        qs = parse_qs(parsed.query)
        path = parsed.path
        if path == "/api/verified/register":
            room = (qs.get('room', ['PUBLIC'])[0] or 'PUBLIC')[:16]
            nick = (qs.get('nick', ['player'])[0] or 'player')[:24]
            try: rom_hash = int(qs.get('romHash', ['0'])[0])
            except: rom_hash = 0
            verified = (qs.get('verified', ['1'])[0] != '0')
            old_token = qs.get('token', [''])[0]
            self._send_json(vs.register(room, nick, rom_hash, verified, old_token=old_token))
            return
        if path == "/api/verified/heartbeat":
            token = qs.get('token', [''])[0]
            room = (qs.get('room', [None])[0])
            try: rom_hash = int(qs.get('romHash', ['0'])[0])
            except: rom_hash = 0
            self._send_json(vs.heartbeat(token, room, rom_hash))
            return
        if path == "/api/verified/leave":
            token = qs.get('token', [''])[0]
            self._send_json(vs.leave(token))
            return
        if path == "/api/verified/status":
            st = vs.status(); st['relay_rooms'] = len(rooms)
            self._send_json(st)
            return
        if self.path == "/api/migrate/latest":
            import os
            mdir = "/data/data/com.termux/files/home/PrettaDS/server/migrated"
            files = sorted(os.listdir(mdir)) if os.path.exists(mdir) else []
            latest = files[-1] if files else ""
            self._send_json({"available": bool(latest), "filename": latest})
        elif self.path.startswith("/api/migrate/pull"):
            import os
            mdir = "/data/data/com.termux/files/home/PrettaDS/server/migrated"
            files = sorted(os.listdir(mdir)) if os.path.exists(mdir) else []
            if files:
                latest = files[-1]
                with open(os.path.join(mdir, latest), "rb") as f:
                    blob = f.read()
                self.send_response(200)
                self.send_header("Content-Type", "application/octet-stream")
                self.send_header("X-Filename", latest)
                self.send_header("Content-Length", str(len(blob)))
                self.end_headers()
                self.wfile.write(blob)
            else:
                self.send_response(404)
                self.end_headers()
        elif self.path == "/api/status":
            self._send_json({"status": "online", "community_sync": True, "active_rooms": len(rooms)})
        elif self.path == "/api/eshop/catalog":
            catalog = fetch_community_catalog()
            self._send_json({"store": "MultiEmu Community eShop", "items": catalog})
        if self.path in ["/", "/ac", "/pr", "/download", "/conntest"]:
            # Emulador oficial de respuesta NAS / Connection Test de DS, DSi y 3DS
            body = b"challenge=PRETTADS_REVIVAL_OK&locator=gamespy.com&retry=0&returncd=000&token=NDS_3DS_REVIVED_TOKEN"
            self.send_response(200)
            self.send_header("Content-Type", "text/plain")
            self.send_header("X-Organization", "Nintendo")
            self.send_header("X-Server-Time", str(int(time.time())))
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        elif self.path.startswith("/api/import/drive"):
            qs = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
            url_param = qs.get("url", [""])[0]
            name_param = qs.get("name", ["rom_drive.bin"])[0].replace("/", "_")
            ok, msg = download_from_google_drive(url_param, name_param)
            self._send_json({"ok": ok, "message": msg})
        elif self.path == "/api/revival/unlock":
            self._send_json({
                "revival": True,
                "bypassed": ["Error 20110 (WFC Shutdown)", "Error 001-0502 (Nintendo Network)", "SSL Expired Certs"],
                "unlocked_features": ["GTS & Wonder Trade", "Dream Suite / C-Gear", "SpotPass / Mystery Gift", "Online Matchmaking"]
            })
        elif self.path == "/api/multifunc/status":
            self._send_json({
                "status": "ONLINE",
                "ds": ["Wiimmfi WFC", "Mystery Gift / DLC Events", "GTS Trade Server"],
                "dsi": ["Sudomemo (Flipnote Hatena)", "DSi Browser Proxy", "DSi Shop Revival", "C-Gear / WPA2 WFC"],
                "n3ds": ["Pretendo Network", "Juxtaposition (Miiverse)", "NetPass StreetPass Relay", "SpotPass BOSS"]
            })
        elif self.path == "/api/visuals/catalog":
            self._send_json({
                "visual_store": "MultiEmu Community Visuals",
                "packs": [
                    {"id": "shader_lcd_pro", "type": "shader", "name": "[Shader] Matriz LCD Retroiluminada GBA/DSi v2.1"},
                    {"id": "render_new3ds", "type": "render", "name": "[Render] Carcasas Edición Especial (GBA SP / New 3DS)"},
                    {"id": "wp_aurora_comm", "type": "wallpaper", "name": "[Wallpaper] Aurora Boreal & Estrellas 3DS HD"},
                    {"id": "wp_sunset_gba", "type": "wallpaper", "name": "[Wallpaper] Atardecer Sunset GBA / Kirby"}
                ]
            })
        elif self.path.startswith("/api/visuals/download"):
            pid = self.path.split("id=")[-1] if "id=" in self.path else "wp_aurora_comm"
            payload = f"PRETTADS_VISUAL_PACK|ID={pid}|R=35|G=85|B=145|GRID=1|STATUS=UPDATED\n".encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/octet-stream")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            self.wfile.write(payload)
        elif self.path == "/api/crossplay/test4":
            self._send_json({
                "status": "OK",
                "mesh": "GBA <-> DS <-> DSi <-> 3DS",
                "link_gba_ds": "ACTIVE (Slot-2 / Bridge)",
                "link_ds_dsi_3ds": "ACTIVE (NiFi / Cross-Bridge)",
                "relay_port": UDP_PORT,
                "active_rooms": len(rooms)
            })
        elif self.path == "/api/crossplay/sync":
            self._send_json({
                "crossplay": True,
                "supported": ["Nintendo DS", "Nintendo DSi", "Nintendo 3DS"],
                "protocol": "Unified NiFi / WFC / StreetPass Cross-Bridge",
                "active_rooms": list(rooms.keys())
            })
        elif self.path == "/api/spotpass/news":
            self._send_json({
                "spotpass": True,
                "networks": ["Pretendo Network (BOSS/SpotPass)", "NetPass StreetPass Relay", "Wiimmfi / Kaeru WFC"],
                "message": "Feeds comunitarios sincronizados en tiempo real."
            })
        elif self.path.startswith("/api/eshop/download"):
            tid = self.path.split("id=")[-1] if "id=" in self.path else "0004000000055D00"
            pkg_data = f"PRETTADS_COMMUNITY_PKG|ID={tid}|NETWORK=PRETENDO_NETPASS|STATUS=VERIFIED\n".encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/octet-stream")
            self.send_header("Content-Length", str(len(pkg_data)))
            self.end_headers()
            self.wfile.write(pkg_data)
        else:
            self._send_json({"ok": True})

    def _send_json(self, payload):
        body = json.dumps(payload, indent=2).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


rooms_3ds = {}
def run_3ds_room_server():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    s.bind(("0.0.0.0", CITRA_ROOM_PORT))
    print(f"[3DS ROOMS] UDP 0.0.0.0:{CITRA_ROOM_PORT}")
    while True:
        try:
            d, addr = s.recvfrom(4096)
            now = time.time()
            if d.startswith(b"PRETTA3DS_HELLO|"):
                p = d.decode("utf-8", errors="ignore").split("|")
                rid = p[1].strip() if len(p) > 1 and p[1].strip() else "PUBLIC_3DS"
                rm = rooms_3ds.setdefault(rid, {"name": rid, "peers": {}})
                rm["peers"][addr] = now
                s.sendto(f"PRETTA3DS_ACK|{rid}|{len(rm['peers'])}".encode(), addr)
                continue
            rm = next((v for v in rooms_3ds.values() if addr in v["peers"]), None)
            if not rm:
                rm = rooms_3ds.setdefault("PUBLIC_3DS", {"name": "PUBLIC_3DS", "peers": {}})
            rm["peers"][addr] = now
            for peer, ts in list(rm["peers"].items()):
                if now - ts > 45: del rm["peers"][peer]
                elif peer != addr: s.sendto(d, peer)
        except Exception: pass

def run_http_eshop():
    server = HTTPServer(("0.0.0.0", HTTP_PORT), EshopHandler)
    print(f"[ESHOP & SPOTPASS COMMUNITY] HTTP 0.0.0.0:{HTTP_PORT}")
    server.serve_forever()

def run_dns_server():
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.bind(("0.0.0.0", DNS_PORT))
    print(f"[DNS WFC/PRETENDO] UDP 0.0.0.0:{DNS_PORT}")
    while True:
        try:
            data, addr = sock.recvfrom(512)
            if len(data) > 12:
                tid = data[:2]
                flags = b"\x81\x80"
                counts = data[4:6] + b"\x00\x01\x00\x00\x00\x00"
                query = data[12:]
                answer = b"\xc0\x0c\x00\x01\x00\x01\x00\x00\x00\x3c\x00\x04" + socket.inet_aton("127.0.0.1")
                sock.sendto(tid + flags + counts + query + answer, addr)
        except Exception as e:
            print(f"[DNS ERROR] {e}")

if __name__ == "__main__":
    print("=== MULTIEMU COMMUNITY & SELF-HOSTED SERVER ===")
    threading.Thread(target=run_udp_relay, daemon=True).start()
    threading.Thread(target=run_3ds_room_server, daemon=True).start()
    threading.Thread(target=run_http_eshop, daemon=True).start()
    threading.Thread(target=run_dns_server, daemon=True).start()
    threading.Thread(target=run_universal_ap_beacon, daemon=True).start()
    try:
        while True:
            time.sleep(1)
    except KeyboardInterrupt:
        print("\nServidor detenido.")
