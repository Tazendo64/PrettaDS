with open("multi_host.py", "r") as f:
    s = f.read()

if "/api/visuals/catalog" not in s:
    target = 'elif self.path == "/api/crossplay/test4":'
    vis_api = '''elif self.path == "/api/visuals/catalog":
            self._send_json({
                "visual_store": "MultiEmu Community Visuals",
                "packs": [
                    {"id": "shader_lcd_pro", "type": "shader", "name": "[Shader] Matriz LCD Retroiluminada GBA/DSi v2.1"},
                    {"id": "render_new3ds", "type": "render", "name": "[Render] Carcasas Edición Especial (GBA SP / New 3DS)"},
                    {"id": "wp_aurora_comm", "type": "wallpaper", "name": "[Wallpaper] Aurora Boreal & Estrellas 3DS HD"},
                    {"id": "wp_sunset_gba", "type": "wallpaper", "name": "[Wallpaper] Atardecer Sunset GBA / Kirby"}
                ]
            })
        elif self.path.startswith("/api/visuals/download"):
            pid = self.path.split("id=")[-1] if "id=" in self.path else "wp_aurora_comm"
            payload = f"PRETTADS_VISUAL_PACK|ID={pid}|R=35|G=85|B=145|GRID=1|STATUS=UPDATED\\n".encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/octet-stream")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            self.wfile.write(payload)
        elif self.path == "/api/crossplay/test4":'''
    s = s.replace(target, vis_api)
    with open("multi_host.py", "w") as f:
        f.write(s)
print("Servidor de actualizaciones visuales (Shaders/Renders/Wallpapers) listo OK")
