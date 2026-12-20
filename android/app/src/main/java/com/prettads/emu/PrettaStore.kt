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
    val games = mutableListOf<GameRom>()

    fun getPrefs(ctx: Context) = ctx.getSharedPreferences("prettads_prefs", Context.MODE_PRIVATE)

    fun isLightTheme(ctx: Context) = getPrefs(ctx).getBoolean("light_theme", false)
    fun setLightTheme(ctx: Context, light: Boolean) = getPrefs(ctx).edit().putBoolean("light_theme", light).apply()

    fun getBool(ctx: Context, key: String, def: Boolean = false) = getPrefs(ctx).getBoolean(key, def)
    fun setBool(ctx: Context, key: String, v: Boolean) = getPrefs(ctx).edit().putBoolean(key, v).apply()

    fun getInt(ctx: Context, key: String, def: Int = 0) = getPrefs(ctx).getInt(key, def)
    fun setInt(ctx: Context, key: String, v: Int) = getPrefs(ctx).edit().putInt(key, v).apply()

    fun getStr(ctx: Context, key: String, def: String) = getPrefs(ctx).getString(key, def) ?: def
    fun setStr(ctx: Context, key: String, v: String) = getPrefs(ctx).edit().putString(key, v).apply()

    fun detectConsole(name: String): String? {
        val low = name.lowercase()
        return when {
            low.endsWith(".gba") -> "GBA"
            low.endsWith(".nds") -> "NDS"
            low.endsWith(".dsi") || low.endsWith(".app") -> "DSi"
            low.endsWith(".3ds") || low.endsWith(".cci") -> "3DS"
            else -> null
        }
    }

    fun scanAll(ctx: Context) {
        restoreLibrarySnapshot(ctx)
        val favSet = getPrefs(ctx).getStringSet("favorites", emptySet()) ?: emptySet()
        games.clear()

        // 1. Escanear carpeta interna y /sdcard/Download
        val localDirs = listOfNotNull(
            File(ctx.getExternalFilesDir(null), "ROMs"),
            File("/sdcard/Download"),
            File("/sdcard/ROMs")
        )
        for (dir in localDirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            dir.walkTopDown().maxDepth(3).forEach { f ->
                if (f.isFile) {
                    val tag = detectConsole(f.name)
                    if (tag != null && games.none { it.fileName == f.name }) {
                        games.add(GameRom(f.absolutePath, f.nameWithoutExtension, f.name, Uri.fromFile(f).toString(), tag, favSet.contains(f.name)))
                    }
                }
            }
        }

        // 2. Escanear carpeta SAF elegida por el usuario (Android 11-15+)
        val treeUriStr = getStr(ctx, "saf_folder_uri", "")
        if (treeUriStr.isNotEmpty()) {
            try {
                val tree = DocumentFile.fromTreeUri(ctx, Uri.parse(treeUriStr))
                tree?.listFiles()?.forEach { doc ->
                    val name = doc.name ?: return@forEach
                    val tag = detectConsole(name)
                    if (doc.isFile && tag != null && games.none { it.fileName == name }) {
                        val title = name.substringBeforeLast('.')
                        games.add(GameRom(doc.uri.toString(), title, name, doc.uri.toString(), tag, favSet.contains(name)))
                    }
                }
            } catch (_: Exception) {}
        }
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
                if (p.size >= 4 && games.none { it.uriString == p[0] }) {
                    games.add(GameRom(p[2], p[1], p[3], p[0], "" , "" , favSet.contains(p[0])))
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


    fun filteredGames(consoleTag: String, favOnly: Boolean): List<GameRom> {
        return games.filter { g -> if (favOnly) g.isFavorite else g.consoleTag.equals(consoleTag, ignoreCase = true) }
    }


    fun addSingleFileUri(ctx: Context, uriStr: String): Boolean {
        val name = androidx.documentfile.provider.DocumentFile.fromSingleUri(ctx, android.net.Uri.parse(uriStr))?.name ?: android.net.Uri.parse(uriStr).lastPathSegment ?: return false
        val tag = detectConsole(name) ?: return false
        if (games.none { it.uriString == uriStr }) {
            games.add(GameRom(name.substringBeforeLast("."), name, tag, uriStr, "", false))
        }
        return true
    }


    fun addFolderUri(ctx: Context, uriStr: String) {
        val prev = getStr(ctx, "saved_folders_v1", "").lines().filter { it.isNotEmpty() && it != uriStr }.toMutableList()
        prev.add(uriStr)
        setStr(ctx, "saved_folders_v1", prev.joinToString("\n"))
    }

}
