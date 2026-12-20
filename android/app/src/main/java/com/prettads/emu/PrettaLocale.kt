package com.prettads.emu

import android.content.Context
import java.util.Locale

object PrettaLocale {
    val LANGUAGES = listOf(
        "AUTO" to "AUTO (SISTEMA)",
        "ES" to "ESPANOL",
        "EN" to "ENGLISH",
        "PT" to "PORTUGUES",
        "FR" to "FRANCAIS",
        "DE" to "DEUTSCH",
        "IT" to "ITALIANO",
        "JA" to "JAPANESE (JP)"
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
        return LANGUAGES.firstOrNull { it.first == saved }?.second ?: "AUTO (SISTEMA)"
    }

    fun cycleLanguage(ctx: Context) {
        val saved = PrettaStore.getStr(ctx, "app_lang", "AUTO")
        val idx = LANGUAGES.indexOfFirst { it.first == saved }.let { if (it < 0) 0 else it }
        val next = LANGUAGES[(idx + 1) % LANGUAGES.size].first
        PrettaStore.setStr(ctx, "app_lang", next)
    }

    fun t(ctx: Context, key: String): String {
        val lang = currentLangCode(ctx)
        return STRINGS[lang]?.get(key) ?: STRINGS["EN"]?.get(key) ?: key
    }

    private val STRINGS: Map<String, Map<String, String>> = mapOf(
        "ES" to mapOf(
            "FAVORITES" to "FAVORITOS",
            "HISTORY" to "HISTORIAL",
            "HOST_SERVER" to "SERVIDOR HOST",
            "SELECT" to "SELECCIONAR",
            "DELETE" to "BORRAR",
            "SETTINGS" to "AJUSTES",
            "ADD_ROMS" to "+ AGREGAR ROMS",
            "SEARCH_IN" to "BUSCAR EN",
            "ROMS_AVAIL" to "ROM(S) DISPONIBLES // MANTEN PULSADO PARA OPCIONES",
            "BACK" to "< VOLVER",
            "SETTINGS_TITLE" to "AJUSTES DE PRETTADS",
            "SETTINGS_SUB" to "SISTEMA, GPU, AUDIO, IDIOMA Y SERVIDOR HOST",
            "LANG_TITLE" to "IDIOMA DE LA INTERFAZ",
            "LANG_SUB" to "TRADUCCION GLOBAL EN TIEMPO REAL",
            "SEC_1" to "1. SISTEMA, BIOS Y ROM HACKS",
            "SEC_2" to "2. GRAFICOS Y RENDIMIENTO",
            "SEC_3" to "3. CONTROLES Y AUDIO",
            "SEC_4" to "4. RESPALDO, NUBE Y SERVIDOR HOST",
            "ACTIVE" to "ACTIVO",
            "INACTIVE" to "INACTIVO",
            "PAUSE_MENU" to "II  PAUSA // MENU",
            "RESUME" to "REANUDAR PARTIDA",
            "SAVE_STATE" to "GUARDAR ESTADO (5 RANURAS)",
            "LOAD_STATE" to "CARGAR ESTADO (5 RANURAS)",
            "REWIND" to "REBOBINAR (REWIND)",
            "SCREENSHOT" to "CAPTURA DE PANTALLA HD",
            "EXIT_MENU" to "GUARDAR Y SALIR AL MENU"
        ),
        "EN" to mapOf(
            "FAVORITES" to "FAVORITES",
            "HISTORY" to "HISTORY",
            "HOST_SERVER" to "HOST SERVER",
            "SELECT" to "SELECT",
            "DELETE" to "DELETE",
            "SETTINGS" to "SETTINGS",
            "ADD_ROMS" to "+ ADD ROMS",
            "SEARCH_IN" to "SEARCH IN",
            "ROMS_AVAIL" to "ROM(S) AVAILABLE // LONG PRESS FOR OPTIONS",
            "BACK" to "< BACK",
            "SETTINGS_TITLE" to "PRETTADS SETTINGS",
            "SETTINGS_SUB" to "SYSTEM, GPU, AUDIO, LANGUAGE & HOST SERVER",
            "LANG_TITLE" to "INTERFACE LANGUAGE",
            "LANG_SUB" to "REAL-TIME GLOBAL TRANSLATION",
            "SEC_1" to "1. SYSTEM, BIOS & ROM HACKS",
            "SEC_2" to "2. GRAPHICS & PERFORMANCE",
            "SEC_3" to "3. CONTROLS & AUDIO",
            "SEC_4" to "4. BACKUP, CLOUD & HOST SERVER",
            "ACTIVE" to "ACTIVE",
            "INACTIVE" to "OFF",
            "PAUSE_MENU" to "II  PAUSE // MENU",
            "RESUME" to "RESUME GAME",
            "SAVE_STATE" to "SAVE STATE (5 SLOTS)",
            "LOAD_STATE" to "LOAD STATE (5 SLOTS)",
            "REWIND" to "REWIND LAST SECONDS",
            "SCREENSHOT" to "HD SCREENSHOT (GALLERY)",
            "EXIT_MENU" to "SAVE & EXIT TO MENU"
        ),
        "PT" to mapOf(
            "FAVORITES" to "FAVORITOS",
            "HISTORY" to "HISTORICO",
            "HOST_SERVER" to "SERVIDOR HOST",
            "SELECT" to "SELECIONAR",
            "DELETE" to "EXCLUIR",
            "SETTINGS" to "AJUSTES",
            "ADD_ROMS" to "+ ADICIONAR ROMS",
            "SEARCH_IN" to "BUSCAR EM",
            "ROMS_AVAIL" to "ROM(S) DISPONIVEIS // SEGURE PARA OPCOES",
            "BACK" to "< VOLTAR",
            "SETTINGS_TITLE" to "CONFIGURACOES PRETTADS",
            "SETTINGS_SUB" to "SISTEMA, GPU, AUDIO, IDIOMA E SERVIDOR HOST",
            "LANG_TITLE" to "IDIOMA DA INTERFACE",
            "LANG_SUB" to "TRADUCAO GLOBAL EM TEMPO REAL",
            "SEC_1" to "1. SISTEMA, BIOS E ROM HACKS",
            "SEC_2" to "2. GRAFICOS E DESEMPENHO",
            "SEC_3" to "3. CONTROLES E AUDIO",
            "SEC_4" to "4. BACKUP, NUVEM E SERVIDOR HOST",
            "ACTIVE" to "ATIVO",
            "INACTIVE" to "INATIVO",
            "PAUSE_MENU" to "II  PAUSA // MENU",
            "RESUME" to "RETOMAR JOGO",
            "SAVE_STATE" to "SALVAR ESTADO (5 SLOTS)",
            "LOAD_STATE" to "CARREGAR ESTADO (5 SLOTS)",
            "REWIND" to "RETROCEDER (REWIND)",
            "SCREENSHOT" to "CAPTURA DE TELA HD",
            "EXIT_MENU" to "SALVAR E SAIR AO MENU"
        ),
        "FR" to mapOf(
            "FAVORITES" to "FAVORIS",
            "HISTORY" to "HISTORIQUE",
            "HOST_SERVER" to "SERVEUR HOTE",
            "SELECT" to "CHOISIR",
            "DELETE" to "SUPPRIMER",
            "SETTINGS" to "PARAMETRES",
            "ADD_ROMS" to "+ AJOUTER ROMS",
            "SEARCH_IN" to "RECHERCHER DANS",
            "ROMS_AVAIL" to "ROM(S) DISPONIBLES // APPUI LONG POUR OPTIONS",
            "BACK" to "< RETOUR",
            "SETTINGS_TITLE" to "PARAMETRES PRETTADS",
            "SETTINGS_SUB" to "SYSTEME, GPU, AUDIO, LANGUE ET SERVEUR HOTE",
            "LANG_TITLE" to "LANGUE DE L INTERFACE",
            "LANG_SUB" to "TRADUCTION GLOBALE EN TEMPS REEL",
            "SEC_1" to "1. SYSTEME, BIOS ET ROM HACKS",
            "SEC_2" to "2. GRAPHIQUES ET PERFORMANCE",
            "SEC_3" to "3. CONTROLES ET AUDIO",
            "SEC_4" to "4. SAUVEGARDE, CLOUD ET SERVEUR HOTE",
            "ACTIVE" to "ACTIF",
            "INACTIVE" to "INACTIF",
            "PAUSE_MENU" to "II  PAUSE // MENU",
            "RESUME" to "REPRENDRE LA PARTIE",
            "SAVE_STATE" to "SAUVEGARDER ETAT (5 SLOTS)",
            "LOAD_STATE" to "CHARGER ETAT (5 SLOTS)",
            "REWIND" to "REMBOBINER (REWIND)",
            "SCREENSHOT" to "CAPTURE D ECRAN HD",
            "EXIT_MENU" to "SAUVEGARDER ET QUITTER"
        ),
        "DE" to mapOf(
            "FAVORITES" to "FAVORITEN",
            "HISTORY" to "VERLAUF",
            "HOST_SERVER" to "HOST-SERVER",
            "SELECT" to "AUSWAHLEN",
            "DELETE" to "LOSCHEN",
            "SETTINGS" to "EINSTELLUNGEN",
            "ADD_ROMS" to "+ ROMS HINZUFUGEN",
            "SEARCH_IN" to "SUCHEN IN",
            "ROMS_AVAIL" to "ROM(S) VERFUGBAR // LANGE DRUCKEN FUR OPTIONEN",
            "BACK" to "< ZURUCK",
            "SETTINGS_TITLE" to "PRETTADS EINSTELLUNGEN",
            "SETTINGS_SUB" to "SYSTEM, GPU, AUDIO, SPRACHE & HOST-SERVER",
            "LANG_TITLE" to "SPRACHE DER OBERFLACHE",
            "LANG_SUB" to "ECHTZEIT-WELTWEITE UBERSETZUNG",
            "SEC_1" to "1. SYSTEM, BIOS & ROM HACKS",
            "SEC_2" to "2. GRAFIK & LEISTUNG",
            "SEC_3" to "3. STEUERUNG & AUDIO",
            "SEC_4" to "4. BACKUP, CLOUD & HOST-SERVER",
            "ACTIVE" to "AKTIV",
            "INACTIVE" to "AUS",
            "PAUSE_MENU" to "II  PAUSE // MENU",
            "RESUME" to "SPIEL FORTSETZEN",
            "SAVE_STATE" to "ZUSTAND SPEICHERN (5 SLOTS)",
            "LOAD_STATE" to "ZUSTAND LADEN (5 SLOTS)",
            "REWIND" to "ZURUCKSPULEN (REWIND)",
            "SCREENSHOT" to "HD-SCREENSHOT",
            "EXIT_MENU" to "SPEICHERN & BEENDEN"
        ),
        "IT" to mapOf(
            "FAVORITES" to "PREFERITI",
            "HISTORY" to "CRONOLOGIA",
            "HOST_SERVER" to "SERVER HOST",
            "SELECT" to "SELEZIONA",
            "DELETE" to "ELIMINA",
            "SETTINGS" to "IMPOSTAZIONI",
            "ADD_ROMS" to "+ AGGIUNGI ROM",
            "SEARCH_IN" to "CERCA IN",
            "ROMS_AVAIL" to "ROM DISPONIBILI // TIENI PREMUTO PER OPZIONI",
            "BACK" to "< INDIETRO",
            "SETTINGS_TITLE" to "IMPOSTAZIONI PRETTADS",
            "SETTINGS_SUB" to "SISTEMA, GPU, AUDIO, LINGUA E SERVER HOST",
            "LANG_TITLE" to "LINGUA INTERFACCIA",
            "LANG_SUB" to "TRADUZIONE GLOBALE IN TEMPO REALE",
            "SEC_1" to "1. SISTEMA, BIOS E ROM HACK",
            "SEC_2" to "2. GRAFICA E PRESTAZIONI",
            "SEC_3" to "3. CONTROLLI E AUDIO",
            "SEC_4" to "4. BACKUP, CLOUD E SERVER HOST",
            "ACTIVE" to "ATTIVO",
            "INACTIVE" to "SPENTO",
            "PAUSE_MENU" to "II  PAUSA // MENU",
            "RESUME" to "RIPRENDI PARTITA",
            "SAVE_STATE" to "SALVA STATO (5 SLOT)",
            "LOAD_STATE" to "CARICA STATO (5 SLOT)",
            "REWIND" to "RIAVVOLGI (REWIND)",
            "SCREENSHOT" to "SCHERMATA HD",
            "EXIT_MENU" to "SALVA ED ESCI AL MENU"
        ),
        "JA" to mapOf(
            "FAVORITES" to "FAVORITES (JP)",
            "HISTORY" to "HISTORY (JP)",
            "HOST_SERVER" to "HOST SERVER (JP)",
            "SELECT" to "SELECT",
            "DELETE" to "DELETE",
            "SETTINGS" to "SETTINGS",
            "ADD_ROMS" to "+ ADD ROMS",
            "SEARCH_IN" to "SEARCH",
            "ROMS_AVAIL" to "ROMS READY // HOLD FOR OPTIONS",
            "BACK" to "< BACK",
            "SETTINGS_TITLE" to "PRETTADS SETTINGS",
            "SETTINGS_SUB" to "SYSTEM, GPU, AUDIO, LANGUAGE & HOST",
            "LANG_TITLE" to "LANGUAGE / IDIOMA",
            "LANG_SUB" to "AUTO / ES / EN / PT / FR / DE / IT / JA",
            "SEC_1" to "1. SYSTEM, BIOS & ROM HACKS",
            "SEC_2" to "2. GRAPHICS & PERFORMANCE",
            "SEC_3" to "3. CONTROLS & AUDIO",
            "SEC_4" to "4. BACKUP, CLOUD & HOST SERVER",
            "ACTIVE" to "ON",
            "INACTIVE" to "OFF",
            "PAUSE_MENU" to "II  PAUSE // MENU",
            "RESUME" to "RESUME GAME",
            "SAVE_STATE" to "SAVE STATE (5 SLOTS)",
            "LOAD_STATE" to "LOAD STATE (5 SLOTS)",
            "REWIND" to "REWIND",
            "SCREENSHOT" to "HD SCREENSHOT",
            "EXIT_MENU" to "SAVE & EXIT"
        )
    )
}
