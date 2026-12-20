with open("nexus_master_server.py", "r") as f:
    s = f.read()

if "COMMUNITY_ROUTES" not in s:
    dns_upgrade = '''COMMUNITY_ROUTES = {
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
                ans = data[:2] + b"\\x81\\x80" + data[4:6] + b"\\x00\\x01\\x00\\x00\\x00\\x00" + data[12:] + b"\\xc0\\x0c\\x00\\x01\\x00\\x01\\x00\\x00\\x00\\x3c\\x00\\x04" + socket.inet_aton(target_ip)
                sock.sendto(ans, addr)
        except Exception:
            pass'''

    old_dns_start = s.find("def service_dns_universal():")
    old_dns_end = s.find("class NexusHttpHandler(")
    if old_dns_start != -1 and old_dns_end != -1:
        s = s[:old_dns_start] + dns_upgrade + "\n\n" + s[old_dns_end:]

    # Endpoint para cambiar de comunidad en caliente desde PrettaDS
    old_api = 'elif p.path == "/api/status":'
    new_api = '''elif p.path.startswith("/api/community/select"):
            global active_community
            net = qs.get("net", ["wiimmfi"])[0]
            if net in COMMUNITY_ROUTES:
                active_community = net
            self._json({"ok": True, "community": active_community, "ip": COMMUNITY_ROUTES.get(active_community)})
        elif p.path == "/api/status":'''
    s = s.replace(old_api, new_api)

    with open("nexus_master_server.py", "w") as f:
        f.write(s)
print("Enrutador DNS Comunitario (Wiimmfi / Kaeru / Sudomemo / Pretendo) instalado OK")
