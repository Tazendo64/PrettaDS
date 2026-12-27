package com.prettads.emu

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File

data class GameRom(
    val id: String,
    val title: String,
    val fileName: String,
    val uriString: String,
    val consoleTag: String, // GBA, NDS, DSi, 3DS
    var isFavorite: Boolean = false,
    var bootMode: String = "Por defecto",
    var micSource: String = "Por defecto",
    var padLayout: String = "Usar diseño global",
    var gbaSlot: String = "None"
)

object PrettaStore {
    // CopyOnWrite: la biblioteca se modifica desde hilos de importacion mientras la UI la recorre
    // (antes: ConcurrentModificationException en filteredGames al importar/escanear ROMs).
    val games: MutableList<GameRom> = java.util.concurrent.CopyOnWriteArrayList<GameRom>()

    fun getPrefs(ctx: Context) = ctx.getSharedPreferences("prettads_prefs", Context.MODE_PRIVATE)

    fun isLightTheme(ctx: Context) = getPrefs(ctx).getBoolean("light_theme", false)
    fun setLightTheme(ctx: Context, light: Boolean) = getPrefs(ctx).edit().putBoolean("light_theme", light).apply()

    fun getBool(ctx: Context, key: String, def: Boolean = false) = getPrefs(ctx).getBoolean(key, def)
    fun setBool(ctx: Context, key: String, v: Boolean) = getPrefs(ctx).edit().putBoolean(key, v).apply()

    fun getInt(ctx: Context, key: String, def: Int = 0) = getPrefs(ctx).getInt(key, def)
    fun setInt(ctx: Context, key: String, v: Int) = getPrefs(ctx).edit().putInt(key, v).apply()

    fun getStr(ctx: Context, key: String, def: String) = getPrefs(ctx).getString(key, def) ?: def
    fun setStr(ctx: Context, key: String, v: String) = getPrefs(ctx).edit().putString(key, v).apply()

    
    fun normalizeConsole(raw: String, fileName: String = ""): String {
        val u = raw.trim().uppercase()
        val f = fileName.lowercase()
        return when {
            u == "3DS" || f.endsWith(".3ds") || f.endsWith(".cia") || f.endsWith(".cci") || f.endsWith(".cxi") -> "3DS"
            u == "DSI" || f.endsWith(".dsi") -> "DSi"
            u == "DS" || u == "NDS" || f.endsWith(".nds") -> "NDS"
            u == "GBA" || f.endsWith(".gba") || f.endsWith(".agb") -> "GBA"
            else -> "NDS"
        }
    }

    fun detectConsole(name: String): String? {
        val low = name.lowercase()
        return when {
            low.endsWith(".gba") || low.endsWith(".agb") -> "GBA"
            low.endsWith(".nds") -> "NDS"
            low.endsWith(".dsi") || low.endsWith(".app") -> "DSi"
            low.endsWith(".3ds") || low.endsWith(".cci") || low.endsWith(".cxi") || low.endsWith(".3dsx") || low.endsWith(".cia") -> "3DS"
            else -> null
        }
    }

    fun scanAll(ctx: Context) {
        unpackBuiltinRoms(ctx)
        restoreLibrarySnapshot(ctx)
        val folders = getStr(ctx, "saved_folders_v1", "").lines().filter { it.isNotEmpty() }
        for (fUri in folders) {
            try {
                val tree = androidx.documentfile.provider.DocumentFile.fromTreeUri(ctx, android.net.Uri.parse(fUri))
                tree?.listFiles()?.forEach { doc ->
                    val n = doc.name ?: return@forEach
                    val low = n.lowercase()
                    val isBios = low.contains("bios") || low.contains("firmware") || low.contains("nand") || low.contains("boot9") || low.contains("boot11") || low.contains("otp") || low.contains("seeddb") || low.contains("shared_font")
                    if (doc.isFile && !isBios && (low.endsWith(".nds") || low.endsWith(".dsi") || low.endsWith(".gba") || low.endsWith(".3ds") || low.endsWith(".cci") || low.endsWith(".cxi") || low.endsWith(".3dsx") || low.endsWith(".zip") || low.endsWith(".7z") || low.endsWith(".cia"))) {
                        addSingleFileUri(ctx, doc.uri.toString())
                    }
                }
            } catch (_: Exception) {}
        }
        val localDirs = listOf(java.io.File(ctx.getExternalFilesDir(null), "roms"), java.io.File(ctx.getExternalFilesDir(null), "patched_roms"))
        for (d in localDirs) {
            d.listFiles()?.forEach { f ->
                if (f.isFile) addSingleFileUri(ctx, android.net.Uri.fromFile(f).toString())
            }
        }
        saveLibrarySnapshot(ctx)
    }

    fun toggleFavorite(ctx: Context, game: GameRom) {
        game.isFavorite = !game.isFavorite
        val favs = (getPrefs(ctx).getStringSet("favorites", emptySet()) ?: emptySet()).toMutableSet()
        if (game.isFavorite) favs.add(game.fileName) else favs.remove(game.fileName)
        getPrefs(ctx).edit().putStringSet("favorites", favs).apply()
    }

    fun saveLibrarySnapshot(ctx: Context) {
        val sb = StringBuilder()
        val favs = StringBuilder()
        for (g in games) {
            sb.append("${g.uriString}|${g.fileName}|${g.title}|${g.consoleTag}\n")
            if (g.isFavorite) favs.append("${g.uriString}\n")
        }
        setStr(ctx, "persisted_library_v1", sb.toString())
        setStr(ctx, "persisted_favs_v1", favs.toString())
    }

    fun restoreLibrarySnapshot(ctx: Context) {
        val raw = getStr(ctx, "persisted_library_v1", "")
        val favSet = getStr(ctx, "persisted_favs_v1", "").lines().filter { it.isNotEmpty() }.toSet()
        if (raw.isNotEmpty()) {
            for (line in raw.lines()) {
                val p = line.split("|")
                if (p.size < 4) continue
                val low = p[1].lowercase()
                val isBios = low.contains("bios") || low.contains("firmware") || low.contains("nand") || low.contains("boot9") || low.contains("boot11") || low.contains("otp") || low.contains("seeddb") || low.contains("shared_font")
                if (p.size >= 4 && !isBios && games.none { it.uriString == p[0] }) {
                    games.add(GameRom(id = p[2], title = p[2], fileName = p[1], uriString = p[0], consoleTag = p[3], isFavorite = favSet.contains(p[0])))
                }
            }
        }
        for (g in games) {
            if (favSet.contains(g.uriString)) g.isFavorite = true
        }
    }

    fun recordHistory(ctx: Context, uriStr: String) {
        val prev = getStr(ctx, "persisted_history_v1", "").lines().filter { it.isNotEmpty() && it != uriStr }.toMutableList()
        prev.add(0, uriStr)
        setStr(ctx, "persisted_history_v1", prev.take(40).joinToString("\n"))
    }

    fun historyGames(ctx: Context): List<GameRom> {
        val order = getStr(ctx, "persisted_history_v1", "").lines().filter { it.isNotEmpty() }
        return order.mapNotNull { u -> games.find { it.uriString == u } }
    }


    fun detectConsoleFromName(name: String, fallback: String = "NDS"): String {
        val low = name.lowercase()
        return when {
            low.endsWith(".gba") || low.endsWith(".agb") -> "GBA"
            low.endsWith(".3ds") || low.endsWith(".cci") || low.endsWith(".cxi") || low.endsWith(".app") -> "3DS"
            low.endsWith(".dsi") || low.contains("(dsi") || low.contains("[dsi") || low.contains("dsi enhanced") -> "DSI"
            low.endsWith(".nds") || low.endsWith(".srl") -> "NDS"
            else -> normalizeConsole(fallback)
        }
    }

    fun filteredGames(consoleTag: String, favOnly: Boolean): List<GameRom> {
        val target = normalizeConsole(consoleTag)
        return games.filter { g ->
            val realTag = detectConsoleFromName(g.title + " " + g.uriString, g.consoleTag)
            if (favOnly) g.isFavorite else realTag.equals(target, ignoreCase = true)
        }
    }

    fun addSingleFileUri(ctx: Context, uriStr: String): Boolean {
        return addSingleFileUriWithFallback(ctx, uriStr, "NDS")
    }
    fun addSingleFileUriLegacy(ctx: Context, uriStr: String): Boolean {
        val name = androidx.documentfile.provider.DocumentFile.fromSingleUri(ctx, android.net.Uri.parse(uriStr))?.name ?: android.net.Uri.parse(uriStr).lastPathSegment ?: return false
        val rawTag = detectConsole(name) ?: "NDS"
        val tag = if (rawTag.equals("DS", true)) "NDS" else rawTag
        if (games.none { it.uriString == uriStr }) {
            games.add(GameRom(id = name.substringBeforeLast("."), title = name.substringBeforeLast("."), fileName = name, uriString = uriStr, consoleTag = tag))
        }
        return true
    }
    fun addFolderUri(ctx: Context, uriStr: String) {
            val prev = getStr(ctx, "saved_folders_v1", "").lines().filter { it.isNotEmpty() && it != uriStr }.toMutableList()
            prev.add(uriStr)
            setStr(ctx, "saved_folders_v1", prev.joinToString("\n"))
        }
    
    
        fun resolveDisplayName(ctx: Context, uri: android.net.Uri): String {
            try {
                ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val n = c.getString(idx)
                            if (!n.isNullOrBlank()) return n
                        }
                    }
                }
            } catch (_: Exception) {}
            val docName = androidx.documentfile.provider.DocumentFile.fromSingleUri(ctx, uri)?.name
            if (!docName.isNullOrBlank()) return docName
            return uri.lastPathSegment?.substringAfterLast('/') ?: "Juego_ROM"
        }
    
        fun addSingleFileUriWithFallback(ctx: Context, uriStr: String, fallbackConsole: String): Boolean {
            val uri = android.net.Uri.parse(uriStr)
            val name = resolveDisplayName(ctx, uri)
            val rawTag = detectConsole(name) ?: detectConsole(uri.toString()) ?: fallbackConsole
            val tag = normalizeConsole(rawTag, name)
            val cleanTitle = if (name.contains(".")) name.substringBeforeLast(".") else name
            var finalUri = uriStr
            var finalName = name
            try {
                val romsDir = java.io.File(ctx.getExternalFilesDir(null), "roms").apply { mkdirs() }
                val safeName = if (name.contains(".")) name else "$name.${tag.lowercase()}"
                val dest = java.io.File(romsDir, safeName)
                if (uri.scheme == "file" && uri.path != null) {
                    val srcFile = java.io.File(uri.path!!)
                    if (srcFile.exists()) {
                        finalUri = android.net.Uri.fromFile(srcFile).toString()
                        finalName = srcFile.name
                    }
                } else {
                    ctx.contentResolver.openInputStream(uri)?.use { inp ->
                        java.io.FileOutputStream(dest).use { out -> inp.copyTo(out, 262144) }
                    }
                    if (dest.exists() && dest.length() > 0L) {
                        finalUri = android.net.Uri.fromFile(dest).toString()
                        finalName = dest.name
                    }
                }
            } catch (_: Exception) {}
            games.removeAll { it.uriString == finalUri || it.uriString == uriStr }
            games.add(0, GameRom(id = cleanTitle, title = cleanTitle, fileName = finalName, uriString = finalUri, consoleTag = tag))
            saveLibrarySnapshot(ctx)
            return true
        }
    
    
        fun unpackBuiltinRoms(ctx: Context) {
            try {
                val list = ctx.assets.list("builtin_roms") ?: return
                val outDir = java.io.File(ctx.getExternalFilesDir(null), "roms").apply { mkdirs() }
                for (name in list) {
                    val dest = java.io.File(outDir, name)
                    if (!dest.exists() || dest.length() == 0L) {
                        ctx.assets.open("builtin_roms/$name").use { inp ->
                            java.io.FileOutputStream(dest).use { out -> inp.copyTo(out, 262144) }
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    
    
        fun importAndExtractUri(ctx: Context, uriStr: String, fallbackConsole: String): Int {
            val uri = android.net.Uri.parse(uriStr)
            val name = resolveDisplayName(ctx, uri)
            val low = name.lowercase()
            val romsDir = java.io.File(ctx.getExternalFilesDir(null), "roms").apply { mkdirs() }
    
            if (low.endsWith(".zip")) {
                var count = 0
                try {
                    ctx.contentResolver.openInputStream(uri)?.use { raw ->
                        java.util.zip.ZipInputStream(java.io.BufferedInputStream(raw, 262144)).use { zis ->
                            var ze = zis.nextEntry
                            while (ze != null) {
                                val zn = java.io.File(ze.name).name
                                val zlow = zn.lowercase()
                                if (!ze.isDirectory && (zlow.endsWith(".nds") || zlow.endsWith(".dsi") || zlow.endsWith(".gba") || zlow.endsWith(".3ds") || zlow.endsWith(".cci") || zlow.endsWith(".cxi") || zlow.endsWith(".3dsx") || zlow.endsWith(".cia"))) {
                                    val outFile = java.io.File(romsDir, zn)
                                    java.io.FileOutputStream(outFile).use { fos -> zis.copyTo(fos, 262144) }
                                    if (outFile.exists() && outFile.length() > 0L) {
                                        val rawTag = detectConsole(zn) ?: fallbackConsole
                                        val tag = if (rawTag.equals("DS", true)) "NDS" else rawTag
                                        val fUri = android.net.Uri.fromFile(outFile).toString()
                                        games.removeAll { it.uriString == fUri }
                                        games.add(0, GameRom(id = outFile.nameWithoutExtension, title = outFile.nameWithoutExtension, fileName = zn, uriString = fUri, consoleTag = tag))
                                        count++
                                    }
                                }
                                zis.closeEntry()
                                ze = zis.nextEntry
                            }
                        }
                    }
                } catch (_: Exception) {}
                if (count > 0) { saveLibrarySnapshot(ctx); return count }
            }
    
            if (low.endsWith(".7z")) {
                try {
                    val tmp7z = java.io.File(ctx.cacheDir, name)
                    ctx.contentResolver.openInputStream(uri)?.use { inp -> java.io.FileOutputStream(tmp7z).use { out -> inp.copyTo(out, 262144) } }
                    val ex = PrettaRomInspector.tryExtract7z(tmp7z, romsDir)
                    if (ex != null && ex.exists()) {
                        val rawTag = detectConsole(ex.name) ?: fallbackConsole
                        val tag = if (rawTag.equals("DS", true)) "NDS" else rawTag
                        val fUri = android.net.Uri.fromFile(ex).toString()
                        games.removeAll { it.uriString == fUri }
                        games.add(0, GameRom(id = ex.nameWithoutExtension, title = ex.nameWithoutExtension, fileName = ex.name, uriString = fUri, consoleTag = tag))
                        saveLibrarySnapshot(ctx)
                        return 1
                    }
                } catch (_: Exception) {}
            }
    
            return if (addSingleFileUriWithFallback(ctx, uriStr, fallbackConsole)) 1 else 0
        }
    
    

    fun importFolderTree(ctx: Context, treeUriStr: String): Int {
        var added = 0
        try {
            val tree = androidx.documentfile.provider.DocumentFile.fromTreeUri(ctx, android.net.Uri.parse(treeUriStr)) ?: return 0
            for (doc in tree.listFiles()) {
                val n = doc.name?.lowercase() ?: continue
                if (doc.isFile && (n.endsWith(".nds") || n.endsWith(".dsi") || n.endsWith(".gba") || n.endsWith(".3ds") || n.endsWith(".cci") || n.endsWith(".cxi") || n.endsWith(".3dsx") || n.endsWith(".zip") || n.endsWith(".7z") || n.endsWith(".cia"))) {
                    if (addSingleFileUriWithFallback(ctx, doc.uri.toString(), "NDS")) added++
                }
            }
            saveLibrarySnapshot(ctx)
        } catch (_: Exception) {}
        return added
    }

    fun importAndExtractUri(ctx: Context, uri: android.net.Uri, fallbackConsole: String = "NDS"): Int {
        return if (addSingleFileUriWithFallback(ctx, uri.toString(), fallbackConsole)) 1 else 0
    }

}
