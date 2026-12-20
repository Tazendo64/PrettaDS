with open("nexus_master_server.py", "r") as f:
    s = f.read()

if "achievements_unlocked" not in s:
    s = s.replace(
        'conn.execute("CREATE TABLE IF NOT EXISTS migrations (filename TEXT PRIMARY KEY, size INTEGER, ts REAL)")',
        'conn.execute("CREATE TABLE IF NOT EXISTS migrations (filename TEXT PRIMARY KEY, size INTEGER, ts REAL)")\n'
        '    conn.execute("CREATE TABLE IF NOT EXISTS achievements_unlocked (id TEXT PRIMARY KEY, game TEXT, title TEXT, points INTEGER, hardcore INTEGER, ts REAL)")'
    )

    ra_route = '''        elif p.path == "/api/ra/sync":
            user = qs.get("user", ["Jugador"])[0]
            game = qs.get("game", ["GBA/DS"])[0]
            ach = qs.get("title", ["Primera Partida Iniciada"])[0]
            pts = int(qs.get("pts", ["10"])[0])
            hc = int(qs.get("hc", ["0"])[0])
            aid = f"{game}_{ach}"
            with db_lock:
                conn = sqlite3.connect(DB_PATH)
                conn.execute("INSERT OR IGNORE INTO achievements_unlocked VALUES (?, ?, ?, ?, ?, ?)", (aid, game, ach, pts, hc, time.time()))
                total = conn.execute("SELECT COALESCE(SUM(points), 0) FROM achievements_unlocked").fetchone()[0]
                conn.commit()
                conn.close()
            self._json({"ok": True, "user": user, "unlocked": ach, "total_points": total})
        elif p.path == "/api/status":'''

    s = s.replace('        if p.path == "/api/status":', ra_route.replace("elif p.path ==", "if p.path =="))
    s = s.replace('if p.path == "/api/status":', 'elif p.path == "/api/status":', 1)

    with open("nexus_master_server.py", "w") as f:
        f.write(s)
print("Servidor RetroAchievements (SQLite) integrado OK")
