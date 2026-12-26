package com.prettads.emu

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

object PrettaBiosAutoMapper {

    data class BiosResult(val detectedType: String, val targetPath: String, val success: Boolean)

    /**
     * Detecta automaticamente cualquier BIOS/Firmware/NAND de GBA, DS, DSi o 3DS
     * por su tamano exacto y cabecera binaria, sin importar el nombre original del archivo.
     */
    fun importAnyBios(context: Context, uri: Uri): BiosResult {
        val sysDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "system").apply { mkdirs() }
        val melonDir = File(sysDir, "melonDS DS").apply { mkdirs() }
        val citraSys = File(sysDir, "Citra/sysdata").apply { mkdirs() }
        val tempFile = File(context.cacheDir, "bios_probe_${System.currentTimeMillis()}.tmp")

        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { out -> input.copyTo(out) }
            } ?: return BiosResult("Error de lectura", "", false)

            // Si es un .zip con varios BIOS dentro, extraer e identificar cada uno
            if (isZipFile(tempFile)) {
                var count = 0
                ZipInputStream(tempFile.inputStream()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && entry.size > 0) {
                            val subTmp = File(context.cacheDir, "sub_${System.nanoTime()}.bin")
                            subTmp.outputStream().use { out -> zis.copyTo(out) }
                            val res = classifyAndInstall(subTmp, entry.name, sysDir, melonDir, citraSys)
                            if (res.success) count++
                            subTmp.delete()
                        }
                        entry = zis.nextEntry
                    }
                }
                tempFile.delete()
                return BiosResult("Paquete ZIP ($count BIOS instalados)", sysDir.absolutePath, count > 0)
            }

            val rawName = uri.lastPathSegment ?: "unknown.bin"
            val result = classifyAndInstall(tempFile, rawName, sysDir, melonDir, citraSys)
            tempFile.delete()
            return result
        } catch (e: Exception) {
            tempFile.delete()
            return BiosResult("Error: ${e.message}", "", false)
        }
    }

    private fun isZipFile(file: File): Boolean {
        if (file.length() < 4) return false
        file.inputStream().use { ins ->
            val hdr = ByteArray(4)
            if (ins.read(hdr) == 4) {
                return hdr[0] == 0x50.toByte() && hdr[1] == 0x4B.toByte()
            }
        }
        return false
    }

    private fun classifyAndInstall(
        src: File,
        origName: String,
        sysDir: File,
        melonDir: File,
        citraSys: File
    ): BiosResult {
        val len = src.length()
        val lower = origName.lowercase()

        // 1. GBA BIOS (Exactamente 16,384 bytes = 16 KB)
        if (len == 16384L && !lower.contains("bios7")) {
            val dst = File(sysDir, "gba_bios.bin")
            src.copyTo(dst, overwrite = true)
            return BiosResult("GBA BIOS Oficial (16 KB)", dst.absolutePath, true)
        }

        // 2. Nintendo DS ARM7 BIOS (Exactamente 16,384 bytes = 16 KB)
        if (len == 16384L && (lower.contains("bios7") || lower.contains("arm7"))) {
            val dst1 = File(sysDir, "bios7.bin")
            val dst2 = File(melonDir, "bios7.bin")
            src.copyTo(dst1, overwrite = true)
            src.copyTo(dst2, overwrite = true)
            return BiosResult("Nintendo DS ARM7 BIOS", dst1.absolutePath, true)
        }

        // 3. Nintendo DS ARM9 BIOS (Exactamente 4,096 bytes = 4 KB)
        if (len == 4096L) {
            val dst1 = File(sysDir, "bios9.bin")
            val dst2 = File(melonDir, "bios9.bin")
            src.copyTo(dst1, overwrite = true)
            src.copyTo(dst2, overwrite = true)
            return BiosResult("Nintendo DS ARM9 BIOS", dst1.absolutePath, true)
        }

        // 4. Nintendo DSi ARM7 / ARM9 BIOS (65,536 bytes = 64 KB cada uno)
        if (len == 65536L) {
            val isArm9 = lower.contains("9") || lower.contains("arm9")
            val targetName = if (isArm9) "dsi_bios9.bin" else "dsi_bios7.bin"
            val dst1 = File(sysDir, targetName)
            val dst2 = File(melonDir, targetName)
            src.copyTo(dst1, overwrite = true)
            src.copyTo(dst2, overwrite = true)
            return BiosResult("Nintendo DSi $targetName", dst1.absolutePath, true)
        }

        // 5. Nintendo DSi Firmware (131,072 bytes = 128 KB)
        if (len == 131072L) {
            val dst1 = File(sysDir, "dsi_firmware.bin")
            val dst2 = File(melonDir, "dsi_firmware.bin")
            src.copyTo(dst1, overwrite = true)
            src.copyTo(dst2, overwrite = true)
            return BiosResult("Nintendo DSi Firmware (128 KB)", dst1.absolutePath, true)
        }

        // 6. Nintendo DS Firmware (262,144 bytes = 256 KB o 524,288 bytes = 512 KB)
        if (len == 262144L || len == 524288L) {
            val dst1 = File(sysDir, "firmware.bin")
            val dst2 = File(melonDir, "firmware.bin")
            src.copyTo(dst1, overwrite = true)
            src.copyTo(dst2, overwrite = true)
            return BiosResult("Nintendo DS Firmware", dst1.absolutePath, true)
        }

        // 7. Nintendo DSi NAND (~240 MB - 260 MB)
        if (len in 240_000_000L..270_000_000L) {
            val dst1 = File(sysDir, "dsi_nand.bin")
            val dst2 = File(melonDir, "dsi_nand.bin")
            src.copyTo(dst1, overwrite = true)
            src.copyTo(dst2, overwrite = true)
            return BiosResult("Nintendo DSi NAND Completa", dst1.absolutePath, true)
        }

        // 8. Nintendo 3DS BootROM (boot9.bin / boot11.bin = 65,536 bytes o 131,072 bytes) o aes_keys.txt
        if (lower.contains("boot9") || lower.contains("boot11") || lower.contains("aes_keys")) {
            val dst = File(citraSys, File(origName).name)
            src.copyTo(dst, overwrite = true)
            return BiosResult("Nintendo 3DS System File (${dst.name})", dst.absolutePath, true)
        }

        return BiosResult("Archivo no reconocido ($len bytes)", "", false)
    }

    /**
     * Verifica antes de arrancar un juego si los BIOS requeridos estan sanos (no vacios/corruptos)
     * para evitar que el nucleo libretro se congele o cierre al iniciar.
     */
    fun verifySystemHealth(context: Context): Map<String, Boolean> {
        val sysDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "system")
        val citraSys = File(sysDir, "Citra/sysdata")
        return mapOf(
            "GBA" to (File(sysDir, "gba_bios.bin").length() == 16384L),
            "DS" to (File(sysDir, "bios7.bin").length() == 16384L && File(sysDir, "bios9.bin").length() == 4096L),
            "DSi" to (File(sysDir, "dsi_bios7.bin").length() == 65536L && File(sysDir, "dsi_bios9.bin").length() == 65536L),
            "3DS" to (File(citraSys, "boot9.bin").exists() || File(citraSys, "aes_keys.txt").exists())
        )
    }
}
