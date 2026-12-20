with open("multi_host.py", "r") as f:
    s = f.read()

old_else = '''        else:
            self._send_json({"ok": True, "server": "MultiEmu Host"})'''

new_else = '''        elif self.path.startswith("/api/eshop/download"):
            tid = self.path.split("id=")[-1] if "id=" in self.path else "0004000000055D00"
            pkg_data = f"PRETTADS_ESHOP_PKG|TITLE_ID={tid}|VER=1.0|SIGNED=OK\\n".encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/octet-stream")
            self.send_header("Content-Length", str(len(pkg_data)))
            self.end_headers()
            self.wfile.write(pkg_data)
        else:
            self._send_json({"ok": True, "server": "MultiEmu Host"})'''

s = s.replace(old_else, new_else)
with open("multi_host.py", "w") as f:
    f.write(s)
