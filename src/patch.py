with open("src/libretro_loader.hpp") as f: c = f.read()
if "virtualButtons" not in c:
    c = c.replace('customDns = "127.0.0.1";', 'customDns = "127.0.0.1";\n    static inline bool virtualButtons[16]={false}, touchPressed=false;\n    static inline int16_t touchX=0, touchY=0;')
    c = c.replace('if (port != 0 || device != 1) return 0;', 'if (port != 0) return 0;\n        if (device == 6) return id==0?touchX:(id==1?touchY:(id==2&&touchPressed?1:0));\n        if (device != 1 || id >= 16) return 0;')
    for k in ["Z","A","RSHIFT","RETURN","UP","DOWN","LEFT","RIGHT","X","S","Q","W"]:
        c = c.replace(f'keys[SDL_SCANCODE_{k}]', f'(keys[SDL_SCANCODE_{k}] || virtualButtons[id])')
    open("src/libretro_loader.hpp", "w").write(c)
