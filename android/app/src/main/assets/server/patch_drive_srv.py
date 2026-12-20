with open("multi_host.py", "r") as f:
    s = f.read()

if "/api/import/drive" not in s:
    drive_fn = '''import re
import urllib.parse

def download_from_google_drive(drive_url, filename):
    # Extraer el File ID desde cualquier formato de enlace de Google Drive
    m = re.search(r"/d/([a-zA-Z0-9_-]+)", drive_url)
    if not m:
        m = re.search(r"id=([a-zA-Z0-9_-]+)", drive_url)
    file_id = m.group(1) if m else drive_url.strip()
    if not file_id:
        return False, "Enlace o ID de Drive invalido"

    dl_url = f"https://google.com{file_id}&export=download&confirm=t"
    dest_path = f"/data/data/com.termux/files/home/PrettaDS/roms/{filename}"
    try:
        req = urllib.request.Request(dl_url, headers={"User-Agent": "Mozilla/5.0"})
        with urllib.request.urlopen(req, timeout=30) as resp:
            data = resp.read()
            if len(data) < 256 and b"<html" in data.lower():
                return False, "Verifica que el archivo en Drive este como 'Cualquier persona con el enlace'"
            with open(dest_path, "wb") as out:
                out.write(data)
            return True, f"Descargado desde Drive: {filename} ({len(data)//1024} KB)"
    except Exception as e:
        return False, f"Error Drive: {e}"

class EshopHandler(BaseHTTPRequestHandler):'''

    s = s.replace("class EshopHandler(BaseHTTPRequestHandler):", drive_fn)

    route_drive = '''        elif self.path.startswith("/api/import/drive"):
            qs = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
            url_param = qs.get("url", [""])[0]
            name_param = qs.get("name", ["rom_drive.bin"])[0].replace("/", "_")
            ok, msg = download_from_google_drive(url_param, name_param)
            self._send_json({"ok": ok, "message": msg})
        elif self.path == "/api/revival/unlock":'''

    s = s.replace('        elif self.path == "/api/revival/unlock":', route_drive)
    with open("multi_host.py", "w") as f:
        f.write(s)
print("Importador desde Google Drive activado en multi_host.py OK")
