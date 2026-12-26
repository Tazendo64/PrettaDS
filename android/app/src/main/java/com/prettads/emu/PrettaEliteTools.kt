package com.prettads.emu

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import android.util.Base64
import org.json.JSONObject

object PrettaEliteTools {
    // Convierte partidas de DraStic (.dsv) a melonDS (.sav) y viceversa
    fun convertDsvAndSav(inputFile: File, outputFile: File): Boolean {
        if (!inputFile.exists() || inputFile.length() < 512) return false
        val bytes = inputFile.readBytes()
        val footerSig = "|-DESMUME SAVE-|".toByteArray(Charsets.US_ASCII)
        val hasFooter = bytes.size > 122 && bytes.takeLast(footerSig.size).toByteArray().contentEquals(footerSig)
        return if (hasFooter) {
            // DSV -> SAV (elimina footer DeSmuME/DraStic de 122 bytes)
            outputFile.writeBytes(bytes.copyOfRange(0, bytes.size - 122))
            true
        } else {
            // SAV -> DSV (añade footer compatible DraStic)
            val footer = ByteArray(122)
            System.arraycopy(footerSig, 0, footer, 122 - footerSig.size, footerSig.size)
            outputFile.writeBytes(bytes + footer)
            true
        }
    }

    // Instala tarjeta e-Reader (.raw / .bin) en la carpeta de sistema de mGBA
    fun loadEReaderCard(context: Context, cardFile: File): String {
        val sysDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "system/ereader").apply { mkdirs() }
        val dst = File(sysDir, "active_ereader_card.raw")
        cardFile.copyTo(dst, overwrite = true)
        return "Tarjeta e-Reader lista: ${cardFile.name}"
    }

    // Telemetria OSD en vivo (FPS, velocidad %, temperatura de bateria y ping)
    fun getLiveTelemetry(context: Context, currentFps: Float, targetFps: Float = 60f, pingMs: Int = -1): String {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenths / 10.0f
        val speedPct = ((currentFps / targetFps) * 100f).toInt()
        val netStr = if (pingMs >= 0) " | Ping: ${pingMs}ms" else ""
        return "FPS: ${"%.1f".format(currentFps)} ($speedPct%) | Temp: ${"%.1f".format(tempC)}°C$netStr"
    }

    // Sincronizar partida (.sav) con el Servidor Maestro PrettaDS
    fun uploadSaveToCloud(serverUrl: String, playerId: String, gameId: String, saveFile: File): Boolean {
        return try {
            val b64 = Base64.encodeToString(saveFile.readBytes(), Base64.NO_WRAP)
            val payload = JSONObject().apply {
                put("player_id", playerId)
                put("game_id", gameId)
                put("save_b64", b64)
            }.toString()
            val conn = (URL("$serverUrl/api/saves/sync").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
            }
            conn.outputStream.use { it.write(payload.toByteArray()) }
            conn.responseCode == 200
        } catch (_: Exception) {
            false
        }
    }
}
