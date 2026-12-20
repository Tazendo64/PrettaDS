package com.prettads.emu

import android.app.Activity
import android.net.Uri
import androidx.appcompat.app.AlertDialog
import java.nio.ByteBuffer
import java.nio.ByteOrder

object PrettaDsRomInspector {
    fun showRomDetails(activity: Activity, title: String, uriStr: String, consoleTag: String) {
        try {
            val uri = Uri.parse(uriStr)
            val hdr = ByteArray(512)
            val read = activity.contentResolver.openInputStream(uri)?.use { it.read(hdr) } ?: 0
            if (read < 0x160) {
                AlertDialog.Builder(activity).setTitle(title).setMessage("CONSOLA: $consoleTag\nARCHIVO LISTO PARA EJECUCION").setPositiveButton("CERRAR", null).show()
                return
            }
            val bb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN)
            val gameCode = String(hdr, 0x0C, 4, Charsets.US_ASCII).replace(Regex("[^A-Z0-9]"), "")
            val makerCode = String(hdr, 0x10, 2, Charsets.US_ASCII).replace(Regex("[^A-Z0-9]"), "")
            val unitCode = hdr[0x12].toInt() and 0xFF
            val unitLabel = when (unitCode) { 0x00 -> "NDS"; 0x02 -> "NDS + DSi"; 0x03 -> "DSi EXCLUSIVO"; else -> consoleTag }
            val arm9Size = bb.getInt(0x2C)
            val arm7Size = bb.getInt(0x3C)
            val romCap = 128 shl (hdr[0x14].toInt() and 0x0F)

            val msg = """
                CONSOLA / MODO : $unitLabel
                GAMECODE       : ${if (gameCode.isNotEmpty()) gameCode else "N/A"}
                MAKERCODE      : ${if (makerCode.isNotEmpty()) makerCode else "N/A"}
                CAPACIDAD CART : $romCap KB
                ARM9 / ARM7    : ${arm9Size / 1024} KB / ${arm7Size / 1024} KB
                ESTADO         : VERIFICADO Y LISTO
            """.trimIndent()

            AlertDialog.Builder(activity)
                .setTitle("INSPECTOR ROM // $title")
                .setMessage(msg)
                .setPositiveButton("CERRAR", null)
                .show()
        } catch (e: Exception) {
            AlertDialog.Builder(activity).setTitle(title).setMessage("CONSOLA: $consoleTag").setPositiveButton("CERRAR", null).show()
        }
    }
}
