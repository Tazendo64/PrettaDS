package com.prettads.emu

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Gestor de Paquetes de Texturas HD personalizadas (PNG) para Nintendo 3DS (Citra) y DS.
 * Extrae paquetes .zip directamente en Citra/load/textures/<TitleID>/ y habilita su carga.
 */
object PrettaTexturePackManager {
    fun installTexturePackZip(context: Context, uri: Uri, titleId: String): String {
        val cleanId = titleId.trim().uppercase().ifEmpty { "CUSTOM_PACK" }
        val baseDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "system/Citra/load/textures/$cleanId")
        baseDir.mkdirs()

        var extracted = 0
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.lowercase().endsWith(".png")) {
                        val outFile = File(baseDir, File(entry.name).name)
                        outFile.outputStream().use { out -> zis.copyTo(out) }
                        extracted++
                    }
                    entry = zis.nextEntry
                }
            }
        }
        return if (extracted > 0) {
            "Paquete HD instalado ($extracted texturas PNG en $cleanId)"
        } else {
            "No se encontraron archivos PNG dentro del ZIP"
        }
    }

    fun getInstalledPacksCount(context: Context): Int {
        val root = File(context.getExternalFilesDir(null) ?: context.filesDir, "system/Citra/load/textures")
        return root.listFiles()?.count { it.isDirectory } ?: 0
    }
}
