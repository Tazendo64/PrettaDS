import os, re, time, json, socket, sqlite3, threading, urllib.request, urllib.parse
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler
import verified_service as vs

BASE_DIR = os.path.expanduser("~/PrettaDS")
SRV_DIR = os.path.join(BASE_DIR, "server")
DB_PATH = os.path.join(SRV_DIR, "data", "nexus_cloud.db")
MIGRATED_DIR = os.path.join(SRV_DIR, "migrated")
ROMS_DIR = os.path.join(BASE_DIR, "roms")

UDP_RELAY_PORT, UDP_AP_PORT, HTTP_API_PORT, DNS_PORT = 55435, 55436, 8080, 5353
os.makedirs(os.path.dirname(DB_PATH), exist_ok=True)
os.makedirs(MIGRATED_DIR, exist_ok=True)
os.makedirs(ROMS_DIR, exist_ok=True)

db_lock = threading.Lock()
with db_lock:
    conn = sqlite3.connect(DB_PATH)
    conn.execute("CREATE TABLE IF NOT EXISTS security_logs (ts REAL, peer TEXT, reason TEXT)")
    conn.execute("CREATE TABLE IF NOT EXISTS migrations (filename TEXT PRIMARY KEY, size INTEGER, ts REAL)")
    conn.execute("CREATE TABLE IF NOT EXISTS achievements_unlocked (id TEXT PRIMARY KEY, game TEXT, title TEXT, points INTEGER, hardcore INTEGER, ts REAL)")
    conn.commit()
    conn.close()

rooms, traffic_stats, banned_peers = {}, {}, set()

def validate_packet(data, addr):
    if addr in banned_peers: return False
    now = time.time()
    st = traffic_stats.setdefault(addr, {"count": 0, "win": now, "last_frame": 0, "strikes": 0})
    if now - st["win"] >= 1.0:
        if st["count"] > 95:
            st["strikes"] += 1
            if st["strikes"] >= 3: banned_peers.add(addr); return False
        st["count"], st["win"] = 0, now
    st["count"] += 1
    if len(data) >= 12:
        buttons = int.from_bytes(data[10:12], "little")
        if (buttons & 0x0030) == 0x0030 or (buttons & 0x00C0) == 0x00C0:
            st["strikes"] += 1
            if st["strikes"] >= 3: banned_peers.add(addr)
            return False
    return True

def service_udp_relay():
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.bind(("0.0.0.0", UDP_RELAY_PORT))
    print(f"[1/4 RELAY UNIVERSAL] UDP {UDP_RELAY_PORT} OK")
    while True:
        try:
            data, addr = sock.recvfrom(2048)
            if len(data) >= 32 and data[:4] == b"4MEM"[::-1] and validate_packet(data, addr):
                room = data[16:32].split(b"\x00")[0].decode("utf-8", errors="ignore") or "AP_UNIV"
                now = time.time()
                rooms.setdefault(room, {})[addr] = now
                for peer, ts in list(rooms[room].items()):
                    if now - ts > 25: del rooms[room][peer]
                    elif peer != addr: sock.sendto(data, peer)
        except Exception: pass

def service_universal_ap():
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
    sock.bind(("0.0.0.0", UDP_AP_PORT))
    sock.settimeout(1.0)
    print(f"[2/4 UNIVERSAL AP] UDP {UDP_AP_PORT} OK")
    while True:
        try:
            data, addr = sock.recvfrom(256)
            if data.startswith(b"DISCOVER_PRETTADS_AP"):
                sock.sendto(f"PRETTADS_AP_HERE|PrettaDS_Master_AP|{UDP_RELAY_PORT}|GBA,DS,DSi,3DS".encode(), addr)
        except socket.timeout:
            try: sock.sendto(f"PRETTADS_AP_BEACON|PrettaDS_Master_AP|{UDP_RELAY_PORT}|GBA,DS,DSi,3DS".encode(), ("255.255.255.255", UDP_AP_PORT))
            except Exception: pass
        except Exception: pass

COMMUNITY_ROUTES = {
    "wiimmfi": "95.217.77.181",     # Comunidad global Nintendo DS / DSi WFC
    "kaeru": "178.62.43.212",       # Comunidad alternativa DS / DSi WFC
    "sudomemo": "104.248.0.110",    # Comunidad Flipnote Hatena DSi
    "pretendo": "88.198.140.154",   # Comunidad Nintendo 3DS / Miiverse
    "local": "127.0.0.1"
}
active_community = "wiimmfi"

def extract_dns_domain(data):
    try:
        idx = 12
        labels = []
        while idx < len(data) and data[idx] != 0:
            ln = data[idx]
            labels.append(data[idx+1:idx+1+ln].decode("utf-8", errors="ignore").lower())
            idx += ln + 1
        return ".".join(labels)
    except Exception:
        return ""

def service_dns_universal():
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.bind(("0.0.0.0", DNS_PORT))
    print(f"[3/4 DNS COMUNITARIO] UDP {DNS_PORT} (Wiimmfi / Kaeru / Sudomemo / Pretendo) OK")
    while True:
        try:
            data, addr = sock.recvfrom(512)
            if len(data) > 12:
                domain = extract_dns_domain(data)
                target_ip = COMMUNITY_ROUTES.get(active_community, "95.217.77.181")
                if "hatena" in domain or "sudomemo" in domain:
                    target_ip = COMMUNITY_ROUTES["sudomemo"]
                elif "pretendo" in domain or "nintendo.net" in domain:
                    target_ip = COMMUNITY_ROUTES["pretendo"]
                elif "conntest" in domain:
                    target_ip = "127.0.0.1"
                ans = data[:2] + b"\x81\x80" + data[4:6] + b"\x00\x01\x00\x00\x00\x00" + data[12:] + b"\xc0\x0c\x00\x01\x00\x01\x00\x00\x00\x3c\x00\x04" + socket.inet_aton(target_ip)
                sock.sendto(ans, addr)
        except Exception:
            pass

class NexusHttpHandler(BaseHTTPRequestHandler):
    def log_message(self, *args): pass
    def _json(self, d, code=200):
        raw = json.dumps(d).encode()
        self.send_response(code); self.send_header("Content-Type", "application/json"); self.send_header("Content-Length", str(len(raw))); self.end_headers(); self.wfile.write(raw)
    def _raw(self, b, ctype="text/plain", extra=None):
        self.send_response(200); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(b)))
        if extra:
            for k, v in extra.items(): self.send_header(k, v)
        self.end_headers(); self.wfile.write(b)

    def do_POST(self):
        if self.path in ["/ac", "/pr", "/download"]:
            self._raw(b"returncd=000&token=PRETTADS_NAS_AUTH_OK&datetime=20261219193000", extra={"X-Organization": "Nintendo"})
        elif self.path.startswith("/api/migrate/upload"):
            ln = int(self.headers.get("Content-Length", 0))
            fn = self.headers.get("X-Filename", "migrated.bin").replace("/", "_")
            blob = self.rfile.read(ln) if ln > 0 else b""
            with open(os.path.join(MIGRATED_DIR, fn), "wb") as f: f.write(blob)
            self._json({"ok": True, "file": fn, "size": len(blob)})
        else: self._json({"ok": True})

    def do_GET(self):
        p = urllib.parse.urlparse(self.path)
        qs = urllib.parse.parse_qs(p.query)
        if p.path == "/api/verified/register":
            room = (qs.get('room', ['PUBLIC'])[0] or 'PUBLIC')[:16]
            nick = (qs.get('nick', ['player'])[0] or 'player')[:24]
            try: rom_hash = int(qs.get('romHash', ['0'])[0])
            except: rom_hash = 0
            verified = (qs.get('verified', ['1'])[0] != '0')
            old_token = qs.get('token', [''])[0]
            self._json(vs.register(room, nick, rom_hash, verified, old_token=old_token)); return
        if p.path == "/api/verified/heartbeat":
            token = qs.get('token', [''])[0]; room = (qs.get('room', [None])[0])
            try: rom_hash = int(qs.get('romHash', ['0'])[0])
            except: rom_hash = 0
            self._json(vs.heartbeat(token, room, rom_hash)); return
        if p.path == "/api/verified/leave":
            self._json(vs.leave(qs.get('token', [''])[0])); return
        if p.path == "/api/verified/status":
            st = vs.status(); st['relay_rooms'] = len(rooms); self._json(st); return
        if p.path == "/":
            self._raw(f"<h1>PrettaDS Master Server ONLINE</h1><p>Salas: {len(rooms)} | Bloqueados: {len(banned_peers)}</p>".encode(), "text/html")
        elif p.path in ["/ac", "/pr", "/download", "/conntest"]:
            self._raw(b"challenge=PRETTADS_REVIVAL_OK&locator=gamespy.com&retry=0&returncd=000&token=PRETTADS_VALID_TOKEN", extra={"X-Organization": "Nintendo"})
        elif p.path.startswith("/api/community/select"):
            global active_community
            net = qs.get("net", ["wiimmfi"])[0]
            if net in COMMUNITY_ROUTES:
                active_community = net
            self._json({"ok": True, "community": active_community, "ip": COMMUNITY_ROUTES.get(active_community)})
        elif p.path == "/api/status":
            self._json({"status": "ONLINE", "server": "PrettaDS Master Server", "rooms": len(rooms), "banned": len(banned_peers)})
        elif p.path == "/api/eshop/catalog":
            self._json({"items": [
                {"id": "0004000000055D00", "name": "[3DS/Pretendo] Parche Red, Miiverse & eShop"},
                {"id": "0004000000021800", "name": "[3DS/NetPass] StreetPass & SpotPass BOSS"},
                {"id": "00048005484E4441", "name": "[DSi] Sudomemo Flipnote & DSi Shop"},
                {"id": "0004008C00055D00", "name": "[DS/GBA] Eventos WFC, GTS & DLCs"}
            ]})
        elif p.path.startswith("/api/eshop/download"):
            tid = qs.get("id", ["0004000000055D00"])[0]
            self._raw(f"PRETTADS_ESHOP_PKG|TITLE={tid}|VER=2.0\n".encode(), "application/octet-stream")
        elif p.path == "/api/spotpass/news":
            self._json({"spotpass": True, "message": "Nexus Cloud: Pretendo, NetPass, Sudomemo y Wiimmfi activos."})
        elif p.path in ["/api/multifunc/status", "/api/revival/unlock", "/api/crossplay/test4"]:
            self._json({"status": "OK", "revival": True, "mesh": "GBA <-> DS <-> DSi <-> 3DS"})
        elif p.path == "/api/visuals/catalog":
            self._json({"packs": [
                {"id": "lcd_pro", "name": "[Shader] Matriz LCD Retroiluminada GBA/DS/DSi"},
                {"id": "bezels_4c", "name": "[Render] Carcasas Oficiales GBA/DS/DSi/3DS"},
                {"id": "wp_nexus", "name": "[Wallpaper] Aurora Cosmica Nexus HD"}
            ]})
        elif p.path.startswith("/api/visuals/download"):
            self._raw(b"PRETTADS_VISUAL_PACK|SHADER=LCD_PRO|WALLPAPER=AURORA_HD\n", "application/octet-stream")
        elif p.path == "/api/migrate/pull":
            files = sorted(os.listdir(MIGRATED_DIR)) if os.path.exists(MIGRATED_DIR) else []
            if files:
                with open(os.path.join(MIGRATED_DIR, files[-1]), "rb") as f: blob = f.read()
                self._raw(blob, "application/octet-stream", {"X-Filename": files[-1]})
            else: self.send_response(404); self.end_headers()
        elif p.path == "/api/import/drive":
            url_p, fn_p = qs.get("url", [""])[0], qs.get("name", ["drive.rom"])[0]
            m = re.search(r"/d/([a-zA-Z0-9_-]+)", url_p) or re.search(r"id=([a-zA-Z0-9_-]+)", url_p)
            fid = m.group(1) if m else url_p.strip()
            try:
                req = urllib.request.Request(f"https://drive.usercontent.https://google.com{fid}&export=download&confirm=t", headers={"User-Agent": "Mozilla/5.0"})
                with urllib.request.urlopen(req, timeout=30) as r: blob = r.read()
                with open(os.path.join(ROMS_DIR, fn_p), "wb") as f: f.write(blob)
                self._json({"ok": True, "message": f"Importado Drive: {fn_p}"})
            except Exception as e: self._json({"ok": False, "message": str(e)})
        else: self._json({"ok": True})

def service_http_api():
    print(f"[4/4 HTTP API] http://0.0.0:{HTTP_API_PORT} OK")
    ThreadingHTTPServer(("0.0.0.0", HTTP_API_PORT), NexusHttpHandler).serve_forever()

if __name__ == "__main__":
    workers = {"RELAY": service_udp_relay, "AP": service_universal_ap, "DNS": service_dns_universal, "HTTP": service_http_api}
    threads = {k: threading.Thread(target=fn, daemon=True) for k, fn in workers.items()}
    for t in threads.values(): t.start()
    while True:
        time.sleep(2)
        for k, fn in workers.items():
            if not threads[k].is_alive():
                threads[k] = threading.Thread(target=fn, daemon=True); threads[k].start()
