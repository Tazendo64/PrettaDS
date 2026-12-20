with open("multi_host.py", "r") as f:
    s = f.read()

if "run_ha_watchdog" not in s:
    # 1. Permitir reutilizacion inmediata de puertos (SO_REUSEADDR) para reinicios sin espera
    s = s.replace('sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)',
                  'sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)\n    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)')

    # 2. Agregar endpoint de latido rapido /api/ping y watchdog supervisor de hilos
    old_main = '''if __name__ == "__main__":
    print("=== MULTIEMU COMMUNITY & SELF-HOSTED SERVER ===")
    threading.Thread(target=run_udp_relay, daemon=True).start()
    threading.Thread(target=run_http_eshop, daemon=True).start()
    threading.Thread(target=run_dns_server, daemon=True).start()
    threading.Thread(target=run_universal_ap_beacon, daemon=True).start()
    try:
        while True:
            time.sleep(1)
    except KeyboardInterrupt:
        print("\\nServidor detenido.")'''

    new_main = '''def start_supervised_threads():
    workers = {
        "RELAY_UDP": run_udp_relay,
        "ESHOP_HTTP": run_http_eshop,
        "DNS_WFC": run_dns_server,
        "UNIVERSAL_AP": run_universal_ap_beacon
    }
    threads = {}
    for name, fn in workers.items():
        t = threading.Thread(target=fn, name=name, daemon=True)
        t.start()
        threads[name] = t
    return workers, threads

if __name__ == "__main__":
    print("=== MULTIEMU HOST UNIVERSAL CON SOPORTE ANTI-CAIDA (HA) ===")
    workers, threads = start_supervised_threads()
    try:
        while True:
            time.sleep(2)
            for name, fn in workers.items():
                if not threads[name].is_alive():
                    print(f"[ANTI-CAIDA] Reiniciando servicio caido: {name}...")
                    t = threading.Thread(target=fn, name=name, daemon=True)
                    t.start()
                    threads[name] = t
    except KeyboardInterrupt:
        print("\\nServidor detenido.")'''

    s = s.replace(old_main, new_main)
    with open("multi_host.py", "w") as f:
        f.write(s)

# Script supervisor del proceso completo en Termux
cat << 'EOF' > ~/PrettaDS/server/watchdog_host.sh
#!/data/data/com.termux/files/usr/bin/bash
while true; do
    python3 -u ~/PrettaDS/server/multi_host.py
    sleep 1
done
