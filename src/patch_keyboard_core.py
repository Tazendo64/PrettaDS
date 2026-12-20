with open("src/libretro_loader.hpp", "r") as f:
    c = f.read()

if "keyMap" not in c:
    # 1. Definir arreglo dinamico de Scancodes SDL2 para los 12 botones principales
    c = c.replace(
        "static inline bool virtualButtons[16] = {false}, touchPressed = false;",
        "static inline bool virtualButtons[16] = {false}, touchPressed = false;\n"
        "    static inline SDL_Scancode keyMap[16] = {\n"
        "        SDL_SCANCODE_Z, SDL_SCANCODE_A, SDL_SCANCODE_RSHIFT, SDL_SCANCODE_RETURN,\n"
        "        SDL_SCANCODE_UP, SDL_SCANCODE_DOWN, SDL_SCANCODE_LEFT, SDL_SCANCODE_RIGHT,\n"
        "        SDL_SCANCODE_X, SDL_SCANCODE_S, SDL_SCANCODE_Q, SDL_SCANCODE_W,\n"
        "        SDL_SCANCODE_UNKNOWN, SDL_SCANCODE_UNKNOWN, SDL_SCANCODE_UNKNOWN, SDL_SCANCODE_UNKNOWN\n"
        "    };"
    )

    # 2. Reemplazar el switch fijo por lectura dinamica desde keyMap[id]
    old_switch = '''        switch (id) {
            case 0: p = k[SDL_SCANCODE_Z]; break; case 1: p = k[SDL_SCANCODE_A]; break;
            case 2: p = k[SDL_SCANCODE_RSHIFT]; break; case 3: p = k[SDL_SCANCODE_RETURN]; break;
            case 4: p = k[SDL_SCANCODE_UP]; break; case 5: p = k[SDL_SCANCODE_DOWN]; break;
            case 6: p = k[SDL_SCANCODE_LEFT]; break; case 7: p = k[SDL_SCANCODE_RIGHT]; break;
            case 8: p = k[SDL_SCANCODE_X]; break; case 9: p = k[SDL_SCANCODE_S]; break;
            case 10: p = k[SDL_SCANCODE_Q]; break; case 11: p = k[SDL_SCANCODE_W]; break;
        }'''

    new_switch = '''        if (id < 12 && keyMap[id] != SDL_SCANCODE_UNKNOWN) {
            p = k[keyMap[id]] != 0;
        }'''

    c = c.replace(old_switch, new_switch)
    with open("src/libretro_loader.hpp", "w") as f:
        f.write(c)

print("Mapa dinamico de teclado USB/Bluetooth integrado en libretro_loader.hpp OK")
