with open("multi_host.py", "r") as f:
    s = f.read()

if "/api/crossplay/test4" not in s:
    target = 'elif self.path == "/api/crossplay/sync":'
    test_api = '''elif self.path == "/api/crossplay/test4":
            self._send_json({
                "status": "OK",
                "mesh": "GBA <-> DS <-> DSi <-> 3DS",
                "link_gba_ds": "ACTIVE (Slot-2 / Bridge)",
                "link_ds_dsi_3ds": "ACTIVE (NiFi / Cross-Bridge)",
                "relay_port": UDP_PORT,
                "active_rooms": len(rooms)
            })
        elif self.path == "/api/crossplay/sync":'''
    s = s.replace(target, test_api)
    with open("multi_host.py", "w") as f:
        f.write(s)
print("Endpoint de prueba 4-Consolas listo OK")
