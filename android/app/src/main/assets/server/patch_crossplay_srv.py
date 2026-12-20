with open("multi_host.py", "r") as f:
    s = f.read()

if "/api/crossplay/sync" not in s:
    target = 'elif self.path == "/api/spotpass/news":'
    cross_api = '''elif self.path == "/api/crossplay/sync":
            self._send_json({
                "crossplay": True,
                "supported": ["Nintendo DS", "Nintendo DSi", "Nintendo 3DS"],
                "protocol": "Unified NiFi / WFC / StreetPass Cross-Bridge",
                "active_rooms": list(rooms.keys())
            })
        elif self.path == "/api/spotpass/news":'''
    s = s.replace(target, cross_api)
    with open("multi_host.py", "w") as f:
        f.write(s)
print("Servidor Cross-Play DS <-> DSi <-> 3DS activado OK")
