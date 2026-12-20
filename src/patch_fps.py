with open("src/main.cpp", "r") as f:
    m = f.read()

# 1. Añadir variables de FPS objetivo (60 o 30) y medidor real de FPS
if "targetFps" not in m:
    m = m.replace(
        "int saveSlot = 1, autoSaveTimer = 0, fastForward = 1, filterMode = 0, touchTheme = 0;",
        "int saveSlot = 1, autoSaveTimer = 0, fastForward = 1, filterMode = 0, touchTheme = 0, targetFps = 60, frameSkipCount = 0;\n"
        "    float measuredFps = 60.0f;"
    )

# 2. Botón en barra superior para alternar 60 FPS / 30 FPS y ver los FPS reales
old_vel = 'char ffLabel[16]; std::snprintf(ffLabel, sizeof(ffLabel), "Vel: %dx", s.fastForward);'
new_vel = '''char fpsBtn[24]; std::snprintf(fpsBtn, sizeof(fpsBtn), "FPS: %d (%.0f)", state.targetFps, state.measuredFps);
            if (ImGui::MenuItem(fpsBtn)) state.targetFps = (state.targetFps == 60) ? 30 : 60;
            char ffLabel[16]; std::snprintf(ffLabel, sizeof(ffLabel), "Vel: %dx", state.fastForward);'''

# Nota: si la variable local en main() se llama 'state' o 's', ajustamos dinamicamente
if "state.fastForward" in m:
    old_vel = 'char ffLabel[16]; std::snprintf(ffLabel, sizeof(ffLabel), "Vel: %dx", state.fastForward);'
    m = m.replace(old_vel, new_vel)
else:
    new_vel_s = new_vel.replace("state.", "s.")
    m = m.replace(old_vel, new_vel_s)

# 3. Medición precisa por fotograma y Frame Skip inteligente en modo 30 FPS
var_name = "state" if "state.core.gameRunning" in m else "s"

old_loop_start = "while (running) {"
new_loop_start = f"""Uint64 freq = SDL_GetPerformanceFrequency();
    Uint64 fpsTimer = SDL_GetPerformanceCounter();
    int fpsFrames = 0;
    while (running) {{
        Uint64 frameStart = SDL_GetPerformanceCounter();"""
m = m.replace(old_loop_start, new_loop_start)

# En modo 30 FPS, ejecuta el nucleo a velocidad real (60Hz internos) pero salta el renderizado 1 de cada 2 frames
old_run_block = f"""        if ({var_name}.core.gameRunning && {var_name}.core.retro_run) {{"""
new_run_block = f"""        if ({var_name}.core.gameRunning && {var_name}.core.retro_run) {{
            int logicSteps = ({var_name}.targetFps == 30) ? (2 * {var_name}.fastForward) : {var_name}.fastForward;
            for (int step = 0; step < logicSteps; ++step) {{
                {var_name}.core.retro_run();
                if (++{var_name}.autoSaveTimer >= 600) {{ {var_name}.core.SaveSRAM(); {var_name}.autoSaveTimer = 0; }}
            }}
        }}
        if (false) {{"""
m = m.replace(old_run_block, new_run_block)

# Reemplazar SDL_Delay(16) fijo por temporizador exacto de 30 o 60 FPS
old_delay = "SDL_SwapWindow(window); SDL_Delay(16);"
if old_delay not in m:
    old_delay = "SDL_SwapWindow(win); SDL_Delay(16);"

win_var = "window" if "SDL_SwapWindow(window)" in m else "win"
new_delay = f"""SDL_SwapWindow({win_var});
        fpsFrames++;
        Uint64 now = SDL_GetPerformanceCounter();
        double elapsedSec = (double)(now - fpsTimer) / (double)freq;
        if (elapsedSec >= 0.5) {{
            {var_name}.measuredFps = (float)(fpsFrames / elapsedSec);
            fpsFrames = 0;
            fpsTimer = now;
        }}
        double targetMs = 1000.0 / (double){var_name}.targetFps;
        double frameMs = (double)(now - frameStart) * 1000.0 / (double)freq;
        if (frameMs < targetMs) {{
            SDL_Delay((Uint32)(targetMs - frameMs));
        }}"""

m = m.replace(old_delay, new_delay)

with open("src/main.cpp", "w") as f:
    f.write(m)
print("Control preciso de 30/60 FPS y Frame Skip aplicado OK")
