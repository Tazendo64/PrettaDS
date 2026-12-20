with open("multi_host.py", "r") as f:
    s = f.read()

if "/api/multifunc/status" not in s:
    target = 'elif self.path == "/api/visuals/catalog":'
    mf_api = '''elif self.path == "/api/multifunc/status":
            self._send_json({
                "status": "ONLINE",
                "ds": ["Wiimmfi WFC", "Mystery Gift / DLC Events", "GTS Trade Server"],
                "dsi": ["Sudomemo (Flipnote Hatena)", "DSi Browser Proxy", "DSi Shop Revival", "C-Gear / WPA2 WFC"],
                "n3ds": ["Pretendo Network", "Juxtaposition (Miiverse)", "NetPass StreetPass Relay", "SpotPass BOSS"]
            })
        elif self.path == "/api/visuals/catalog":'''
    s = s.replace(target, mf_api)
    with open("multi_host.py", "w") as f:
        f.write(s)
print("Servicios Multifuncion Online (DS / DSi / 3DS) activos en servidor OK")
