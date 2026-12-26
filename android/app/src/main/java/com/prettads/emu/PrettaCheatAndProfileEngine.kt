package com.prettads.emu

import android.content.Context
import org.json.JSONObject
import java.io.File

object PrettaCheatAndProfileEngine {

    data class CheatEntry(
        val index: Int,
        val description: String,
        val code: String,
        var enabled: Boolean = false
    )

    // 1. PARSER UNIVERSAL DE ARCHIVOS .CHT (Action Replay / GameShark / Gateway 3DS)
    fun parseCheatFile(chtFile: File): List<CheatEntry> {
        if (!chtFile.exists()) return emptyList()
        val lines = chtFile.readLines()
        val mapDesc = mutableMapOf<Int, String>()
        val mapCode = mutableMapOf<Int, String>()
        val mapEnable = mutableMapOf<Int, Boolean>()

        for (raw in lines) {
            val line = raw.trim()
            if (line.startsWith("#") || !line.contains("=")) continue
            val parts = line.split("=", limit = 2)
            val key = parts[0].trim()
            val valStr = parts[1].trim().removeSurrounding("\"")
            val idx = key.filter { it.isDigit() }.toIntOrNull() ?: continue
            when {
                key.startsWith("cheat") && key.endsWith("_desc") -> mapDesc[idx] = valStr
                key.startsWith("cheat") && key.endsWith("_code") -> mapCode[idx] = valStr
                key.startsWith("cheat") && key.endsWith("_enable") -> mapEnable[idx] = valStr.equals("true", true)
            }
        }
        return mapCode.keys.sorted().map { idx ->
            val entry = CheatEntry(
                index = idx,
                description = mapDesc[idx] ?: "Truco #$idx",
                code = mapCode[idx] ?: "",
                enabled = mapEnable[idx] ?: false
            )
            PrettaCoreBridge.nativeSetCheat(entry.index, entry.enabled, entry.code)
            entry
        }
    }

    fun toggleCheat(entry: CheatEntry, enabled: Boolean) {
        entry.enabled = enabled
        PrettaCoreBridge.nativeSetCheat(entry.index, enabled, entry.code)
    }

    // 2. PERFILES INDIVIDUALES POR JUEGO (Resolucion, Shader HD, Run-Ahead, Fast-Forward)
    data class GameProfile(
        var resolutionScale: Int = 2,
        var shaderMode: Int = 4, // 4 = xBRZ HD por defecto
        var runAheadFrames: Int = 1,
        var bookMode90: Boolean = false
    )

    fun saveGameProfile(context: Context, gameId: String, profile: GameProfile) {
        val prefs = context.getSharedPreferences("prettads_game_profiles", Context.MODE_PRIVATE)
        val json = JSONObject().apply {
            put("res", profile.resolutionScale)
            put("shader", profile.shaderMode)
            put("runAhead", profile.runAheadFrames)
            put("book90", profile.bookMode90)
        }
        prefs.edit().putString(gameId, json.toString()).apply()
    }

    fun loadAndApplyGameProfile(context: Context, gameId: String): GameProfile {
        val prefs = context.getSharedPreferences("prettads_game_profiles", Context.MODE_PRIVATE)
        val raw = prefs.getString(gameId, null) ?: return GameProfile()
        return try {
            val j = JSONObject(raw)
            val p = GameProfile(
                resolutionScale = j.optInt("res", 2),
                shaderMode = j.optInt("shader", 4),
                runAheadFrames = j.optInt("runAhead", 1),
                bookMode90 = j.optBoolean("book90", false)
            )
            PrettaCoreBridge.nativeSet3dsResolutionScale(p.resolutionScale)
            PrettaCoreBridge.nativeSetRunAheadFrames(p.runAheadFrames)
            PrettaCoreBridge.nativeSetBookMode90(p.bookMode90)
            p
        } catch (_: Exception) {
            GameProfile()
        }
    }
}
