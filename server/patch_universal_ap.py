with open("multi_host.py", "r") as f:
    s = f.read()

if "AP_DISCOVERY_PORT" not in s:
    ap_code = '''UDP_PORT = 55435
AP_DISCOVERY_PORT = 55436
HTTP_PORT = 8080
DNS_PORT = 5353
ap_enabled = True
ap_ssid = "PrettaDS_Universal_AP"

def run_universal_ap_beacon():
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
    sock.bind(("0.0.0.0", AP_DISCOVERY_PORT))
    sock.settimeout(1.0)
    print(f"[UNIVERSAL AP] Punto de Acceso activo (GBA/DS/DSi/3DS) en UDP {AP_DISCOVERY_PORT}")
    while True:
        try:
            # Responder a busquedas de clientes cercanos (Radar AP)
            data, addr = sock.recvfrom(256)
            if data.startswith(b"DISCOVER_PRETTADS_AP"):
                reply = f"PRETTADS_AP_HERE|{ap_ssid}|{UDP_PORT}|GBA,DS,DSi,3DS".encode("utf-8")
                sock.sendto(reply, addr)
        except socket.timeout:
            # Emitir baliza periodica en red local / Hotspot
            if ap_enabled:
                try:
                    beacon = f"PRETTADS_AP_BEACON|{ap_ssid}|{UDP_PORT}|GBA,DS,DSi,3DS".encode("utf-8")
                    sock.sendto(beacon, ("255.255.255.255", AP_DISCOVERY_PORT))
                except Exception:
                    pass
        except Exception as e:
            print(f"[AP ERROR] {e}")
'''
    s = s.replace("UDP_PORT = 55435\nHTTP_PORT = 8080\nDNS_PORT = 5353", ap_code)
    s = s.replace(
        'threading.Thread(target=run_dns_server, daemon=True).start()',
        'threading.Thread(target=run_dns_server, daemon=True).start()\n    threading.Thread(target=run_universal_ap_beacon, daemon=True).start()'
    )
    with open("multi_host.py", "w") as f:
        f.write(s)
print("MultiEmu Universal AP (Beacon + Auto-Discovery) activado OK")
