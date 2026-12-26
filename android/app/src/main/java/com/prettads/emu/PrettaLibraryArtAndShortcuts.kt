package com.prettads.emu

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import java.io.File
import java.io.RandomAccessFile
import java.net.URL

object PrettaLibraryArtAndShortcuts {

    // 1. LECTOR BINARIO DE GAME ID DESDE LA CABECERA DE LA ROM (GBA / DS / DSi)
    fun extractBinaryGameId(romFile: File): String {
        if (!romFile.exists() || romFile.length() < 0xC0) return romFile.nameWithoutExtension
        val ext = romFile.extension.lowercase()
        return try {
            RandomAccessFile(romFile, "r").use { raf ->
                when (ext) {
                    "gba" -> {
                        // En GBA el Game Code de 4 bytes esta en el offset 0xAC (ej. BPEE)
                        raf.seek(0xAC)
                        val buf = ByteArray(4)
                        raf.readFully(buf)
                        String(buf, Charsets.US_ASCII).filter { it.isLetterOrDigit() }
                    }
                    "nds", "dsi" -> {
                        // En DS/DSi el Game Code de 4 bytes esta en el offset 0x0C (ej. IREO)
                        raf.seek(0x0C)
                        val buf = ByteArray(4)
                        raf.readFully(buf)
                        String(buf, Charsets.US_ASCII).filter { it.isLetterOrDigit() }
                    }
                    else -> romFile.nameWithoutExtension
                }
            }
        } catch (_: Exception) {
            romFile.nameWithoutExtension
        }
    }

    // 2. DESCARGADOR AUTOMATICO DE CARATULAS HD EN CACHE LOCAL (GameTDB)
    fun fetchBoxArtCached(context: Context, gameCode: String, console: String): File? {
        val cleanCode = gameCode.trim().uppercase()
        if (cleanCode.length < 4) return null
        val artDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "boxart").apply { mkdirs() }
        val localPng = File(artDir, "$cleanCode.png")
        if (localPng.exists() && localPng.length() > 512) return localPng

        val sysFolder = when (console.uppercase()) {
            "DS", "DSI" -> "ds"
            "3DS", "N3DS" -> "3ds"
            else -> "gba"
        }
        val urls = listOf(
            "https://gametdb.com",
            "https://gametdb.com",
            "https://gametdb.com",
            "https://gametdb.com"
        )
        for (u in urls) {
            try {
                URL(u).openStream().use { input ->
                    val bytes = input.readBytes()
                    if (bytes.size > 1024) {
                        localPng.writeBytes(bytes)
                        return localPng
                    }
                }
            } catch (_: Exception) {}
        }
        return null
    }

    // 3. ACCESO DIRECTO DEL JUEGO EN LA PANTALLA DE INICIO DE ANDROID (LAUNCHER SHORTCUT)
    fun pinGameShortcutToHome(context: Context, romFile: File, title: String, boxArtFile: File?): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val launchIntent = Intent(context, GamePlayActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra("rom_path", romFile.absolutePath)
            putExtra("game_title", title)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val icon = if (boxArtFile != null && boxArtFile.exists()) {
            val bmp = BitmapFactory.decodeFile(boxArtFile.absolutePath)
            if (bmp != null) IconCompat.createWithBitmap(bmp)
            else IconCompat.createWithResource(context, android.R.drawable.ic_media_play)
        } else {
            IconCompat.createWithResource(context, android.R.drawable.ic_media_play)
        }

        val shortcut = ShortcutInfoCompat.Builder(context, "prettads_${romFile.name.hashCode()}")
            .setShortLabel(title.take(24))
            .setLongLabel(title)
            .setIcon(icon)
            .setIntent(launchIntent)
            .build()

        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }
}
