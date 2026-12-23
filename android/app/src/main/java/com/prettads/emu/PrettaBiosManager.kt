package com.prettads.emu

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileOutputStream

object PrettaBiosManager {
    val REQUIRED_FILES = listOf(
        "bios7.bin" to "Nintendo DS ARM7 BIOS",
        "bios9.bin" to "Nintendo DS ARM9 BIOS",
        "firmware.bin" to "Nintendo DS Firmware",
        "dsi_bios7.bin" to "Nintendo DSi ARM7 BIOS",
        "dsi_bios9.bin" to "Nintendo DSi ARM9 BIOS",
        "dsi_firmware.bin" to "Nintendo DSi Firmware",
        "dsi_nand.bin" to "Nintendo DSi NAND",
        "gba_bios.bin" to "Game Boy Advance BIOS",
        "boot9.bin" to "Nintendo 3DS ARM9 Boot ROM",
        "boot11.bin" to "Nintendo 3DS ARM11 Boot ROM",
        "aes_keys.txt" to "Nintendo 3DS AES Keys"
    )

        fun getCoresDir(ctx: Context): File = File(ctx.getExternalFilesDir(null), "cores").apply { mkdirs() }

    fun importExternalCore(ctx: Context, uri: Uri): String? {
        return try {
            val doc = DocumentFile.fromSingleUri(ctx, uri) ?: return null
            val rawName = doc.name?.lowercase() ?: return null
            if (!rawName.endsWith(".so")) return null
            val finalName = if (rawName.startsWith("lib")) rawName else "lib$rawName"
            val out = File(getCoresDir(ctx), finalName)
            ctx.contentResolver.openInputStream(uri)?.use { inp -> FileOutputStream(out).use { fos -> inp.copyTo(fos) } }
            if (out.exists() && out.length() > 10000L) finalName else null
        } catch (_: Exception) { null }
    }

    fun getCoresSummary(ctx: Context): String {
        val dir = getCoresDir(ctx)
        val n = dir.listFiles()?.count { it.name.endsWith(".so") && it.length() > 10000L } ?: 0
        return if (n > 0) "$n núcleo(s) externo(s) activo(s)" else "Usando núcleos internos / respaldo"
    }

    fun getSystemDir(ctx: Context): File {
        return File(ctx.getExternalFilesDir(null), "system").apply { mkdirs() }
    }

    fun getCitraSysdataDir(ctx: Context): File {
        return File(getSystemDir(ctx), "sysdata").apply { mkdirs() }
    }

        fun ensureCitraSystemFiles(ctx: Context) {
        val citraDir = getCitraSysdataDir(ctx)
        val dsp = File(citraDir, "dspfirm.cdc")
        if (!dsp.exists() || dsp.length() == 0L) {
            try { dsp.writeBytes(ByteArray(0x4000)) } catch (_: Exception) {}
        }
        val font = File(citraDir, "shared_font.bin")
        if (!font.exists() || font.length() == 0L) {
            try { font.writeBytes(ByteArray(0x10000)) } catch (_: Exception) {}
        }
    }

    fun syncFromCommonFolders(ctx: Context) {
        ensureCitraSystemFiles(ctx)
        val sysDir = getSystemDir(ctx)
            val romsDir = java.io.File(ctx.getExternalFilesDir(null), "roms")
            romsDir.listFiles()?.forEach { rf ->
                if (rf.isFile) {
                    val rel = resolveTargetRelativePath(rf.name, rf.length())
                    if (rel != null) {
                        val dest = java.io.File(sysDir, rel).apply { parentFile?.mkdirs() }
                        if (!dest.exists() || dest.length() != rf.length()) {
                            rf.copyTo(dest, overwrite = true)
                        }
                    }
                }
            }
        val citraDir = getCitraSysdataDir(ctx)
        val ext = Environment.getExternalStorageDirectory()
        val candidates = listOf(
            File(ext, "PrettaDS/system"),
            File(ext, "PrettaDS/BIOS"),
            File(ext, "PrettaDS/bios"),
            File(ext, "RetroArch/system"),
            File(ext, "melonDS"),
            File(ext, "Citra/sysdata")
        )
        val knownNames = REQUIRED_FILES.map { it.first.lowercase() }.toSet() + setOf("boot9.bin", "boot11.bin")
        for (folder in candidates) {
            if (!folder.exists() || !folder.isDirectory) continue
            folder.listFiles()?.forEach { f ->
                val low = f.name.lowercase()
                if (f.isFile && low in knownNames) {
                    val dst = File(sysDir, low)
                    if (!dst.exists() || dst.length() != f.length()) {
                        f.copyTo(dst, overwrite = true)
                    }
                    if (low == "aes_keys.txt") {
                        f.copyTo(File(citraDir, "aes_keys.txt"), overwrite = true)
                    }
                }
            }
        }
    }

    fun importFromTreeUri(ctx: Context, treeUri: Uri): Int {
        val sysDir = getSystemDir(ctx)
        val citraDir = getCitraSysdataDir(ctx)
        val knownNames = REQUIRED_FILES.map { it.first.lowercase() }.toSet()
        var importedCount = 0
        try {
            val rootDoc = DocumentFile.fromTreeUri(ctx, treeUri) ?: return 0
            fun scanDoc(dir: DocumentFile, depth: Int) {
                if (depth > 2) return
                for (child in dir.listFiles()) {
                    if (child.isDirectory) {
                        scanDoc(child, depth + 1)
                    } else {
                        val name = child.name?.lowercase() ?: continue
                        if (name !in knownNames && isKnownSystemFileName(name)) {
                            // Archivos de sistema de 3DS (movable.sed, LocalFriendCodeSeed_B, CFL_DB, config, gamecoin, Home Menu, boot9/11...)
                            val rel = resolveTargetRelativePath(child.name ?: name, child.length())
                            if (rel != null) {
                                val out = File(sysDir, rel).apply { parentFile?.mkdirs() }
                                ctx.contentResolver.openInputStream(child.uri)?.use { inp ->
                                    FileOutputStream(out).use { fos -> inp.copyTo(fos) }
                                }
                                importedCount++
                            }
                        } else if (name in knownNames) {
                            val out = File(sysDir, name)
                            ctx.contentResolver.openInputStream(child.uri)?.use { inp ->
                                FileOutputStream(out).use { fos -> inp.copyTo(fos) }
                            }
                            if (name == "aes_keys.txt") {
                                out.copyTo(File(citraDir, "aes_keys.txt"), overwrite = true)
                            }
                            importedCount++
                        }
                    }
                }
            }
            scanDoc(rootDoc, 0)
        } catch (_: Exception) {}
        return importedCount
    }

    fun importSingleBiosUri(ctx: Context, uri: Uri): String? {
        return try {
            val doc = DocumentFile.fromSingleUri(ctx, uri) ?: return null
            val rawName = doc.name ?: return null
            val tmp = File(ctx.cacheDir, "bios_tmp_" + System.currentTimeMillis())
            ctx.contentResolver.openInputStream(uri)?.use { inp ->
                FileOutputStream(tmp).use { fos -> inp.copyTo(fos) }
            }
            val relTarget = resolveTargetRelativePath(rawName, tmp.length()) ?: rawName.lowercase()
            val out = File(getSystemDir(ctx), relTarget).apply { parentFile?.mkdirs() }
            tmp.copyTo(out, overwrite = true)
            tmp.delete()
            val name = out.name.lowercase()
            if (name == "aes_keys.txt") {
                out.copyTo(File(getCitraSysdataDir(ctx), "aes_keys.txt"), overwrite = true)
            }
            if (out.exists() && out.length() > 0L) name else null
        } catch (_: Exception) {
            null
        }
    }

    fun getStatusSummary(ctx: Context): String {
        syncFromCommonFolders(ctx)
        val sysDir = getSystemDir(ctx)
        val found = REQUIRED_FILES.count { File(sysDir, it.first).exists() }
        return "$found / ${REQUIRED_FILES.size} archivos instalados"
    }

    fun getDetailedReport(ctx: Context): String {
        syncFromCommonFolders(ctx)
        val sysDir = getSystemDir(ctx)
        val sb = StringBuilder("Ruta interna activa:\n${sysDir.absolutePath}\n\n")
        for ((fileName, desc) in REQUIRED_FILES) {
            val f = File(sysDir, fileName)
            val mark = if (f.exists() && f.length() > 0L) "[OK]" else "[Falta]"
            sb.append("$mark $fileName ($desc)\n")
        }
        return sb.toString()
    }

    fun sync3dsSysdata(ctx: Context, srcFile: java.io.File, origName: String) {
        val low = origName.lowercase()
        val sysDataDir = java.io.File(getSystemDir(ctx), "sysdata").apply { mkdirs() }
        if (low.contains("arm9") || low.contains("boot9")) {
            srcFile.copyTo(java.io.File(sysDataDir, "boot9.bin"), overwrite = true)
        } else if (low.contains("arm11") || low.contains("boot11")) {
            srcFile.copyTo(java.io.File(sysDataDir, "boot11.bin"), overwrite = true)
        } else if (low.contains("aes_keys")) {
            srcFile.copyTo(java.io.File(sysDataDir, "aes_keys.txt"), overwrite = true)
        } else if (low.contains("seeddb")) {
            srcFile.copyTo(java.io.File(sysDataDir, "seeddb.bin"), overwrite = true)
        }
    }


    // Solo nombres reconocibles; evita que un archivo cualquiera de 16 KB o 256 KB se tome por una BIOS.
    fun isKnownSystemFileName(low: String): Boolean {
        return low.startsWith("movable") || low.startsWith("localfriendcodeseed_b") || low.startsWith("cfl_db") ||
            low.startsWith("gamecoin") || low == "config" || low.startsWith("00000000.app") || low.contains("homemenu") ||
            low.startsWith("boot9") || low.startsWith("boot11") || low.contains("3ds_arm9") || low.contains("3ds_arm11") ||
            low.contains("arm9_boot") || low.contains("arm11_boot") || low.contains("aes_keys") || low.contains("seeddb")
    }

    fun resolveTargetRelativePath(origName: String, sizeBytes: Long): String? {
        val low = origName.lowercase()
        return when {
            // Un RomFS suelto (00000000.app.romfs) NO es el Home Menu: Citra necesita el .app/.cxi completo (NCCH)
            low.endsWith(".romfs") -> null
            low.contains("00000000.app") || low.contains("homemenu") || (sizeBytes > 15_000_000L && sizeBytes < 60_000_000L && (low.endsWith(".app") || low.endsWith(".cxi") || low.contains("romfs"))) -> "sysdata/3ds_homemenu.cxi"
            low.startsWith("movable") && low.contains(".sed") -> "nand/private/movable.sed"
            low.startsWith("localfriendcodeseed_b") -> "nand/rw/sys/LocalFriendCodeSeed_B"
            low.startsWith("cfl_db") -> "nand/data/00000000000000000000000000000000/sysdata/00010017/00000000/CFL_DB.dat"
            low.startsWith("gamecoin") -> "nand/data/00000000000000000000000000000000/extdata/00048000/f000000b/user/gamecoin.dat"
            low == "config" || (low.startsWith("config_") && sizeBytes == 32768L) -> "nand/data/00000000000000000000000000000000/sysdata/00010017/00000000/config"
            (low == "nand.bin" || low.contains("dsi_nand") || (low.contains("nand") && sizeBytes > 100_000_000L)) -> "dsi_nand.bin"
            low.contains("arm9") && (low.contains("3ds") || sizeBytes == 65536L) -> "sysdata/boot9.bin"
            low.contains("arm11") && (low.contains("3ds") || sizeBytes == 65536L) -> "sysdata/boot11.bin"
            low.startsWith("boot9") -> "sysdata/boot9.bin"
            low.startsWith("boot11") -> "sysdata/boot11.bin"
            low.contains("dsi") && low.contains("bios7") -> "dsi_bios7.bin"
            low.contains("dsi") && low.contains("bios9") -> "dsi_bios9.bin"
            low.contains("dsi") && low.contains("firmware") -> "dsi_firmware.bin"
            low.startsWith("bios7") || (sizeBytes == 16384L && low.contains("7")) -> "bios7.bin"
            low.startsWith("bios9") || sizeBytes == 4096L -> "bios9.bin"
            low.contains("gba") || (sizeBytes == 16384L && !low.contains("7")) -> "gba_bios.bin"
            low.startsWith("firmware") || sizeBytes == 262144L || sizeBytes == 524288L -> "firmware.bin"
            low.contains("aes_keys") -> "sysdata/aes_keys.txt"
            low.contains("seeddb") -> "sysdata/seeddb.bin"
            else -> null
        }
    }

    fun normalizeExistingFiles(ctx: Context) {
        try {
            val sysDir = getSystemDir(ctx)
            sysDir.listFiles()?.forEach { f ->
                if (f.isFile) {
                    val rel = resolveTargetRelativePath(f.name, f.length())
                    if (rel != null && rel != f.name) {
                        val dest = java.io.File(sysDir, rel).apply { parentFile?.mkdirs() }
                        if (!dest.exists() || dest.length() != f.length()) {
                            f.copyTo(dest, overwrite = true)
                        }
                    }
                }
            }
        } catch (_: Exception) {}
    }

}
