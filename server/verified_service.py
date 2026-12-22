import time, threading, secrets

# Simple verified-session registry (real, practical; not a full authoritative game-state server)
# Purpose: anti-caida (rejoin by token) + verified room constraints (same rom hash, no cheat flags).

lock = threading.Lock()
sessions = {}  # token -> session
rooms = {}     # roomCode -> {hostToken, romHash, created, lastSeen, members:set}

TTL = 120


def _now():
    return time.time()


def cleanup():
    now = _now()
    with lock:
        dead = [t for t,s in sessions.items() if now - s['lastSeen'] > TTL]
        for t in dead:
            s = sessions.pop(t, None)
            if not s: continue
            r = rooms.get(s['room'])
            if r:
                r['members'].discard(t)
                if not r['members']:
                    rooms.pop(s['room'], None)
        # empty rooms
        for code in list(rooms.keys()):
            if not rooms[code]['members']:
                rooms.pop(code, None)


def register(room, nick, rom_hash, want_verified=True):
    cleanup()
    token = secrets.token_hex(8)
    now = _now()
    with lock:
        r = rooms.get(room)
        if not r:
            r = {'hostToken': token, 'romHash': rom_hash, 'created': now, 'lastSeen': now, 'members': set(), 'verified': bool(want_verified)}
            rooms[room] = r
        # verified room enforces same rom hash
        if r.get('verified') and r.get('romHash') and rom_hash and r['romHash'] != rom_hash:
            return {'ok': False, 'error': 'ROM_HASH_MISMATCH', 'room': room}
        s = {'token': token, 'room': room, 'nick': nick, 'romHash': rom_hash, 'created': now, 'lastSeen': now, 'verified': bool(r.get('verified'))}
        sessions[token] = s
        r['members'].add(token)
        r['lastSeen'] = now
        return {'ok': True, 'token': token, 'room': room, 'verified': s['verified'], 'host': r['hostToken'] == token, 'members': len(r['members'])}


def heartbeat(token, room=None, rom_hash=None):
    cleanup()
    now = _now()
    with lock:
        s = sessions.get(token)
        if not s:
            return {'ok': False, 'error': 'SESSION_EXPIRED'}
        if room and s['room'] != room:
            return {'ok': False, 'error': 'ROOM_MISMATCH'}
        r = rooms.get(s['room'])
        if not r:
            return {'ok': False, 'error': 'ROOM_GONE'}
        if r.get('verified') and r.get('romHash') and rom_hash and r['romHash'] != rom_hash:
            return {'ok': False, 'error': 'ROM_HASH_MISMATCH'}
        s['lastSeen'] = now
        r['lastSeen'] = now
        return {'ok': True, 'room': s['room'], 'verified': s['verified'], 'members': len(r['members']), 'ttl': TTL}


def leave(token):
    with lock:
        s = sessions.pop(token, None)
        if not s:
            return {'ok': True}
        r = rooms.get(s['room'])
        if r:
            r['members'].discard(token)
            if not r['members']:
                rooms.pop(s['room'], None)
            elif r.get('hostToken') == token and r['members']:
                r['hostToken'] = next(iter(r['members']))
        return {'ok': True}


def status():
    cleanup()
    with lock:
        return {
            'ok': True,
            'rooms': len(rooms),
            'sessions': len(sessions),
            'detail': [
                {'room': code, 'members': len(r['members']), 'verified': r.get('verified', False), 'romHash': r.get('romHash', 0)}
                for code, r in rooms.items()
            ]
        }
