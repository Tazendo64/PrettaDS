with open("multi_host.py", "r") as f:
    s = f.read()

if "/api/amiibo/catalog" not in s:
    target = 'elif self.path == "/api/spotpass/news":'
    amiibo_api = '''elif self.path == "/api/amiibo/catalog":
            self._send_json({
                "amiibos": [
                    {"id": "0000000000000002", "name": "Mario (Virtual NFC)"},
                    {"id": "0100000000040002", "name": "Link (Virtual NFC)"},
                    {"id": "1F00000000190002", "name": "Kirby / Waddle Dee (Virtual NFC)"},
                    {"id": "19000000000C0002", "name": "Pikachu (Virtual NFC)"},
                    {"id": "0500000000060002", "name": "Samus (Virtual NFC)"},
                    {"id": "0003000000340102", "name": "Isabelle / Canela (Virtual NFC)"}
                ]
            })
        elif self.path == "/api/spotpass/news":'''
    s = s.replace(target, amiibo_api)
    with open("multi_host.py", "w") as f:
        f.write(s)
