import time, threading, secrets

# Verified-session registry (practical authority layer)
# - anti-caida: heartbeat + rejoin/re-register
# - verified mode: same ROM hash required, strikes on mismatch/invalid behavior
# NOTE: This is not a full authoritative gameplay simulation server.

lock = threading.Lock()
sessions = {}  # token -> session
rooms = {}     # roomCode -> room

TTL = 120
MAX_STRIKES = 3


def _now():
    return time.time()


def _room_public(room):
    return {
        'room': room['room'],
        'members': len(room['members']),
        'verified': room.get('verified', False),
        'romHash': room.get('romHash', 0),
        'hostToken': room.get('hostToken'),
        'strikes': room.get('strikes', 0),
    }


def cleanup():
    now = _now()
    with lock:
        dead = [t for t, s in sessions.items() if now - s.get('lastSeen', 0) > TTL]
        for t in dead:
            s = sessions.pop(t, None)
            if not s:
                continue
            r = rooms.get(s['room'])
            if r:
                r['members'].discard(t)
                if r.get('hostToken') == t and r['members']:
                    r['hostToken'] = next(iter(r['members']))
                if not r['members']:
                    rooms.pop(s['room'], None)
        for code in list(rooms.keys()):
            if not rooms[code]['members']:
                rooms.pop(code, None)


def _ensure_room(room, rom_hash, want_verified):
    r = rooms.get(room)
    now = _now()
    if not r:
        r = {
            'room': room,
            'hostToken': None,
            'romHash': rom_hash or 0,
            'created': now,
            'lastSeen': now,
            'members': set(),
            'verified': bool(want_verified),
            'strikes': 0,
        }
        rooms[room] = r
    # First known ROM hash locks room if missing
    if r.get('romHash', 0) == 0 and rom_hash:
        r['romHash'] = rom_hash
    return r


def register(room, nick, rom_hash, want_verified=True, old_token=None):
    cleanup()
    now = _now()
    room = (room or 'PUBLIC')[:16]
    nick = (nick or 'player')[:24]
    with lock:
        # Optional rejoin: if old token still exists, refresh it.
        if old_token and old_token in sessions:
            s = sessions[old_token]
            if s['room'] == room:
                r = rooms.get(room)
                if r and r.get('verified') and r.get('romHash') and rom_hash and r['romHash'] != rom_hash:
                    s['strikes'] = s.get('strikes', 0) + 1
                    r['strikes'] = r.get('strikes', 0) + 1
                    if s['strikes'] >= MAX_STRIKES:
                        leave_locked(old_token)
                        return {'ok': False, 'error': 'ROM_HASH_MISMATCH_KICK', 'kicked': True}
                    return {'ok': False, 'error': 'ROM_HASH_MISMATCH', 'strikes': s['strikes']}
                s['lastSeen'] = now
                s['romHash'] = rom_hash or s.get('romHash', 0)
                s['nick'] = nick
                if r:
                    r['lastSeen'] = now
                    r['members'].add(old_token)
                return {'ok': True, 'token': old_token, 'room': room, 'verified': s.get('verified', False), 'host': bool(r and r.get('hostToken') == old_token), 'members': len(r['members']) if r else 1, 'rejoined': True}

        r = _ensure_room(room, rom_hash, want_verified)
        # Verified room enforces same ROM hash.
        if r.get('verified') and r.get('romHash') and rom_hash and r['romHash'] != rom_hash:
            r['strikes'] = r.get('strikes', 0) + 1
            return {'ok': False, 'error': 'ROM_HASH_MISMATCH', 'room': room, 'kicked': False, 'strikes': r['strikes']}

        token = secrets.token_hex(8)
        s = {
            'token': token,
            'room': room,
            'nick': nick,
            'romHash': rom_hash or 0,
            'created': now,
            'lastSeen': now,
            'verified': bool(r.get('verified')),
            'strikes': 0,
        }
        sessions[token] = s
        r['members'].add(token)
        r['lastSeen'] = now
        if not r.get('hostToken'):
            r['hostToken'] = token
        return {
            'ok': True,
            'token': token,
            'room': room,
            'verified': s['verified'],
            'host': r['hostToken'] == token,
            'members': len(r['members']),
            'rules': {
                'requireSameRomHash': bool(r.get('verified')),
                'blockCheats': bool(r.get('verified')),
                'blockFastForward': bool(r.get('verified')),
                'blockStateLoad': bool(r.get('verified')),
                'serverAuthoritative': False,  # honest: session/rules authority, not full gameplay sim
            }
        }


def leave_locked(token):
    s = sessions.pop(token, None)
    if not s:
        return {'ok': True}
    r = rooms.get(s['room'])
    if r:
        r['members'].discard(token)
        if r.get('hostToken') == token and r['members']:
            r['hostToken'] = next(iter(r['members']))
        if not r['members']:
            rooms.pop(s['room'], None)
    return {'ok': True}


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

        # Strict verified rule: same ROM hash
        if r.get('verified') and r.get('romHash') and rom_hash and r['romHash'] != rom_hash:
            s['strikes'] = s.get('strikes', 0) + 1
            r['strikes'] = r.get('strikes', 0) + 1
            if s['strikes'] >= MAX_STRIKES:
                leave_locked(token)
                return {'ok': False, 'error': 'ROM_HASH_MISMATCH_KICK', 'kicked': True, 'strikes': s['strikes']}
            return {'ok': False, 'error': 'ROM_HASH_MISMATCH', 'kicked': False, 'strikes': s['strikes']}

        s['lastSeen'] = now
        r['lastSeen'] = now
        if rom_hash and not s.get('romHash'):
            s['romHash'] = rom_hash
        return {
            'ok': True,
            'room': s['room'],
            'verified': s.get('verified', False),
            'members': len(r['members']),
            'ttl': TTL,
            'host': r.get('hostToken') == token,
            'rules': {
                'requireSameRomHash': bool(r.get('verified')),
                'blockCheats': bool(r.get('verified')),
                'blockFastForward': bool(r.get('verified')),
                'blockStateLoad': bool(r.get('verified')),
                'serverAuthoritative': False,
            }
        }


def leave(token):
    cleanup()
    with lock:
        return leave_locked(token)


def status():
    cleanup()
    with lock:
        return {
            'ok': True,
            'rooms': len(rooms),
            'sessions': len(sessions),
            'detail': [_room_public(r) for r in rooms.values()]
        }
