with open("multi_host.py", "r") as f:
    s = f.read()

if "/ac" not in s:
    nas_routes = '''        if self.path in ["/", "/ac", "/pr", "/download", "/conntest"]:
            # Emulador oficial de respuesta NAS / Connection Test de DS, DSi y 3DS
            body = b"challenge=PRETTADS_REVIVAL_OK&locator=gamespy.com&retry=0&returncd=000&token=NDS_3DS_REVIVED_TOKEN"
            self.send_response(200)
            self.send_header("Content-Type", "text/plain")
            self.send_header("X-Organization", "Nintendo")
            self.send_header("X-Server-Time", str(int(time.time())))
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        elif self.path == "/api/revival/unlock":
            self._send_json({
                "revival": True,
                "bypassed": ["Error 20110 (WFC Shutdown)", "Error 001-0502 (Nintendo Network)", "SSL Expired Certs"],
                "unlocked_features": ["GTS & Wonder Trade", "Dream Suite / C-Gear", "SpotPass / Mystery Gift", "Online Matchmaking"]
            })
        elif self.path == "/api/multifunc/status":'''

    s = s.replace('        if self.path == "/api/multifunc/status":', nas_routes)
    s = s.replace('        elif self.path == "/api/multifunc/status":', nas_routes, 1)

    # Asegurar que el POST de /ac (autenticacion NAS de DS/DSi/3DS) tambien devuelva token valido
    old_post = '        if self.path.startswith("/api/migrate/upload"):'
    new_post = '''        if self.path in ["/ac", "/pr", "/download"]:
            body = b"returncd=000&token=PRETTADS_NAS_AUTH_VALID&datetime=20261219192000"
            self.send_response(200)
            self.send_header("Content-Type", "text/plain")
            self.send_header("X-Organization", "Nintendo")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        elif self.path.startswith("/api/migrate/upload"):'''

    s = s.replace(old_post, new_post)
    with open("multi_host.py", "w") as f:
        f.write(s)
print("Servidor NAS Revival y Bypass de Apagon Nintendo activado OK")
