with open("src/pretta_mascot.hpp", "r") as f:
    c = f.read()

old_icon = '''    SDL_Surface* icon = SDL_CreateRGBSurfaceWithFormatFrom(data, w, h, 32, w * 4, SDL_PIXELFORMAT_RGBA32);
    if (icon) {
        SDL_SetWindowIcon(win, icon);
        SDL_FreeSurface(icon);
    }'''

new_icon = '''    // Escalar icono a 64x64 con muestreo pixel-art para compatibilidad total con X11 / Windows / macOS
    unsigned char icon64[64 * 64 * 4];
    for (int y = 0; y < 64; ++y) {
        int sy = (y * h) / 64;
        for (int x = 0; x < 64; ++x) {
            int sx = (x * w) / 64;
            for (int k = 0; k < 4; ++k) icon64[(y * 64 + x) * 4 + k] = data[(sy * w + sx) * 4 + k];
        }
    }
    SDL_Surface* icon = SDL_CreateRGBSurfaceWithFormatFrom(icon64, 64, 64, 32, 64 * 4, SDL_PIXELFORMAT_RGBA32);
    if (icon) {
        SDL_SetWindowIcon(win, icon);
        SDL_FreeSurface(icon);
    }'''

c = c.replace(old_icon, new_icon)
with open("src/pretta_mascot.hpp", "w") as f:
    f.write(c)
print("Icono 64x64 pixel-art corregido OK")
