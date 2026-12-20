with open("multi_host.py", "r") as f:
    s = f.read()

if "do_POST" not in s:
    post_handler = '''    def do_POST(self):
        if self.path.startswith("/api/migrate/upload"):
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

    def do_GET(self):'''
    s = s.replace("    def do_GET(self):", post_handler)

    get_migrate = '''        elif self.path == "/api/migrate/latest":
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
        elif self.path == "/api/status":'''
    s = s.replace('        if self.path == "/api/status":', get_migrate.replace("elif self.path ==", "if self.path =="))
    s = s.replace('if self.path == "/api/status":', 'elif self.path == "/api/status":', 1)

    with open("multi_host.py", "w") as f:
        f.write(s)
print("Puente de Migracion Wi-Fi agregado a multi_host.py OK")
