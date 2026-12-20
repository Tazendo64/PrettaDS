with open("multi_host.py", "r") as f:
    s = f.read()

old_udp = '''rooms = {}

def run_udp_relay():'''

new_udp = '''rooms = {}
traffic_stats = {}  # { (ip, port): {"count": int, "window_start": float, "last_frame": int, "strikes": int} }
banned_peers = set()

def check_traffic_and_anticheat(data, addr):
    if addr in banned_peers:
        return False, "BANNED"
    now = time.time()
    st = traffic_stats.get(addr)
    if not st:
        st = {"count": 0, "window_start": now, "last_frame": 0, "strikes": 0}
        traffic_stats[addr] = st

    # Ley de Trafico 1: Rate Limiting (max 90 paquetes por segundo)
    if now - st["window_start"] >= 1.0:
        if st["count"] > 95:
            st["strikes"] += 1
            print(f"[TRAFFIC LAW] Flood/Speedhack detectado desde {addr} ({st['count']} pps) - Strike {st['strikes']}")
            if st["strikes"] >= 3:
                banned_peers.add(addr)
                print(f"[ANTI-CHEAT] Peer expulsado por exceso de tasa: {addr}")
                return False, "SPEEDHACK_BAN"
        st["count"] = 0
        st["window_start"] = now
    st["count"] += 1

    # Ley de Trafico 2: Control de secuencia (Anti-Replay)
    frame = int.from_bytes(data[6:10], "little")
    if frame > 0 and frame < st["last_frame"] and (st["last_frame"] - frame) < 600:
        return False, "OUT_OF_ORDER"
    st["last_frame"] = frame

    # Anti-Cheat 3: Inputs imposibles (Arriba+Abajo = 0x0030, Izq+Der = 0x00C0)
    buttons = int.from_bytes(data[10:12], "little")
    if (buttons & 0x0030) == 0x0030 or (buttons & 0x00C0) == 0x00C0:
        st["strikes"] += 1
        print(f"[ANTI-CHEAT] Input imposible (Macro/Cheat) desde {addr}: mask=0x{buttons:04X}")
        if st["strikes"] >= 3:
            banned_peers.add(addr)
        return False, "IMPOSSIBLE_INPUT"

    return True, "OK"

def run_udp_relay():'''

s = s.replace(old_udp, new_udp)

old_forward = '''                # Reenviar paquete a todos los demás jugadores en la misma sala'''
new_forward = '''                ok_pkt, reason = check_traffic_and_anticheat(data, addr)
                if not ok_pkt:
                    continue
                # Reenviar paquete a todos los demás jugadores en la misma sala'''

s = s.replace(old_forward, new_forward)
with open("multi_host.py", "w") as f:
    f.write(s)
print("Leyes de Trafico y Anti-Cheat activados en multi_host.py OK")
