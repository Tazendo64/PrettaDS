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

    fun routeCitraSystemFile(ctx: Context, src: File) {
        val low = src.name.lowercase()
        val sysDir = getCitraSysdataDir(ctx)
        val citraRoot = sysDir.parentFile ?: sysDir
        val dst: File? = when {
            low.startsWith("shared_font") -> File(sysDir, "shared_font.bin")
            low.startsWith("seeddb") -> File(sysDir, "seeddb.bin")
            low.startsWith("otp") -> File(sysDir, "otp.bin")
            low.startsWith("boot9") -> File(sysDir, "boot9.bin")
            low.startsWith("boot11") -> File(sysDir, "boot11.bin")
            low.startsWith("aes_keys") -> File(sysDir, "aes_keys.txt")
            low.startsWith("localfriendcodeseed") -> File(sysDir, "LocalFriendCodeSeed_B")
            low.startsWith("secureinfo_") -> File(citraRoot, "nand/rw/sys/" + src.name.substringBefore("_") + "_" + src.name.substringAfter("_").take(1))
            low.startsWith("movable") && low.endsWith(".sed") -> File(citraRoot, "nand/private/movable.sed")
            else -> null
        }
        if (dst != null) { dst.parentFile?.mkdirs(); src.copyTo(dst, overwrite = true) }
        val rootSys = File(ctx.filesDir, "system")
        rootSys.mkdirs()
        val sz = src.length()
        val rootDst: File? = when {
            low.contains("bios7") && sz in 60000..70000 -> File(rootSys, "dsi_bios7.bin")
            low.contains("bios9") && sz in 60000..70000 -> File(rootSys, "dsi_bios9.bin")
            low.contains("firmware") && sz in 120000..140000 -> File(rootSys, "dsi_firmware.bin")
            low.contains("nand") && sz >= 100000000L -> File(rootSys, "dsi_nand.bin")
            low.contains("bios7") && sz in 15000..20000 -> File(rootSys, "bios7.bin")
            low.contains("bios9") && sz in 3500..8000 -> File(rootSys, "bios9.bin")
            low.contains("firmware") && sz >= 250000 -> File(rootSys, "firmware.bin")
            low.contains("gba") && low.contains("bios") && sz == 16384L -> File(rootSys, "gba_bios.bin")
            low == "boot.3dsx" || low.endsWith(".3dsx") -> File(File(rootSys, "Citra/sysdata"), "boot.3dsx")
            low == "cacert.pem" -> File(File(rootSys, "Citra/sdmc/config/ssl"), "cacert.pem")
            low in listOf("secureinfo_a", "secureinfo_b", "movable.sed", "localfriendcodeseed_b", "localfriendcodeseed_a") -> File(File(rootSys, "Citra/nand/rw/sys"), src.name)
            low in listOf("config", "gamecoin.dat", "cfl_db.dat", "ubll.lst", "00000000.app.romfs") -> File(File(rootSys, "Citra/nand/data/00000000000000000000000000000000/sysdata"), src.name)
            else -> null
        }
        if (rootDst != null) { src.copyTo(rootDst, overwrite = true) }
    }

    fun getCitraSysdataDir(ctx: Context): File {
        return File(getSystemDir(ctx), "sysdata").apply { mkdirs() }
    }

        fun ensureCitraSystemFiles(ctx: Context) {
        // No crear placeholders de dspfirm.cdc/shared_font.bin: Citra exige archivos reales;
        // un placeholder de ceros provoca fallos de arranque del Home Menu/3DS.
        getCitraSysdataDir(ctx)
    }

    fun syncFromCommonFolders(ctx: Context) {
        ensureCitraSystemFiles(ctx)
        val sysDir = getSystemDir(ctx)
        repairMisclassifiedBiosInDir(sysDir)
        try {
            val dldi = java.io.File(sysDir, "dldi_sd_card.bin")
            val dsisd = java.io.File(sysDir, "dsi_sd_card.bin")
            if (!dldi.exists() || !dsisd.exists()) {
                ctx.assets.open("system_defaults.zip").use { inp ->
                    java.util.zip.ZipInputStream(inp).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            val outFile = java.io.File(sysDir, entry.name)
                            if (!outFile.exists()) {
                                val tmp = java.io.File(sysDir, entry.name + ".tmp")
                                tmp.outputStream().use { out -> zis.copyTo(out) }
                                tmp.renameTo(outFile)
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                }
            }
            java.io.File(sysDir, "Citra/sdmc").mkdirs()
            java.io.File(sysDir, "Citra/sysdata").mkdirs()
            listOf("dsi_nand.bin", "dsi_firmware.bin", "firmware.bin", "dldi_sd_card.bin", "dsi_sd_card.bin").forEach { fn ->
                val f = java.io.File(sysDir, fn)
                if (f.exists()) { f.setReadable(true, false); f.setWritable(true, false) }
            }

        } catch (_: Exception) {}

            val romsDir = java.io.File(ctx.getExternalFilesDir(null), "roms")
            romsDir.listFiles()?.forEach { rf ->
                if (rf.isFile) {
                    val low = rf.name.lowercase()
                    if (low.endsWith(".gba") || low.endsWith(".nds") || low.endsWith(".3ds") || low.endsWith(".sav")) return@forEach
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
        for (folder in candidates) {
            if (!folder.exists() || !folder.isDirectory) continue
            folder.listFiles()?.forEach { f ->
                if (!f.isFile) return@forEach
                val rel = resolveTargetRelativePath(f.name, f.length()) ?: return@forEach
                val dst = File(sysDir, rel)
                if (!dst.exists() || dst.length() != f.length()) {
                    dst.parentFile?.mkdirs()
                    f.copyTo(dst, overwrite = true)
                }
                if (rel.startsWith("sysdata/")) {
                    val citraDst = File(citraDir, dst.name)
                    if (!citraDst.exists() || citraDst.length() != f.length()) f.copyTo(citraDst, overwrite = true)
                }
            }
        }
    }

    fun importFromTreeUri(ctx: Context, treeUri: Uri): Int {
        val sysDir = getSystemDir(ctx)
        val citraDir = getCitraSysdataDir(ctx)
        var importedCount = 0
        try {
            val rootDoc = DocumentFile.fromTreeUri(ctx, treeUri) ?: return 0
            fun scanDoc(dir: DocumentFile, depth: Int) {
                if (depth > 3) return
                for (child in dir.listFiles()) {
                    if (child.isDirectory) {
                        scanDoc(child, depth + 1)
                    } else {
                        val orig = child.name ?: continue
                        val rel = resolveTargetRelativePath(orig, child.length()) ?: continue
                        val out = File(sysDir, rel).apply { parentFile?.mkdirs() }
                        ctx.contentResolver.openInputStream(child.uri)?.use { inp ->
                            FileOutputStream(out).use { fos -> inp.copyTo(fos) }
                        }
                        if (rel.startsWith("sysdata/")) out.copyTo(File(citraDir, out.name), overwrite = true)
                        importedCount++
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
                    val relTarget = classifyBiosBySizeAndName(rawName, tmp.length()) ?: resolveTargetRelativePath(rawName, tmp.length()) ?: rawName.lowercase()
            val out = File(getSystemDir(ctx), relTarget).apply { parentFile?.mkdirs() }
            out.parentFile?.mkdirs()
            out.parentFile?.mkdirs()
            tmp.copyTo(out, overwrite = true)
            if (out.parentFile?.name == "ds_pack" || out.parentFile?.name == "dsi_pack") {
                out.copyTo(java.io.File(out.parentFile, out.name), overwrite = true)
                if (out.name == "dsi_nand.bin") out.copyTo(java.io.File(getSystemDir(ctx), "nand.bin"), overwrite = true)
            }
            if (out.parentFile?.name == "ds_pack" || out.parentFile?.name == "dsi_pack") {
                out.copyTo(java.io.File(out.parentFile, out.name), overwrite = true)
                if (out.name == "dsi_nand.bin") out.copyTo(java.io.File(getSystemDir(ctx), "nand.bin"), overwrite = true)
            }
            try {
                val backupDir = java.io.File(android.os.Environment.getExternalStorageDirectory(), "PrettaDS/system").apply { mkdirs() }
                out.copyTo(java.io.File(backupDir, out.name), overwrite = true)
            } catch (_: Exception) {}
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

    private fun systemFilePresent(sysDir: File, fileName: String): Boolean {
        if (File(sysDir, fileName).let { it.exists() && it.length() > 0L }) return true
        if (fileName.startsWith("boot") || fileName.startsWith("aes") || fileName.startsWith("seed")) {
            return File(sysDir, "sysdata/$fileName").let { it.exists() && it.length() > 0L }
        }
        return false
    }

    fun getStatusSummary(ctx: Context): String {
        syncFromCommonFolders(ctx)
        val sysDir = getSystemDir(ctx)
        val found = REQUIRED_FILES.count { (fileName, _) -> systemFilePresent(sysDir, fileName) }
        return "$found / ${REQUIRED_FILES.size} archivos instalados"
    }

    fun getDetailedReport(ctx: Context): String {
        syncFromCommonFolders(ctx)
        val sysDir = getSystemDir(ctx)
        val citraDir = getCitraSysdataDir(ctx)
        val sb = StringBuilder("Ruta interna activa:\n${sysDir.absolutePath}\n\n")
        for ((fileName, desc) in REQUIRED_FILES) {
            val mark = if (systemFilePresent(sysDir, fileName)) "[OK]" else "[Falta]"
            sb.append("$mark $fileName ($desc)\n")
        }
        val hm = File(citraDir, "3ds_homemenu.cxi")
        if (!hm.exists() || hm.length() < 100000L) {
            val azNand = File(android.os.Environment.getExternalStorageDirectory(), "AzaharData/nand/00000000000000000000000000000000/title/00040030")
            for (hid in listOf("00008202", "00008f02", "00009802", "0000a102", "0000a902", "0000b102")) {
                val appFile = File(azNand, "$hid/content").listFiles()?.firstOrNull { it.name.lowercase().endsWith(".app") && it.length() > 500000L }
                if (appFile != null) { hm.parentFile?.mkdirs(); appFile.copyTo(hm, overwrite = true); break }
                val rootApp = File(azNand, "$hid").listFiles()?.firstOrNull { it.name.lowercase().endsWith(".app") && it.length() > 500000L }
                if (rootApp != null) { hm.parentFile?.mkdirs(); rootApp.copyTo(hm, overwrite = true); break }
            }
        }
        sb.append("\n3DS Home Menu: ${if (hm.exists() && hm.length() > 0L) "[OK] sysdata/3ds_homemenu.cxi" else "[Falta] sysdata/3ds_homemenu.cxi (necesario para arrancar BIOS/menu 3DS)"}\n")
        sb.append("Nota: Citra lee system/../saves/Citra/ como su carpeta de usuario; los archivos 3DS se sincronizan automaticamente al cargar.\n")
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

        fun classifyBiosBySizeAndName(rawName: String, sizeBytes: Long): String? {
        val low = rawName.lowercase()
        if (sizeBytes >= 200_000_000L && (low.contains("nand") || low.endsWith(".bin") || low.endsWith(".img"))) return "dsi_pack/dsi_nand.bin"
        if (sizeBytes == 131_072L) return "dsi_pack/firmware.bin"
        if (sizeBytes == 65_536L) return if (low.contains("boot9")) "Citra/sysdata/boot9.bin" else if (low.contains("boot11")) "Citra/sysdata/boot11.bin" else if (low.contains("9")) "dsi_pack/bios9.bin" else "dsi_pack/bios7.bin"
        if (sizeBytes == 262_144L || sizeBytes == 524_288L) return "ds_pack/firmware.bin"
        if (sizeBytes == 4_096L) return "ds_pack/bios9.bin"
        if (sizeBytes == 16_384L) return if (low.contains("gba")) "gba_bios.bin" else "ds_pack/bios7.bin"
        return null
    }

    fun repairMisclassifiedBiosInDir(sysDir: java.io.File) {
        try {
            val nand = java.io.File(sysDir, "nand.bin")
            val dsiNand = java.io.File(sysDir, "dsi_nand.bin")
            if (nand.exists() && nand.length() >= 200_000_000L && !dsiNand.exists()) {
                nand.copyTo(dsiNand, overwrite = true)
            }
            val b7 = java.io.File(sysDir, "bios7.bin")
            val db7 = java.io.File(sysDir, "dsi_bios7.bin")
            if (b7.exists() && b7.length() == 65_536L && !db7.exists()) {
                b7.copyTo(db7, overwrite = true)
            }
            val b9 = java.io.File(sysDir, "bios9.bin")
            val db9 = java.io.File(sysDir, "dsi_bios9.bin")
            if (b9.exists() && b9.length() == 65_536L && !db9.exists()) {
                b9.copyTo(db9, overwrite = true)
            }
            val fw = java.io.File(sysDir, "firmware.bin")
            val dfw = java.io.File(sysDir, "dsi_firmware.bin")
            if (fw.exists() && fw.length() == 131_072L && !dfw.exists()) {
                fw.copyTo(dfw, overwrite = true)
            }
        } catch (_: Exception) {}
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

            // DSi NAND (generic nand.bin is ambiguous; only map when name clearly indicates DSi/NAND dump used by melonDS)
            (low.contains("dsi") && low.contains("nand")) || (low == "nand.bin" && sizeBytes >= 200_000_000L) || (low.contains("nand") && sizeBytes > 100_000_000L && !low.contains("3ds")) -> "dsi_nand.bin"

            // 3DS bootroms/keys
            low.contains("arm9") && (low.contains("3ds") || sizeBytes == 65536L) -> "sysdata/boot9.bin"
            low.contains("arm11") && (low.contains("3ds") || sizeBytes == 65536L) -> "sysdata/boot11.bin"
            low.startsWith("boot9") -> "sysdata/boot9.bin"
            low.startsWith("boot11") -> "sysdata/boot11.bin"

            // DSi BIOS/firmware (support names like NDS_Bios7i.bin / NDS_Bios9i.bin)
            (low.contains("dsi") && low.contains("bios7")) || (low.contains("bios7i") && sizeBytes == 65536L) -> "dsi_bios7.bin"
            (low.contains("dsi") && low.contains("bios9")) || (low.contains("bios9i") && sizeBytes == 65536L) -> "dsi_bios9.bin"
            low.contains("dsi") && low.contains("firmware") -> "dsi_firmware.bin"

            // NDS/GBA BIOS/firmware
            low.startsWith("bios7") || low == "nds_bios7.bin" || low == "nds7.bin" || low == "biosnds7.rom" || (sizeBytes == 16384L && low.contains("7") && !low.contains("gba")) -> "bios7.bin"
            low.startsWith("bios9") || low == "nds_bios9.bin" || low == "nds9.bin" || low == "biosnds9.rom" || (sizeBytes == 4096L && low.contains("9")) -> "bios9.bin"
            low.contains("gba") || (sizeBytes == 16384L && !low.contains("7") && !low.contains("dsi")) -> "gba_bios.bin"
            low.startsWith("firmware") || low.startsWith("nds_firmware") || low.contains("firmware") || sizeBytes == 262144L || sizeBytes == 524288L -> "firmware.bin"

            low == "keys.txt" || low.contains("aes_keys") -> "sysdata/aes_keys.txt"
            low.contains("seeddb") -> "sysdata/seeddb.bin"
            low == "shared_font.bin" && sizeBytes >= 65536L -> "sysdata/shared_font.bin"
            low == "dspfirm.cdc" && sizeBytes >= 16384L -> "sysdata/dspfirm.cdc"
            else -> null
        }
    }

    fun normalizeExistingFiles(ctx: Context) {
        val sysDir = getSystemDir(ctx)
        val sysdata = getCitraSysdataDir(ctx)
        // Mantener copia sincronizada de 3ds_homemenu.cxi entre system/ y system/sysdata/
        val hmRoot = File(sysDir, "3ds_homemenu.cxi")
        val hmSys = File(sysdata, "3ds_homemenu.cxi")
        if (hmRoot.exists() && hmRoot.length() > 100000L && !hmSys.exists()) hmRoot.copyTo(hmSys, overwrite = true)
        if (hmSys.exists() && hmSys.length() > 100000L && !hmRoot.exists()) hmSys.copyTo(hmRoot, overwrite = true)
        return // No mover ni renombrar archivos ya colocados en system/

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


    fun extractUnencryptedCiaToCci(ciaFile: java.io.File, outCci: java.io.File): Boolean {
        return try {
            java.io.RandomAccessFile(ciaFile, "r").use { raf ->
                if (raf.length() < 0x2040) return false
                fun readLe32(off: Long): Long {
                    raf.seek(off)
                    val b0 = raf.read().toLong() and 0xFF
                    val b1 = raf.read().toLong() and 0xFF
                    val b2 = raf.read().toLong() and 0xFF
                    val b3 = raf.read().toLong() and 0xFF
                    return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
                }
                fun align64(v: Long): Long = (v + 63L) and 63L.inv()
                val hdrSize = align64(readLe32(0x00))
                val certSize = align64(readLe32(0x08))
                val tikSize = align64(readLe32(0x0C))
                val tmdSize = align64(readLe32(0x10))
                val metaSize = align64(readLe32(0x14))
                val contentSize = readLe32(0x18)
                val contentOff = hdrSize + certSize + tikSize + tmdSize
                if (contentSize <= 0x200 || contentOff + contentSize > raf.length()) return false
                raf.seek(contentOff + 0x100)
                val magic = ByteArray(4)
                raf.readFully(magic)
                if (String(magic) != "NCCH") return false
                outCci.parentFile?.mkdirs()
                raf.seek(contentOff)
                outCci.outputStream().use { out ->
                    val buf = ByteArray(65536)
                    var rem = contentSize
                    while (rem > 0) {
                        val toRead = minOf(buf.size.toLong(), rem).toInt()
                        val r = raf.read(buf, 0, toRead)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                        rem -= r
                    }
                }
                true
            }
        } catch (_: Exception) { false }
    }

    fun installSystemCiaToCitraNand(ctx: Context, ciaFile: java.io.File): String? {
        return try {
            java.io.RandomAccessFile(ciaFile, "r").use { raf ->
                if (raf.length() < 0x2040) return null
                fun readLe32(off: Long): Long {
                    raf.seek(off)
                    val b0 = raf.read().toLong() and 0xFF
                    val b1 = raf.read().toLong() and 0xFF
                    val b2 = raf.read().toLong() and 0xFF
                    val b3 = raf.read().toLong() and 0xFF
                    return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
                }
                fun align64(v: Long): Long = (v + 63L) and 63L.inv()
                val hdrSize = align64(readLe32(0x00))
                val certSize = align64(readLe32(0x08))
                val tikSize = align64(readLe32(0x0C))
                val tmdSize = align64(readLe32(0x10))
                val contentSize = readLe32(0x18)
                val tmdOff = hdrSize + certSize + tikSize
                val contentOff = tmdOff + tmdSize
                if (contentSize <= 0x200 || contentOff + contentSize > raf.length()) return null

                // Leer Title ID (8 bytes big-endian en TMD + 0x18C)
                raf.seek(tmdOff + 0x18C)
                val tidBytes = ByteArray(8)
                raf.readFully(tidBytes)
                val tidHex = tidBytes.joinToString("") { "%02x".format(it) }
                val tidHigh = tidHex.substring(0, 8)
                val tidLow = tidHex.substring(8, 16)

                val sysDir = getSystemDir(ctx)
                val contentDir = java.io.File(sysDir, "Citra/nand/title/$tidHigh/$tidLow/content").apply { mkdirs() }
                val appFile = java.io.File(contentDir, "00000000.app")
                val tmdFile = java.io.File(contentDir, "00000000.tmd")

                raf.seek(tmdOff)
                val tmdBuf = ByteArray(tmdSize.toInt())
                raf.readFully(tmdBuf)
                tmdFile.writeBytes(tmdBuf)

                raf.seek(contentOff)
                appFile.outputStream().use { out ->
                    val buf = ByteArray(65536)
                    var rem = contentSize
                    while (rem > 0) {
                        val r = raf.read(buf, 0, minOf(buf.size.toLong(), rem).toInt())
                        if (r <= 0) break
                        out.write(buf, 0, r)
                        rem -= r
                    }
                }

                // Si es Home Menu (0004003000008202 / 8F02 / 9802 / A102 / A902 / B102), enlazar tambien como 3ds_homemenu.cxi
                if ((tidHigh == "00040030" || tidHigh == "00040010") && (tidLow.startsWith("00020") || tidLow.startsWith("00021") || tidLow.startsWith("00022") || tidLow.startsWith("00008") || tidLow.startsWith("00009") || tidLow.startsWith("0000a") || tidLow.startsWith("0000b"))) {
                    val hm = java.io.File(sysDir, "Citra/sysdata/3ds_homemenu.cxi")
                    hm.parentFile?.mkdirs()
                    appFile.copyTo(hm, overwrite = true)
                }
                tidHex
            }
        } catch (_: Exception) { null }
    }

    fun importUniversalBiosPackage(context: android.content.Context, uri: android.net.Uri): String {
        val res = PrettaBiosAutoMapper.importAnyBios(context, uri)
        return if (res.success) "Instalado: ${res.detectedType}" else "Aviso: ${res.detectedType}"
    }

    fun getBiosHealthSummary(context: android.content.Context): String {
        val h = PrettaBiosAutoMapper.verifySystemHealth(context)
        return "GBA: ${if (h["GBA"] == true) "OK" else "Falta"} | " +
               "DS: ${if (h["DS"] == true) "OK" else "Falta"} | " +
               "DSi: ${if (h["DSi"] == true) "OK" else "Falta"} | " +
               "3DS: ${if (h["3DS"] == true) "OK" else "Falta"}"
    }


    fun extractCiaToTempCxi(ctx: Context, ciaFile: File): File? {
        return try {
            val bytes = ciaFile.readBytes()
            val magic = byteArrayOf(0x4E, 0x43, 0x43, 0x48) // "NCCH"
            var ncchOff = -1
            for (i in 0x100 until bytes.size - 8) {
                if (bytes[i] == magic[0] && bytes[i+1] == magic[1] && bytes[i+2] == magic[2] && bytes[i+3] == magic[3]) {
                    ncchOff = i - 0x100
                    break
                }
            }
            if (ncchOff < 0 || ncchOff + 0x108 > bytes.size) return null
            val units = (bytes[ncchOff + 0x104].toInt() and 0xFF) or
                        ((bytes[ncchOff + 0x105].toInt() and 0xFF) shl 8) or
                        ((bytes[ncchOff + 0x106].toInt() and 0xFF) shl 16) or
                        ((bytes[ncchOff + 0x107].toInt() and 0xFF) shl 24)
            val cxiSize = units.toLong() * 0x200L
            val end = minOf(bytes.size.toLong(), ncchOff.toLong() + cxiSize).toInt()
            val out = File(ctx.cacheDir, "${ciaFile.nameWithoutExtension}_boot.cxi")
            out.writeBytes(bytes.copyOfRange(ncchOff, end))
            out
        } catch (_: Exception) { null }
    }


    fun installCiaToSdmcTitle(ctx: Context, ciaFile: File): String? {
        return try {
            val bytes = ciaFile.readBytes()
            if (bytes.size < 0x2040) return null
            fun u32le(off: Int) = (bytes[off].toInt() and 0xFF) or ((bytes[off+1].toInt() and 0xFF) shl 8) or ((bytes[off+2].toInt() and 0xFF) shl 16) or ((bytes[off+3].toInt() and 0xFF) shl 24)
            fun a64(v: Int) = (v + 63) and 63.inv()
            val hdrSz = u32le(0x00); val certSz = u32le(0x08); val tikSz = u32le(0x0C); val tmdSz = u32le(0x10)
            val contentSz = u32le(0x18).toLong() and 0xFFFFFFFFL
            val offTmd = a64(hdrSz) + a64(certSz) + a64(tikSz)
            val offCnt = offTmd + a64(tmdSz)
            if (offTmd + tmdSz > bytes.size || offCnt + contentSz > bytes.size) return null
            val tmd = bytes.copyOfRange(offTmd, offTmd + tmdSz)
            val tidHex = (0 until 8).joinToString("") { "%02x".format(tmd[0x18C + it]) }
            val cid = ((tmd[0xB04].toInt() and 0xFF) shl 24) or ((tmd[0xB05].toInt() and 0xFF) shl 16) or ((tmd[0xB06].toInt() and 0xFF) shl 8) or (tmd[0xB07].toInt() and 0xFF)
            val sysDir = getSystemDir(ctx)
            val tDir = File(sysDir, "sdmc/Nintendo 3DS/0000000000000000/0000000000000000/title/${tidHex.substring(0, 8)}/${tidHex.substring(8)}/content").apply { mkdirs() }
            File(tDir, "00000000.tmd").writeBytes(tmd)
            File(tDir, "%08x.app".format(cid)).writeBytes(bytes.copyOfRange(offCnt, (offCnt + contentSz).toInt()))
            tidHex
        } catch (_: Exception) { null }
    }

}
