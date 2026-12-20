package com.prettads.emu

import android.content.Context
import android.net.Uri
import java.io.File

object PrettaRomInspector {
    data class RomMeta(val gameCode: String, val region: String)

    fun inspectHeader(ctx: Context, uriStr: String, consoleTag: String, fileName: String): RomMeta {
        val low = fileName.lowercase()
        val nameRegion = when {
            low.contains("(usa)") || low.contains("(u)") -> "USA"
            low.contains("(europe)") || low.contains("(eur)") || low.contains("(e)") -> "EUR"
            low.contains("(japan)") || low.contains("(jpn)") || low.contains("(j)") -> "JPN"
            low.contains("(spain)") || low.contains("(esp)") || low.contains("espanol") -> "ESP"
            else -> ""
        }
        try {
            val uri = Uri.parse(uriStr)
            val hdr = ByteArray(256)
            val n = ctx.contentResolver.openInputStream(uri)?.use { it.read(hdr) } ?: 0
            if (n >= 0xB4) {
                val off = if (consoleTag == "GBA") 0xAC else 0x0C
                val code = String(hdr, off, 4, Charsets.US_ASCII).replace(Regex("[^A-Z0-9]"), "")
                if (code.length == 4) {
                    val reg = if (nameRegion.isNotEmpty()) nameRegion else when (code[3]) {
                        'E' -> "USA"
                        'P', 'X', 'Y', 'D', 'F', 'I' -> "EUR"
                        'J' -> "JPN"
                        'S' -> "ESP"
                        else -> "WORLD"
                    }
                    return RomMeta(code, reg)
                }
            }
        } catch (_: Exception) {}
        return RomMeta("", if (nameRegion.isNotEmpty()) nameRegion else "WORLD")
    }

    fun tryExtract7z(archiveFile: File, outDir: File): File? {
        return try {
            val p = ProcessBuilder("7z", "e", archiveFile.absolutePath, "-o${outDir.absolutePath}", "-y").start()
            p.waitFor()
            outDir.listFiles()?.firstOrNull { f ->
                val zn = f.name.lowercase()
                f.isFile && (zn.endsWith(".nds") || zn.endsWith(".dsi") || zn.endsWith(".gba") || zn.endsWith(".3ds") || zn.endsWith(".cci") || zn.endsWith(".cxi"))
            }
        } catch (_: Exception) { null }
    }
}
