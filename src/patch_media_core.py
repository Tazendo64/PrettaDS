with open("src/libretro_loader.hpp", "r") as f:
    c = f.read()

if "g_masterVol" not in c:
    # 1. Variables estaticas para Volumen Maestro, Mute, Refuerzo de Graves y Texturas HD
    c = c.replace(
        "static inline int hdScaleFactor = 2;",
        "static inline int hdScaleFactor = 2;\n"
        "    static inline bool customTexturesOn = true, audioMute = false, audioBassBoost = false;\n"
        "    static inline float g_masterVol = 1.0f;\n"
        "    static inline int16_t lowPassPrevL = 0, lowPassPrevR = 0;"
    )

    # 2. Procesador de audio en tiempo real (Volumen + Mute + Refuerzo de Graves)
    old_audio = '''    static size_t AudioBatchCallback(const int16_t* d, size_t f) {
        if (audioDev && f > 0 && SDL_GetQueuedAudioSize(audioDev) < 16384) SDL_QueueAudio(audioDev, d, f * 4);
        return f;
    }'''

    new_audio = '''    static size_t AudioBatchCallback(const int16_t* d, size_t f) {
        if (!audioDev || f == 0 || audioMute) return f;
        if (SDL_GetQueuedAudioSize(audioDev) >= 16384) return f;
        static std::vector<int16_t> mixBuf;
        mixBuf.resize(f * 2);
        for (size_t i = 0; i < f; ++i) {
            float l = (float)d[i * 2];
            float r = (float)d[i * 2 + 1];
            if (audioBassBoost) {
                lowPassPrevL = (int16_t)(lowPassPrevL * 0.75f + l * 0.25f);
                lowPassPrevR = (int16_t)(lowPassPrevR * 0.75f + r * 0.25f);
                l += lowPassPrevL * 0.45f;
                r += lowPassPrevR * 0.45f;
            }
            l *= g_masterVol;
            r *= g_masterVol;
            if (l > 32767.0f) l = 32767.0f; else if (l < -32768.0f) l = -32768.0f;
            if (r > 32767.0f) r = 32767.0f; else if (r < -32768.0f) r = -32768.0f;
            mixBuf[i * 2] = (int16_t)l;
            mixBuf[i * 2 + 1] = (int16_t)r;
        }
        SDL_QueueAudio(audioDev, mixBuf.data(), f * 4);
        return f;
    }'''
    c = c.replace(old_audio, new_audio)

    # 3. Activar custom_textures en Citra/Azahar y melonDS
    old_var = 'if (k.find("mic_input") != std::string::npos) { var->value = micBlowActive ? "blow" : "silence"; return true; }'
    new_var = '''if (k.find("mic_input") != std::string::npos) { var->value = micBlowActive ? "blow" : "silence"; return true; }
            if (k.find("custom_textures") != std::string::npos) { var->value = customTexturesOn ? "enabled" : "disabled"; return true; }'''
    c = c.replace(old_var, new_var)

    with open("src/libretro_loader.hpp", "w") as f:
        f.write(c)

print("Mezclador de Audio PCM y Texturas HD integrados en libretro_loader.hpp OK")
