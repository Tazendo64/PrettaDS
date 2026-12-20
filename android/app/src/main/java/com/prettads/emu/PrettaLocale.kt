package com.prettads.emu

import android.content.Context
import java.util.Locale

object PrettaLocale {
    val LANGUAGES = listOf(
        "AUTO" to "AUTO (SYSTEM)",
        "ES" to "ESPANOL",
        "EN" to "ENGLISH",
        "PT" to "PORTUGUES",
        "FR" to "FRANCAIS",
        "DE" to "DEUTSCH",
        "IT" to "ITALIANO",
        "JA" to "日本語 (JAPANESE)"
    )

    fun currentLangCode(ctx: Context): String {
        val saved = PrettaStore.getStr(ctx, "app_lang", "AUTO")
        if (saved != "AUTO") return saved
        return when (Locale.getDefault().language.lowercase()) {
            "es" -> "ES"
            "pt" -> "PT"
            "fr" -> "FR"
            "de" -> "DE"
            "it" -> "IT"
            "ja" -> "JA"
            else -> "EN"
        }
    }

    fun currentLangLabel(ctx: Context): String {
        val saved = PrettaStore.getStr(ctx, "app_lang", "AUTO")
        return LANGUAGES.firstOrNull { it.first == saved }?.second ?: "AUTO (SYSTEM)"
    }

    fun cycleLanguage(ctx: Context) {
        val saved = PrettaStore.getStr(ctx, "app_lang", "AUTO")
        val idx = LANGUAGES.indexOfFirst { it.first == saved }.let { if (it < 0) 0 else it }
        PrettaStore.setStr(ctx, "app_lang", LANGUAGES[(idx + 1) % LANGUAGES.size].first)
    }

    fun t(ctx: Context, key: String): String {
        val lang = currentLangCode(ctx)
        return STRINGS[lang]?.get(key) ?: STRINGS["EN"]?.get(key) ?: key
    }

    private val STRINGS: Map<String, Map<String, String>> = mapOf(
        "ES" to mapOf(
            "FAVORITES" to "FAVORITOS", "HISTORY" to "HISTORIAL", "HOST_SERVER" to "SERVIDOR HOST",
            "SELECT" to "SELECCIONAR", "DELETE" to "BORRAR", "SETTINGS" to "AJUSTES",
            "ADD_ROMS" to "+ AGREGAR ROMS", "SEARCH_IN" to "BUSCAR EN",
            "ROMS_AVAIL" to "ROM(S) DISPONIBLES // MANTEN PULSADO PARA OPCIONES",
            "BACK" to "< VOLVER", "SETTINGS_TITLE" to "AJUSTES DE PRETTADS",
            "SETTINGS_SUB" to "SISTEMA, GPU, AUDIO, IDIOMA Y SERVIDOR HOST",
            "LANG_TITLE" to "IDIOMA DE LA INTERFAZ", "LANG_SUB" to "TRADUCCION GLOBAL EN TIEMPO REAL",
            "SEC_1" to "1. SISTEMA, BIOS Y ROM HACKS", "SEC_1_SUB" to "FIRMWARE NATIVO, ARCHIVOS COMPLEMENTARIOS Y PARCHES",
            "SEC_2" to "2. GRAFICOS Y RENDIMIENTO", "SEC_2_SUB" to "MOTOR OPENGL ES 3.0, SHADERS GLSL Y RUN-AHEAD",
            "SEC_3" to "3. CONTROLES Y AUDIO", "SEC_3_SUB" to "SONIDO OPENSL ES Y MANDOS FISICOS",
            "SEC_4" to "4. RESPALDO, NUBE Y SERVIDOR HOST", "SEC_4_SUB" to "EXPORTACION .ZIP, RED LOCAL Y ACTUALIZACIONES",
            "BIOS_IMP" to "IMPORTAR BIOS Y ARCHIVOS", "BIOS_BTN" to "IMPORTAR",
            "BOOT_DS" to "MENU NATIVO NINTENDO DS", "BOOT_DSI" to "MENU NATIVO NINTENDO DSi", "BOOT_3DS" to "MENU HOME NINTENDO 3DS",
            "PATCH_ROM" to "PARCHEAR ROM HACK (.IPS/.UPS/.BPS)", "PATCH_BTN" to "PARCHEAR",
            "CORE_IMP" to "IMPORTAR NUCLEOS (.SO)", "SHADER_DEF" to "SHADER GPU POR DEFECTO",
            "TEX_HD" to "TEXTURAS PERSONALIZADAS HD", "FPS_HUD" to "CONTADOR DE FPS EN PARTIDA",
            "RUN_AHEAD" to "RUN-AHEAD (CERO LATENCIA)", "BAT_SAVE" to "MODO AHORRO DE BATERIA",
            "UI_SFX" to "EFECTOS RETRO CHIPTUNE", "SND_EN" to "AUDIO NATIVO OPENSL ES",
            "RMB_EN" to "VIBRACION HAPTICA (RUMBLE)", "TCH_VIS" to "CONTROLES TACTILES EN PANTALLA",
            "HID_PAD" to "OCULTAR TACTIL CON MANDO BLUETOOTH", "WIFI_HOST" to "SERVIDOR HOST WI-FI (8080)",
            "EXP_ZIP" to "EXPORTAR BACKUP TOTAL (.ZIP)", "IMP_ZIP" to "RESTAURAR BACKUP TOTAL (.ZIP)",
            "G_CARD" to "TARJETA DE ESTADISTICAS (GAMER CARD)", "OTA_UPD" to "ACTUALIZAR PRETTADS (OTA)",
            "ACTIVE" to "ACTIVO", "INACTIVE" to "INACTIVO",
            "PAUSE_MENU" to "II  PAUSA // MENU", "RESUME" to "REANUDAR PARTIDA",
            "SAVE_STATE" to "GUARDAR ESTADO (5 RANURAS)", "LOAD_STATE" to "CARGAR ESTADO (5 RANURAS)",
            "REWIND" to "REBOBINAR (REWIND)", "SCREENSHOT" to "CAPTURA DE PANTALLA HD", "EXIT_MENU" to "GUARDAR Y SALIR AL MENU"
        ),
        "EN" to mapOf(
            "FAVORITES" to "FAVORITES", "HISTORY" to "HISTORY", "HOST_SERVER" to "HOST SERVER",
            "SELECT" to "SELECT", "DELETE" to "DELETE", "SETTINGS" to "SETTINGS",
            "ADD_ROMS" to "+ ADD ROMS", "SEARCH_IN" to "SEARCH IN",
            "ROMS_AVAIL" to "ROM(S) AVAILABLE // LONG PRESS FOR OPTIONS",
            "BACK" to "< BACK", "SETTINGS_TITLE" to "PRETTADS SETTINGS",
            "SETTINGS_SUB" to "SYSTEM, GPU, AUDIO, LANGUAGE & HOST SERVER",
            "LANG_TITLE" to "INTERFACE LANGUAGE", "LANG_SUB" to "REAL-TIME GLOBAL TRANSLATION",
            "SEC_1" to "1. SYSTEM, BIOS & ROM HACKS", "SEC_1_SUB" to "NATIVE FIRMWARE, EXTRA FILES & PATCHER",
            "SEC_2" to "2. GRAPHICS & PERFORMANCE", "SEC_2_SUB" to "OPENGL ES 3.0 ENGINE, GLSL SHADERS & RUN-AHEAD",
            "SEC_3" to "3. CONTROLS & AUDIO", "SEC_3_SUB" to "OPENSL ES AUDIO & PHYSICAL GAMEPADS",
            "SEC_4" to "4. BACKUP, CLOUD & HOST SERVER", "SEC_4_SUB" to ".ZIP EXPORT, LOCAL NETWORK & OTA UPDATES",
            "BIOS_IMP" to "IMPORT BIOS & EXTRA FILES", "BIOS_BTN" to "IMPORT",
            "BOOT_DS" to "BOOT NINTENDO DS MENU", "BOOT_DSI" to "BOOT NINTENDO DSi MENU", "BOOT_3DS" to "BOOT NINTENDO 3DS HOME",
            "PATCH_ROM" to "PATCH ROM HACK (.IPS/.UPS/.BPS)", "PATCH_BTN" to "PATCH",
            "CORE_IMP" to "IMPORT LIBRETRO CORES (.SO)", "SHADER_DEF" to "DEFAULT GPU SHADER",
            "TEX_HD" to "CUSTOM HD TEXTURES", "FPS_HUD" to "IN-GAME FPS COUNTER",
            "RUN_AHEAD" to "RUN-AHEAD (ZERO INPUT LAG)", "BAT_SAVE" to "BATTERY SAVER MODE",
            "UI_SFX" to "RETRO CHIPTUNE UI SFX", "SND_EN" to "NATIVE OPENSL ES AUDIO",
            "RMB_EN" to "HAPTIC RUMBLE PAK", "TCH_VIS" to "ON-SCREEN TOUCH CONTROLS",
            "HID_PAD" to "AUTO-HIDE TOUCH WITH GAMEPAD", "WIFI_HOST" to "WI-FI HOST SERVER (8080)",
            "EXP_ZIP" to "EXPORT FULL BACKUP (.ZIP)", "IMP_ZIP" to "RESTORE FULL BACKUP (.ZIP)",
            "G_CARD" to "PLAYER STATS (GAMER CARD)", "OTA_UPD" to "UPDATE PRETTADS (OTA)",
            "ACTIVE" to "ACTIVE", "INACTIVE" to "OFF",
            "PAUSE_MENU" to "II  PAUSE // MENU", "RESUME" to "RESUME GAME",
            "SAVE_STATE" to "SAVE STATE (5 SLOTS)", "LOAD_STATE" to "LOAD STATE (5 SLOTS)",
            "REWIND" to "REWIND LAST SECONDS", "SCREENSHOT" to "HD SCREENSHOT (GALLERY)", "EXIT_MENU" to "SAVE & EXIT TO MENU"
        ),
        "PT" to mapOf(
            "FAVORITES" to "FAVORITOS", "HISTORY" to "HISTORICO", "HOST_SERVER" to "SERVIDOR HOST",
            "SELECT" to "SELECIONAR", "DELETE" to "EXCLUIR", "SETTINGS" to "AJUSTES",
            "ADD_ROMS" to "+ ADICIONAR ROMS", "SEARCH_IN" to "BUSCAR EM",
            "ROMS_AVAIL" to "ROM(S) DISPONIVEIS // SEGURE PARA OPCOES",
            "BACK" to "< VOLTAR", "SETTINGS_TITLE" to "CONFIGURACOES PRETTADS",
            "SETTINGS_SUB" to "SISTEMA, GPU, AUDIO, IDIOMA E SERVIDOR HOST",
            "LANG_TITLE" to "IDIOMA DA INTERFACE", "LANG_SUB" to "TRADUCAO GLOBAL EM TEMPO REAL",
            "SEC_1" to "1. SISTEMA, BIOS E ROM HACKS", "SEC_1_SUB" to "FIRMWARE NATIVO E PATCHER",
            "SEC_2" to "2. GRAFICOS E DESEMPENHO", "SEC_2_SUB" to "OPENGL ES 3.0, SHADERS E RUN-AHEAD",
            "SEC_3" to "3. CONTROLES E AUDIO", "SEC_3_SUB" to "AUDIO OPENSL ES E CONTROLES FISICOS",
            "SEC_4" to "4. BACKUP, NUVEM E SERVIDOR HOST", "SEC_4_SUB" to "BACKUP .ZIP E REDE LOCAL",
            "BIOS_IMP" to "IMPORTAR BIOS E ARQUIVOS", "BIOS_BTN" to "IMPORTAR",
            "BOOT_DS" to "MENU NATIVO NINTENDO DS", "BOOT_DSI" to "MENU NATIVO NINTENDO DSi", "BOOT_3DS" to "MENU HOME NINTENDO 3DS",
            "PATCH_ROM" to "APLICAR PATCH ROM HACK", "PATCH_BTN" to "PATCH",
            "CORE_IMP" to "IMPORTAR NUCLEOS (.SO)", "SHADER_DEF" to "SHADER GPU PADRAO",
            "TEX_HD" to "TEXTURAS HD PERSONALIZADAS", "FPS_HUD" to "CONTADOR DE FPS",
            "RUN_AHEAD" to "RUN-AHEAD (ZERO ATRASO)", "BAT_SAVE" to "MODO ECONOMIA DE BATERIA",
            "UI_SFX" to "EFEITOS SONOROS RETRO", "SND_EN" to "AUDIO NATIVO OPENSL ES",
            "RMB_EN" to "VIBRACAO RUMBLE PAK", "TCH_VIS" to "CONTROLES NA TELA",
            "HID_PAD" to "OCULTAR TOQUE COM CONTROLE", "WIFI_HOST" to "SERVIDOR HOST WI-FI (8080)",
            "EXP_ZIP" to "EXPORTAR BACKUP (.ZIP)", "IMP_ZIP" to "RESTAURAR BACKUP (.ZIP)",
            "G_CARD" to "ESTATISTICAS (GAMER CARD)", "OTA_UPD" to "ATUALIZAR PRETTADS (OTA)",
            "ACTIVE" to "ATIVO", "INACTIVE" to "INATIVO",
            "PAUSE_MENU" to "II  PAUSA // MENU", "RESUME" to "RETOMAR JOGO",
            "SAVE_STATE" to "SALVAR ESTADO (5 SLOTS)", "LOAD_STATE" to "CARREGAR ESTADO (5 SLOTS)",
            "REWIND" to "RETROCEDER (REWIND)", "SCREENSHOT" to "CAPTURA DE TELA HD", "EXIT_MENU" to "SALVAR E SAIR AO MENU"
        ),
        "FR" to mapOf(
            "FAVORITES" to "FAVORIS", "HISTORY" to "HISTORIQUE", "HOST_SERVER" to "SERVEUR HOTE",
            "SELECT" to "CHOISIR", "DELETE" to "SUPPRIMER", "SETTINGS" to "PARAMETRES",
            "ADD_ROMS" to "+ AJOUTER ROMS", "SEARCH_IN" to "RECHERCHER DANS",
            "ROMS_AVAIL" to "ROM(S) DISPONIBLES // APPUI LONG POUR OPTIONS",
            "BACK" to "< RETOUR", "SETTINGS_TITLE" to "PARAMETRES PRETTADS",
            "SETTINGS_SUB" to "SYSTEME, GPU, AUDIO, LANGUE ET SERVEUR",
            "LANG_TITLE" to "LANGUE DE L INTERFACE", "LANG_SUB" to "TRADUCTION EN TEMPS REEL",
            "SEC_1" to "1. SYSTEME, BIOS ET ROM HACKS", "SEC_1_SUB" to "FIRMWARE NATIF ET PATCHER",
            "SEC_2" to "2. GRAPHIQUES ET PERFORMANCE", "SEC_2_SUB" to "OPENGL ES 3.0, SHADERS ET RUN-AHEAD",
            "SEC_3" to "3. CONTROLES ET AUDIO", "SEC_3_SUB" to "AUDIO OPENSL ES ET MANETTES",
            "SEC_4" to "4. SAUVEGARDE ET SERVEUR HOTE", "SEC_4_SUB" to "EXPORT .ZIP ET RESEAU LOCAL",
            "BIOS_IMP" to "IMPORTER BIOS ET FICHIERS", "BIOS_BTN" to "IMPORTER",
            "BOOT_DS" to "MENU NATIF NINTENDO DS", "BOOT_DSI" to "MENU NATIF NINTENDO DSi", "BOOT_3DS" to "MENU HOME NINTENDO 3DS",
            "PATCH_ROM" to "PATCHER ROM HACK", "PATCH_BTN" to "PATCHER",
            "CORE_IMP" to "IMPORTER NOYAUX (.SO)", "SHADER_DEF" to "SHADER GPU PAR DEFAUT",
            "TEX_HD" to "TEXTURES HD PERSONNALISEES", "FPS_HUD" to "COMPTEUR FPS EN JEU",
            "RUN_AHEAD" to "RUN-AHEAD (ZERO LATENCE)", "BAT_SAVE" to "MODE ECONOMIE BATTERIE",
            "UI_SFX" to "SONS RETRO CHIPTUNE", "SND_EN" to "AUDIO NATIF OPENSL ES",
            "RMB_EN" to "VIBRATION RUMBLE PAK", "TCH_VIS" to "CONTROLES TACTILES",
            "HID_PAD" to "MASQUER TACTILE AVEC MANETTE", "WIFI_HOST" to "SERVEUR HOTE WI-FI (8080)",
            "EXP_ZIP" to "EXPORTER BACKUP (.ZIP)", "IMP_ZIP" to "RESTAURER BACKUP (.ZIP)",
            "G_CARD" to "STATISTIQUES (GAMER CARD)", "OTA_UPD" to "METTRE A JOUR (OTA)",
            "ACTIVE" to "ACTIF", "INACTIVE" to "INACTIF",
            "PAUSE_MENU" to "II  PAUSE // MENU", "RESUME" to "REPRENDRE LA PARTIE",
            "SAVE_STATE" to "SAUVEGARDER ETAT (5 SLOTS)", "LOAD_STATE" to "CHARGER ETAT (5 SLOTS)",
            "REWIND" to "REMBOBINER (REWIND)", "SCREENSHOT" to "CAPTURE D ECRAN HD", "EXIT_MENU" to "SAUVEGARDER ET QUITTER"
        ),
        "DE" to mapOf(
            "FAVORITES" to "FAVORITEN", "HISTORY" to "VERLAUF", "HOST_SERVER" to "HOST-SERVER",
            "SELECT" to "AUSWAHLEN", "DELETE" to "LOSCHEN", "SETTINGS" to "EINSTELLUNGEN",
            "ADD_ROMS" to "+ ROMS HINZUFUGEN", "SEARCH_IN" to "SUCHEN IN",
            "ROMS_AVAIL" to "ROM(S) VERFUGBAR // LANGE DRUCKEN FUR OPTIONEN",
            "BACK" to "< ZURUCK", "SETTINGS_TITLE" to "PRETTADS EINSTELLUNGEN",
            "SETTINGS_SUB" to "SYSTEM, GPU, AUDIO, SPRACHE & HOST",
            "LANG_TITLE" to "SPRACHE DER OBERFLACHE", "LANG_SUB" to "ECHTZEIT-UBERSETZUNG",
            "SEC_1" to "1. SYSTEM, BIOS & ROM HACKS", "SEC_1_SUB" to "FIRMWARE & PATCHER",
            "SEC_2" to "2. GRAFIK & LEISTUNG", "SEC_2_SUB" to "OPENGL ES 3.0, SHADER & RUN-AHEAD",
            "SEC_3" to "3. STEUERUNG & AUDIO", "SEC_3_SUB" to "OPENSL ES AUDIO & GAMEPADS",
            "SEC_4" to "4. BACKUP & HOST-SERVER", "SEC_4_SUB" to ".ZIP BACKUP & LOKALES NETZWERK",
            "BIOS_IMP" to "BIOS IMPORTIEREN", "BIOS_BTN" to "IMPORT",
            "BOOT_DS" to "NINTENDO DS MENU STARTEN", "BOOT_DSI" to "NINTENDO DSi MENU STARTEN", "BOOT_3DS" to "NINTENDO 3DS HOME STARTEN",
            "PATCH_ROM" to "ROM HACK PATCHEN", "PATCH_BTN" to "PATCHEN",
            "CORE_IMP" to "KERNE IMPORTIEREN (.SO)", "SHADER_DEF" to "STANDARD GPU SHADER",
            "TEX_HD" to "BENUTZERDEFINIERTE HD TEXTUREN", "FPS_HUD" to "FPS-ZAHLER IM SPIEL",
            "RUN_AHEAD" to "RUN-AHEAD (NULL LATENZ)", "BAT_SAVE" to "ENERGIESPARMODUS",
            "UI_SFX" to "RETRO CHIPTUNE TONE", "SND_EN" to "NATIVES OPENSL ES AUDIO",
            "RMB_EN" to "RUMBLE PAK VIBRATION", "TCH_VIS" to "TOUCH-STEUERUNG",
            "HID_PAD" to "TOUCH MIT GAMEPAD AUSBLENDEN", "WIFI_HOST" to "WI-FI HOST-SERVER (8080)",
            "EXP_ZIP" to "BACKUP EXPORTIEREN (.ZIP)", "IMP_ZIP" to "BACKUP WIEDERHERSTELLEN (.ZIP)",
            "G_CARD" to "SPIELERSTATISTIK (GAMER CARD)", "OTA_UPD" to "PRETTADS AKTUALISIEREN (OTA)",
            "ACTIVE" to "AKTIV", "INACTIVE" to "AUS",
            "PAUSE_MENU" to "II  PAUSE // MENU", "RESUME" to "SPIEL FORTSETZEN",
            "SAVE_STATE" to "ZUSTAND SPEICHERN (5 SLOTS)", "LOAD_STATE" to "ZUSTAND LADEN (5 SLOTS)",
            "REWIND" to "ZURUCKSPULEN (REWIND)", "SCREENSHOT" to "HD-SCREENSHOT", "EXIT_MENU" to "SPEICHERN & BEENDEN"
        ),
        "IT" to mapOf(
            "FAVORITES" to "PREFERITI", "HISTORY" to "CRONOLOGIA", "HOST_SERVER" to "SERVER HOST",
            "SELECT" to "SELEZIONA", "DELETE" to "ELIMINA", "SETTINGS" to "IMPOSTAZIONI",
            "ADD_ROMS" to "+ AGGIUNGI ROM", "SEARCH_IN" to "CERCA IN",
            "ROMS_AVAIL" to "ROM DISPONIBILI // TIENI PREMUTO PER OPZIONI",
            "BACK" to "< INDIETRO", "SETTINGS_TITLE" to "IMPOSTAZIONI PRETTADS",
            "SETTINGS_SUB" to "SISTEMA, GPU, AUDIO, LINGUA E SERVER",
            "LANG_TITLE" to "LINGUA INTERFACCIA", "LANG_SUB" to "TRADUZIONE IN TEMPO REALE",
            "SEC_1" to "1. SISTEMA, BIOS E ROM HACK", "SEC_1_SUB" to "FIRMWARE NATIVO E PATCHER",
            "SEC_2" to "2. GRAFICA E PRESTAZIONI", "SEC_2_SUB" to "OPENGL ES 3.0, SHADER E RUN-AHEAD",
            "SEC_3" to "3. CONTROLLI E AUDIO", "SEC_3_SUB" to "AUDIO OPENSL ES E GAMEPAD",
            "SEC_4" to "4. BACKUP E SERVER HOST", "SEC_4_SUB" to "ESPORTAZIONE .ZIP E RETE LOCALE",
            "BIOS_IMP" to "IMPORTA BIOS E FILE", "BIOS_BTN" to "IMPORTA",
            "BOOT_DS" to "AVVIA MENU NINTENDO DS", "BOOT_DSI" to "AVVIA MENU NINTENDO DSi", "BOOT_3DS" to "AVVIA MENU HOME 3DS",
            "PATCH_ROM" to "APPLICA PATCH ROM HACK", "PATCH_BTN" to "PATCH",
            "CORE_IMP" to "IMPORTA CORE (.SO)", "SHADER_DEF" to "SHADER GPU PREDEFINITO",
            "TEX_HD" to "TEXTURE HD PERSONALIZZATE", "FPS_HUD" to "CONTATORE FPS",
            "RUN_AHEAD" to "RUN-AHEAD (ZERO LATENZA)", "BAT_SAVE" to "RISPARMIO ENERGETICO",
            "UI_SFX" to "SUONI RETRO CHIPTUNE", "SND_EN" to "AUDIO NATIVO OPENSL ES",
            "RMB_EN" to "VIBRAZIONE RUMBLE PAK", "TCH_VIS" to "CONTROLLI SU SCHERMO",
            "HID_PAD" to "NASCONDI TOUCH CON GAMEPAD", "WIFI_HOST" to "SERVER HOST WI-FI (8080)",
            "EXP_ZIP" to "ESPORTA BACKUP (.ZIP)", "IMP_ZIP" to "RIPRISTINA BACKUP (.ZIP)",
            "G_CARD" to "STATISTICHE (GAMER CARD)", "OTA_UPD" to "AGGIORNA PRETTADS (OTA)",
            "ACTIVE" to "ATTIVO", "INACTIVE" to "SPENTO",
            "PAUSE_MENU" to "II  PAUSA // MENU", "RESUME" to "RIPRENDI PARTITA",
            "SAVE_STATE" to "SALVA STATO (5 SLOT)", "LOAD_STATE" to "CARICA STATO (5 SLOT)",
            "REWIND" to "RIAVVOLGI (REWIND)", "SCREENSHOT" to "SCHERMATA HD", "EXIT_MENU" to "SALVA ED ESCI AL MENU"
        ),
        "JA" to mapOf(
            "FAVORITES" to "お気に入り", "HISTORY" to "履歴", "HOST_SERVER" to "ホストサーバー",
            "SELECT" to "選択", "DELETE" to "削除", "SETTINGS" to "設定",
            "ADD_ROMS" to "+ ROMを追加", "SEARCH_IN" to "検索:",
            "ROMS_AVAIL" to "本のROM // 長押しでオプション表示",
            "BACK" to "< 戻る", "SETTINGS_TITLE" to "PRETTADS 設定",
            "SETTINGS_SUB" to "システム・GPU・オーディオ・言語・ホスト",
            "LANG_TITLE" to "表示言語 (LANGUAGE)", "LANG_SUB" to "リアルタイム多言語切り替え",
            "SEC_1" to "1. システム・BIOS・ROMハック", "SEC_1_SUB" to "本体ファームウェアとパッチ適用",
            "SEC_2" to "2. グラフィック・パフォーマンス", "SEC_2_SUB" to "OPENGL ES 3.0・シェーダー・RUN-AHEAD",
            "SEC_3" to "3. コントローラー・オーディオ", "SEC_3_SUB" to "OPENSL ES サウンド・外部パッド",
            "SEC_4" to "4. バックアップ・クラウド・ホスト", "SEC_4_SUB" to ".ZIP保存・ローカル通信・更新",
            "BIOS_IMP" to "BIOS・システムファイル読込", "BIOS_BTN" to "読込",
            "BOOT_DS" to "ニンテンドーDS 本体メニュー起動", "BOOT_DSI" to "ニンテンドーDSi 本体メニュー起動", "BOOT_3DS" to "ニンテンドー3DS HOME起動",
            "PATCH_ROM" to "ROMハックパッチ適用 (.IPS/.UPS/.BPS)", "PATCH_BTN" to "適用",
            "CORE_IMP" to "外部コア読込 (.SO)", "SHADER_DEF" to "標準GPUシェーダー",
            "TEX_HD" to "カスタムHDテクスチャ", "FPS_HUD" to "FPSカウンター表示",
            "RUN_AHEAD" to "RUN-AHEAD (超低遅延モード)", "BAT_SAVE" to "省電力・発熱抑制モード",
            "UI_SFX" to "レトロ効果音 (CHIPTUNE)", "SND_EN" to "OPENSL ES 高音質オーディオ",
            "RMB_EN" to "振動機能 (RUMBLE PAK)", "TCH_VIS" to "画面タッチボタン表示",
            "HID_PAD" to "パッド接続時にタッチ非表示", "WIFI_HOST" to "WI-FI ホストサーバー (8080)",
            "EXP_ZIP" to "全データバックアップ (.ZIP出力)", "IMP_ZIP" to "バックアップ復元 (.ZIP読込)",
            "G_CARD" to "プレイヤー統計 (GAMER CARD)", "OTA_UPD" to "アップデート確認 (OTA)",
            "ACTIVE" to "オン", "INACTIVE" to "オフ",
            "PAUSE_MENU" to "II  ポーズ // メニュー", "RESUME" to "ゲームに戻る",
            "SAVE_STATE" to "ステートセーブ (5スロット)", "LOAD_STATE" to "ステートロード (5スロット)",
            "REWIND" to "巻き戻し (REWIND)", "SCREENSHOT" to "HDスクリーンショット保存", "EXIT_MENU" to "セーブしてメニューへ戻る"
        )
    )
}
