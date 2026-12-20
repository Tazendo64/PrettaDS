with open("nexus_master_server.py", "r") as f:
    text = f.read()

start_idx = text.find('        if path == "/":')
end_idx = text.find('        elif path in ["/ac",')

if start_idx != -1 and end_idx != -1:
    clean_root = '''        if path == "/":
            html = f"<h1>PrettaDS Master Server ONLINE</h1><p>Salas: {len(rooms)} | Bloqueados: {len(banned_peers)}</p>"
            self._html(html)
'''
    text = text[:start_idx] + clean_root + text[end_idx:]

# Asegurar que name == main tenga los guiones bajos correctos
text = text.replace('if **name** == "**main**":', 'if __name__ == "__main__":')
text = text.replace('files = sorted(os.listdir(MIGRATED_DIR)) if os.path.exists(MIGRATED_DIR) else',
                    'files = sorted(os.listdir(MIGRATED_DIR)) if os.path.exists(MIGRATED_DIR) else []')

with open("nexus_master_server.py", "w") as f:
    f.write(text)
print("nexus_master_server.py reparado OK")
