#!/usr/bin/env python3
import sqlite3, threading, socket, json, time, uuid
from http.server import HTTPServer, BaseHTTPRequestHandler

DASHBOARD_HTML = """<!DOCTYPE html>
<html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>PrettaDS Master Server</title>
<style>
body{font-family:system-ui,sans-serif;background:#0d1117;color:#e6edf3;margin:0;padding:20px}
.card{background:#161b22;border:1px solid #30363d;border-radius:12px;padding:18px;margin-bottom:16px}
h1{color:#58a6ff;margin-top:0} .badge{background:#238636;padding:4px 10px;border-radius:20px;font-size:12px}
table{width:100%;border-collapse:collapse;margin-top:10px} th,td{padding:10px;border-bottom:1px solid #30363d;text-align:left}
</style></head><body>
<div class="card"><h1>PrettaDS Universal Network <span class="badge">ONLINE - UDP 8081</span></h1>
<p>Consolas soportadas: <b>GBA (Cable Link) | Nintendo DS | Nintendo DSi | Nintendo 3DS</b></p>
<div id="stats">Cargando telemetria...</div></div>
<div class="card"><h2>Jugadores Registrados (Friend Codes)</h2><table><thead><tr><th>Jugador</th><th>Friend Code</th><th>Consola</th></tr></thead><tbody id="players"></tbody></table></div>
<div class="card"><h2>Salas Multijugador Activas</h2><table><thead><tr><th>Sala</th><th>Consola</th><th>Juego</th><th>Jugadores</th></tr></thead><tbody id="rooms"></tbody></table></div>
<script>
async function refresh(){
  const s=await (await fetch('/api/status')).json();
  document.getElementById('stats').innerHTML=`Jugadores registrados: <b>${s.players}</b> | Salas activas: <b>${s.rooms}</b>`;
  const p=await (await fetch('/api/players')).json();
  document.getElementById('players').innerHTML=p.players.map(x=>`<tr><td>${x.nickname}</td><td><code>${x.friend_code}</code></td><td>${x.console}</td></tr>`).join('')||'<tr><td colspan="3">Sin jugadores aun</td></tr>';
  const r=await (await fetch('/api/rooms')).json();
  document.getElementById('rooms').innerHTML=r.rooms.map(x=>`<tr><td><b>${x.room_id}</b></td><td>${x.console}</td><td>${x.game}</td><td>${x.players}/${x.max}</td></tr>`).join('')||'<tr><td colspan="4">Sin salas abiertas</td></tr>';
}
refresh(); setInterval(refresh, 3000);
</script></body></html>"""

DB_PATH = "prettads_registry.db"
HTTP_PORT = 8080
UDP_RELAY_PORT = 8081

def init_db():
    conn = sqlite3.connect(DB_PATH)
    c = conn.cursor()
    c.execute('''CREATE TABLE IF NOT EXISTS players (
        player_id TEXT PRIMARY KEY, nickname TEXT NOT NULL,
        friend_code TEXT UNIQUE NOT NULL, favorite_console TEXT DEFAULT '3DS',
        total_playtime_sec INTEGER DEFAULT 0, last_seen INTEGER)''')
    c.execute('''CREATE TABLE IF NOT EXISTS rooms (
        room_id TEXT PRIMARY KEY, console TEXT NOT NULL, game_title TEXT NOT NULL,
        host_id TEXT NOT NULL, host_ip TEXT NOT NULL, udp_port INTEGER NOT NULL,
        players_count INTEGER DEFAULT 1, max_players INTEGER DEFAULT 4, created_at INTEGER)''')
        c.execute('''CREATE TABLE IF NOT EXISTS cloud_saves (
        player_id TEXT, game_id TEXT, save_b64 TEXT, updated_at INTEGER,
        PRIMARY KEY (player_id, game_id))''')
    c.execute('''CREATE TABLE IF NOT EXISTS streetpass_box (
        id INTEGER PRIMARY KEY AUTOINCREMENT, sender_id TEXT, mii_name TEXT,
        payload_b64 TEXT, created_at INTEGER)''')
    conn.commit()
    conn.close()

def generate_friend_code(pid: str) -> str:
    d = str(abs(hash(pid)))[:12].ljust(12, '0')
    return f"{d[0:4]}-{d[4:8]}-{d[8:12]}"

def udp_relay_worker():
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.bind(("0.0.0.0", UDP_RELAY_PORT))
    peers = {}
    while True:
        try:
            data, addr = sock.recvfrom(4096)
            now = time.time()
            peers[addr] = now
            for p in [k for k, ts in peers.items() if now - ts > 30]:
                del peers[p]
            for peer_addr in list(peers.keys()):
                if peer_addr != addr:
                    sock.sendto(data, peer_addr)
        except Exception:
            pass

class MasterHandler(BaseHTTPRequestHandler):
    def _json(self, code: int, payload: dict):
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(json.dumps(payload, ensure_ascii=False).encode("utf-8"))

    def do_GET(self):
        conn = sqlite3.connect(DB_PATH)
        c = conn.cursor()
        if self.path == "/" or self.path == "/index.html":
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.end_headers()
            self.wfile.write(DASHBOARD_HTML.encode("utf-8"))
            conn.close()
            return
        if self.path == "/api/status":
            c.execute("SELECT COUNT(*) FROM players")
            tp = c.fetchone()[0]
            c.execute("SELECT COUNT(*) FROM rooms")
            ar = c.fetchone()[0]
            self._json(200, {"server": "PrettaDS Master", "consoles": ["GBA", "DS", "DSi", "3DS"], "players": tp, "rooms": ar, "udp_port": UDP_RELAY_PORT})
        elif self.path.startswith("/api/rooms"):
            c.execute("SELECT room_id, console, game_title, host_ip, udp_port, players_count, max_players FROM rooms")
            rows = [{"room_id": r[0], "console": r[1], "game": r[2], "ip": r[3], "port": r[4], "players": r[5], "max": r[6]} for r in c.fetchall()]
            self._json(200, {"rooms": rows})
        elif self.path.startswith("/api/players"):
            c.execute("SELECT nickname, friend_code, favorite_console, total_playtime_sec FROM players ORDER BY last_seen DESC LIMIT 100")
            rows = [{"nickname": r[0], "friend_code": r[1], "console": r[2], "playtime": r[3]} for r in c.fetchall()]
            self._json(200, {"players": rows})
        else:
            self._json(404, {"error": "Not found"})
        conn.close()

    def do_POST(self):
        ln = int(self.headers.get("Content-Length", 0))
        body = json.loads(self.rfile.read(ln).decode("utf-8")) if ln > 0 else {}
        conn = sqlite3.connect(DB_PATH)
        c = conn.cursor()
        now = int(time.time())
        if self.path == "/api/register":
            pid = body.get("player_id") or str(uuid.uuid4())
            nick = str(body.get("nickname", "JugadorPretta"))[:20]
            con = str(body.get("console", "3DS")).upper()
            fc = generate_friend_code(pid)
            c.execute("INSERT INTO players VALUES (?,?,?,?,0,?) ON CONFLICT(player_id) DO UPDATE SET nickname=excluded.nickname, favorite_console=excluded.favorite_console, last_seen=excluded.last_seen", (pid, nick, fc, con, now))
            conn.commit()
            self._json(200, {"ok": True, "player_id": pid, "nickname": nick, "friend_code": fc})
        elif self.path == "/api/rooms/create":
            rid = str(uuid.uuid4())[:8].upper()
            con = str(body.get("console", "DS")).upper()
            game = str(body.get("game_title", "Sala PrettaDS"))[:60]
            hid = str(body.get("player_id", "anon"))
            hip = self.client_address[0]
            mx = int(body.get("max_players", 4))
            c.execute("INSERT INTO rooms VALUES (?,?,?,?,?,?,1,?,?)", (rid, con, game, hid, hip, UDP_RELAY_PORT, mx, now))
            conn.commit()
            self._json(200, {"ok": True, "room_id": rid, "udp_relay_port": UDP_RELAY_PORT})
                elif self.path == "/api/saves/sync":
            pid = str(body.get("player_id", "anon"))
            gid = str(body.get("game_id", "default"))
            b64 = str(body.get("save_b64", ""))
            c.execute("INSERT INTO cloud_saves VALUES (?,?,?,?) ON CONFLICT(player_id,game_id) DO UPDATE SET save_b64=excluded.save_b64, updated_at=excluded.updated_at", (pid, gid, b64, now))
            conn.commit()
            self._json(200, {"ok": True, "synced": gid})
        elif self.path == "/api/streetpass/exchange":
            sid = str(body.get("player_id", "anon"))
            mii = str(body.get("mii_name", "MiiPretta"))
            pb64 = str(body.get("payload_b64", ""))
            c.execute("INSERT INTO streetpass_box (sender_id, mii_name, payload_b64, created_at) VALUES (?,?,?,?)", (sid, mii, pb64, now))
            c.execute("SELECT sender_id, mii_name, payload_b64 FROM streetpass_box WHERE sender_id != ? ORDER BY id DESC LIMIT 5", (sid,))
            hits = [{"sender": r[0], "mii": r[1], "payload_b64": r[2]} for r in c.fetchall()]
            conn.commit()
            self._json(200, {"ok": True, "streetpass_hits": hits})
        else:
            self._json(404, {"error": "Invalid POST"})
        conn.close()

if __name__ == "__main__":
    init_db()
    threading.Thread(target=udp_relay_worker, daemon=True).start()
    print(f"PrettaDS Master Server activo en HTTP {HTTP_PORT} / UDP {UDP_RELAY_PORT}")
    HTTPServer(("0.0.0.0", HTTP_PORT), MasterHandler).serve_forever()
