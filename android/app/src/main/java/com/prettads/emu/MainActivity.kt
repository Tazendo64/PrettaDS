package com.prettads.emu

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {
    private var selectedConsole = "NDS"
    private var favoritesOnly = false
    private var historyOnly = false
    private var deleteMode = false
    private var searchQuery = ""
    private val selectedToDelete = mutableSetOf<String>()

    private val romFolderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            PrettaStore.addFolderUri(this, uri.toString())
            Toast.makeText(this, "CARPETA VINCULADA. ESCANEANDO...", Toast.LENGTH_SHORT).show()
            reloadLibrary()
        }
    }

    private val singleRomPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) {
            var added = 0
            for (u in uris) {
                try { contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
                added += PrettaStore.importAndExtractUri(this, u.toString(), selectedConsole)
            }
            Toast.makeText(this, if (added > 0) "$added JUEGO(S) AGREGADOS" else "SIN ARCHIVOS VALIDOS", Toast.LENGTH_SHORT).show()
            if (added > 0 && PrettaStore.games.isNotEmpty()) {
                selectedConsole = PrettaStore.normalizeConsole(PrettaStore.games[0].consoleTag, PrettaStore.games[0].fileName)
                favoritesOnly = false; historyOnly = false
            }
            buildSketchUi()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
                super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && !android.os.Environment.isExternalStorageManager()) {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, android.net.Uri.parse("package:$packageName")))
                android.widget.Toast.makeText(this, "Activa 'Permitir acceso para administrar todos los archivos' y regresa", android.widget.Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                startActivity(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }
        val scUri = intent.getStringExtra("shortcut_uri") ?: ""
        if (scUri.isNotEmpty()) {
            startActivity(Intent(this, GamePlayActivity::class.java).apply {
                putExtra("rom_title", intent.getStringExtra("shortcut_title") ?: "JUEGO")
                putExtra("rom_tag", intent.getStringExtra("shortcut_tag") ?: "NDS")
                putExtra("rom_uri", scUri)
            })
        }
        PrettaStore.restoreLibrarySnapshot(this)
        buildSketchUi()
        Thread { PrettaBiosManager.syncFromCommonFolders(this) }.start()
        reloadLibrary()
    }

    override fun onResume() {
        val bl = java.io.File(filesDir, "last_boot.log")
        if (bl.exists()) {
            val txtLog = bl.readText()
            bl.delete()
            if (txtLog.contains("CRASH") || txtLog.contains("PREP")) {
                AlertDialog.Builder(this).setTitle("Diagnóstico de Arranque").setMessage(txtLog.take(1500)).setPositiveButton("OK", null).show()
            }
        }
        super.onResume()
        buildSketchUi()
    }

    private fun syncCustomBiosFolders() {
        val sysDir = java.io.File(getExternalFilesDir(null), "sysdata").apply { mkdirs() }
        val gbaBiosDir = java.io.File("/storage/emulated/0/GBA Bios")
        if (gbaBiosDir.exists() && gbaBiosDir.isDirectory) {
            val bin = gbaBiosDir.listFiles()?.firstOrNull { it.isFile && (it.extension.lowercase() == "bin" || it.extension.lowercase() == "rom") }
            if (bin != null) {
                val dst = java.io.File(sysDir, "gba_bios.bin")
                if (!dst.exists() || dst.length() != bin.length()) bin.copyTo(dst, overwrite = true)
            }
        }
        val dsiBiosDir = java.io.File("/storage/emulated/0/Nintendo DSi Bios and Firmware")
        if (dsiBiosDir.exists() && dsiBiosDir.isDirectory) {
            dsiBiosDir.listFiles()?.forEach { f ->
                if (!f.isFile) return@forEach
                val low = f.name.lowercase()
                val dstName = when {
                    "bios7" in low -> "dsi_bios7.bin"
                    "bios9" in low -> "dsi_bios9.bin"
                    "firmware" in low -> "dsi_firmware.bin"
                    "nand" in low -> "dsi_nand.bin"
                    else -> ""
                }
                if (dstName.isNotEmpty()) {
                    val dst = java.io.File(sysDir, dstName)
                    if (!dst.exists() || dst.length() != f.length()) f.copyTo(dst, overwrite = true)
                }
            }
        }
        val dsBiosDir = java.io.File("/storage/emulated/0/NDS Bios + Firmware")
        if (dsBiosDir.exists() && dsBiosDir.isDirectory) {
            dsBiosDir.listFiles()?.forEach { f ->
                if (!f.isFile) return@forEach
                val low = f.name.lowercase()
                val dstName = when {
                    "bios7" in low -> "bios7.bin"
                    "bios9" in low -> "bios9.bin"
                    "firmware" in low -> "firmware.bin"
                    else -> ""
                }
                if (dstName.isNotEmpty()) {
                    val dst = java.io.File(sysDir, dstName)
                    if (!dst.exists() || dst.length() != f.length()) f.copyTo(dst, overwrite = true)
                }
            }
        }
    }

    private fun isDsiEnhancedHeader(f: java.io.File): Boolean {
        return try {
            java.io.RandomAccessFile(f, "r").use { raf ->
                if (raf.length() < 0x20) return false
                raf.seek(0x12)
                val unitCode = raf.read()
                unitCode == 0x02 || unitCode == 0x03
            }
        } catch (_: Exception) { false }
    }

    private fun scanRealStorageFolders() {
        syncCustomBiosFolders()
        val folders = listOf(
            "/storage/emulated/0/3DS Games" to "3DS",
            "/storage/emulated/0/CIA" to "3DS",
            "/storage/emulated/0/DS Games" to "NDS",
            "/storage/emulated/0/NDSi Games" to "DSi",
            "/storage/emulated/0/GBA Games" to "GBA",
            "/storage/emulated/0/Download" to ""
        )
        val validExts = setOf("3ds", "cci", "cia", "cxi", "app", "nds", "dsi", "srl", "gba", "gb", "gbc")
        for ((dirPath, forcedTag) in folders) {
            val dir = java.io.File(dirPath)
            if (!dir.exists() || !dir.isDirectory) continue
            dir.listFiles()?.forEach { f ->
                if (!f.isFile) return@forEach
                val ext = f.extension.lowercase()
                if (ext !in validExts) return@forEach
                val low = f.name.lowercase()
                if (low.contains("bios") || low.contains("firmware") || low.contains("nand") || low.contains("boot9") || low.contains("boot11") || low.contains("otp") || low.contains("seeddb")) return@forEach
                val tag = if (forcedTag.isNotEmpty()) forcedTag else when {
                    ext in setOf("3ds", "cci", "cia", "cxi", "app") -> "3DS"
                    ext in setOf("dsi", "srl") -> "DSi"
                    ext in setOf("gba", "gb", "gbc") -> "GBA"
                    ext == "nds" && isDsiEnhancedHeader(f) -> "DSi"
                    ext == "nds" && isDsiEnhancedHeader(f) -> "DSi"
                    else -> "NDS"
                }
                val uriStr = android.net.Uri.fromFile(f).toString()
                val existingIdx = PrettaStore.games.indexOfFirst { it.uriString == uriStr || it.fileName == f.name }
                if (existingIdx >= 0 && tag == "DSi" && PrettaStore.games[existingIdx].consoleTag != "DSi") {
                    val oldG = PrettaStore.games[existingIdx]
                    PrettaStore.games[existingIdx] = oldG.copy(consoleTag = "DSi")
                }
                if (existingIdx < 0) {
                    PrettaStore.games.add(
                        GameRom(
                            id = f.nameWithoutExtension,
                            title = f.nameWithoutExtension,
                            fileName = f.name,
                            uriString = uriStr,
                            consoleTag = tag,
                            isFavorite = false
                        )
                    )
                }
            }
        }
    }

    private fun reloadLibrary() {
        Thread {
            PrettaStore.scanAll(this)
            scanRealStorageFolders()
            PrettaStore.saveLibrarySnapshot(this)
            runOnUiThread { buildSketchUi() }
        }.start()
    }

    private fun consoleFullName(tag: String): String = when {
        historyOnly -> "HISTORIAL RECIENTE"
        favoritesOnly -> "FAVORITOS"
        tag == "DSi" -> "NINTENDO DSi"
        tag == "3DS" -> "NINTENDO 3DS"
        tag == "GBA" -> "GAME BOY ADVANCE"
        else -> "NINTENDO DS"
    }

    private fun buildSketchUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(PrettaUiKit.BG_DEEP))
            setPadding(16, 16, 16, 16)
        }

        // Top Header Bar with title, quick actions (Settings, Import ROMs) without full redraw
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 4, 8, 12)
        }

        val titleStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleStack.addView(TextView(this).apply {
            text = "PRETTADS"
            textSize = 22f
            PrettaUiKit.applyPixelStyle(this, true)
            setTextColor(Color.parseColor(PrettaUiKit.HONEY_LIGHT))
            setOnClickListener { PrettaRetroSfx.showGamerCard(this@MainActivity) }
        })
        titleStack.addView(TextView(this).apply {
            text = "V1.4.5 CARBON HONEY • ${PrettaStore.games.size} JUEGOS"
            textSize = 10.5f
            PrettaUiKit.applyPixelStyle(this, false)
            setTextColor(Color.parseColor(PrettaUiKit.TEXT_MUTED))
        })
        topBar.addView(titleStack)

        // Action Buttons: Import ROMs & Settings
        val importBtn = TextView(this).apply {
            text = PrettaLocale.t(this@MainActivity, "ADD_ROMS")
            textSize = 12f
            PrettaUiKit.applyPixelStyle(this, true)
            setTextColor(Color.parseColor("#12100C"))
            setPadding(20, 12, 20, 12)
            background = PrettaUiKit.accentPillDrawable(16f)
            PrettaUiKit.attachPressBounce(this)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = 8 }
            setOnClickListener {
                val storageRoot = java.io.File("/storage/emulated/0")
                    val subDirs = storageRoot.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.sortedBy { it.name.lowercase() } ?: emptyList()
                    val dirNames = (listOf("ESCANEAR TODAS MIS CARPETAS DE JUEGOS") + subDirs.map { "Carpeta: " + it.name }).toTypedArray()
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Explorar Almacenamiento Interno (/storage/emulated/0)")
                        .setItems(dirNames) { _, dIdx ->
                            Thread {
                                if (dIdx == 0) {
                                    scanRealStorageFolders()
                                } else {
                                    val chosenDir = subDirs[dIdx - 1]
                                    val validExts = setOf("3ds", "cci", "cia", "cxi", "app", "nds", "dsi", "srl", "gba", "gb", "gbc")
                                    chosenDir.walkTopDown().maxDepth(3).forEach { f ->
                                        if (f.isFile && f.extension.lowercase() in validExts) {
                                            val ext = f.extension.lowercase()
                                            val tag = when {
                                                ext in setOf("3ds", "cci", "cia", "cxi", "app") -> "3DS"
                                                ext in setOf("dsi", "srl") -> "DSi"
                                                ext in setOf("gba", "gb", "gbc") -> "GBA"
                                                ext == "nds" && isDsiEnhancedHeader(f) -> "DSi"
                                                else -> "NDS"
                                            }
                                            val uriStr = android.net.Uri.fromFile(f).toString()
                                            if (PrettaStore.games.none { it.uriString == uriStr || it.fileName == f.name }) {
                                                PrettaStore.games.add(GameRom(f.nameWithoutExtension, f.nameWithoutExtension, f.name, uriStr, tag, false))
                                            }
                                        }
                                    }
                                }
                                PrettaStore.saveLibrarySnapshot(this@MainActivity)
                                runOnUiThread {
                                    buildSketchUi()
                                    android.widget.Toast.makeText(this@MainActivity, "Biblioteca: ${PrettaStore.games.size} juegos listos", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }.start()
                        }
                        .setNegativeButton("Cerrar", null)
                        .show()
            }
        }
        val settingsBtn = TextView(this).apply {
            text = "AJUSTES"
            textSize = 12f
            PrettaUiKit.applyPixelStyle(this, true)
            setTextColor(Color.WHITE)
            setPadding(18, 12, 18, 12)
            background = PrettaUiKit.proCardDrawable(16f, "#3A3024", 2)
            PrettaUiKit.attachPressBounce(this)
            setOnClickListener {
                PrettaRetroSfx.playClick(this@MainActivity)
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
        }
        topBar.addView(importBtn)
        topBar.addView(settingsBtn)
        root.addView(topBar)

        // Clean Console Tabs / Filters Bar (Todas, GBA, NDS, DSi, 3DS, Favoritos, Historial)
        val tabsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 12 }
        }
        val tabsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun filterTab(label: String, active: Boolean, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 11.5f
                maxLines = 1
                PrettaUiKit.applyPixelStyle(this, active)
                setTextColor(if (active) Color.parseColor("#12100C") else Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(18, 10, 18, 10)
                background = if (active) PrettaUiKit.accentPillDrawable(16f) else GradientDrawable().apply {
                    cornerRadius = 16f; setColor(Color.parseColor("#1C1F29"))
                }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = 8 }
                PrettaUiKit.attachPressBounce(this)
                setOnClickListener { PrettaRetroSfx.playClick(this@MainActivity); onClick() }
            }
        }

        // Tabs definitions: "TODAS", "NDS", "DSi", "3DS", "GBA", "FAVORITOS", "HISTORIAL"
        tabsLayout.addView(filterTab("TODAS", !favoritesOnly && !historyOnly && selectedConsole == "ALL") {
            favoritesOnly = false; historyOnly = false; selectedConsole = "ALL"; buildSketchUi()
        })
        tabsLayout.addView(filterTab("NINTENDO DS", !favoritesOnly && !historyOnly && selectedConsole == "NDS") {
            favoritesOnly = false; historyOnly = false; selectedConsole = "NDS"; buildSketchUi()
        })
        tabsLayout.addView(filterTab("NINTENDO DSi", !favoritesOnly && !historyOnly && selectedConsole == "DSi") {
            favoritesOnly = false; historyOnly = false; selectedConsole = "DSi"; buildSketchUi()
        })
        tabsLayout.addView(filterTab("NINTENDO 3DS", !favoritesOnly && !historyOnly && selectedConsole == "3DS") {
            favoritesOnly = false; historyOnly = false; selectedConsole = "3DS"; buildSketchUi()
        })
        tabsLayout.addView(filterTab("GAME BOY ADVANCE", !favoritesOnly && !historyOnly && selectedConsole == "GBA") {
            favoritesOnly = false; historyOnly = false; selectedConsole = "GBA"; buildSketchUi()
        })
        tabsLayout.addView(filterTab(PrettaLocale.t(this, "FAVORITES"), favoritesOnly && !historyOnly) {
            favoritesOnly = true; historyOnly = false; buildSketchUi()
        })
        tabsLayout.addView(filterTab(PrettaLocale.t(this, "HISTORY"), historyOnly) {
            historyOnly = true; favoritesOnly = false; buildSketchUi()
        })

        tabsScroll.addView(tabsLayout)
        root.addView(tabsScroll)

        // Search bar
        val searchEt = EditText(this).apply {
            hint = "Buscar juegos..."
            setText(searchQuery); setSelection(searchQuery.length)
            PrettaUiKit.applyPixelStyle(this, false)
            compoundDrawablePadding = 12
            setCompoundDrawables(PrettaPixelIcons.whiteIcon(resources, "SEARCH", 26), null, null, null)
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor(PrettaUiKit.TEXT_MUTED)); textSize = 12f
            setPadding(18, 12, 18, 12)
            background = PrettaUiKit.proCardDrawable(16f, "#2A2219", 2)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14 }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    val q = s?.toString()?.trim() ?: ""
                    if (q != searchQuery) { searchQuery = q; (root.getChildAt(3) as? RecyclerView)?.adapter?.notifyDataSetChanged() }
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        root.addView(searchEt)

        // Material 3 Grid Adapter & RecyclerView for games
        val cols = if (resources.displayMetrics.widthPixels >= 1500) 4 else 3
        val grid = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, cols)
            setHasFixedSize(true)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            adapter = object : RecyclerView.Adapter<GameVH>() {
                private fun currentItems(): List<GameRom> {
                    val baseList = when {
                        historyOnly -> PrettaStore.historyGames(this@MainActivity)
                        favoritesOnly -> PrettaStore.games.filter { it.isFavorite }
                        selectedConsole == "ALL" -> PrettaStore.games
                        else -> PrettaStore.filteredGames(selectedConsole, false)
                    }
                    return baseList.filter {
                        val customName = PrettaStore.getStr(this@MainActivity, "custom_title_${it.fileName}", it.title)
                        searchQuery.isEmpty() || customName.contains(searchQuery, ignoreCase = true)
                    }
                }
                override fun getItemCount(): Int = currentItems().size
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GameVH {
                    val card = LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_HORIZONTAL
                        setPadding(14, 14, 14, 14)
                        background = PrettaUiKit.proCardDrawable(18f, "#2E271E", 2)
                        layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(8, 8, 8, 8) }
                    }
                    val badge = TextView(this@MainActivity).apply {
                        textSize = 14f; PrettaUiKit.applyPixelStyle(this, true); setTextColor(Color.WHITE); gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(110, 110).apply { bottomMargin = 10 }
                    }
                    val name = TextView(this@MainActivity).apply {
                        textSize = 12f; PrettaUiKit.applyPixelStyle(this, true); setTextColor(Color.WHITE); gravity = Gravity.CENTER
                        maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                    }
                    val meta = TextView(this@MainActivity).apply {
                        textSize = 9.5f; PrettaUiKit.applyPixelStyle(this, false); setTextColor(Color.parseColor(PrettaUiKit.HONEY_LIGHT)); gravity = Gravity.CENTER
                        setPadding(0, 2, 0, 8)
                    }
                    val playBtn = TextView(this@MainActivity).apply {
                        text = "▶ JUGAR"
                        textSize = 11f
                        PrettaUiKit.applyPixelStyle(this, true)
                        setTextColor(Color.parseColor("#12100C"))
                        gravity = Gravity.CENTER
                        setPadding(14, 8, 14, 8)
                        background = PrettaUiKit.accentPillDrawable(12f)
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    }
                    card.addView(badge); card.addView(name); card.addView(meta); card.addView(playBtn)
                    return GameVH(card, badge, name, meta, playBtn)
                }

                override fun onBindViewHolder(holder: GameVH, position: Int) {
                    val item = currentItems()[position]
                    val customName = PrettaStore.getStr(this@MainActivity, "custom_title_${item.fileName}", item.title)
                    val mins = PrettaStore.getInt(this@MainActivity, "playtime_${item.fileName}", 0)
                    holder.name.text = customName
                    val rm = PrettaRomInspector.inspectHeader(this@MainActivity, item.uriString, item.consoleTag, item.fileName)
                    val idStr = if (rm.gameCode.isNotEmpty()) " [${rm.region}]" else ""
                    holder.meta.text = if (mins > 0) "${item.consoleTag}$idStr • ${if (mins >= 60) String.format("%.1fH", mins / 60f) else "${mins}M"}" else "${item.consoleTag}$idStr"

                    val hex = when (item.consoleTag) { "3DS" -> "#E59A3C"; "GBA" -> "#B87A2E"; "DSi" -> "#D98E32"; else -> "#C9822B" }
                    val boxBmp = PrettaBoxartFetcher.getCachedBoxart(this@MainActivity, item.title, item.consoleTag) ?: PrettaRomBanner.getIcon(this@MainActivity, item.uriString, item.consoleTag)
                    if (boxBmp != null) {
                        holder.badge.text = ""; holder.badge.background = BitmapDrawable(resources, boxBmp)
                    } else {
                        holder.badge.text = item.consoleTag
                        holder.badge.background = GradientDrawable().apply { cornerRadius = 16f; setColor(Color.parseColor(hex)) }
                        PrettaBoxartFetcher.fetchAsync(this@MainActivity, item.title, item.consoleTag) { dlBmp ->
                            runOnUiThread { holder.badge.text = ""; holder.badge.background = BitmapDrawable(resources, dlBmp) }
                        }
                    }

                    val launchGame = {
                        PrettaStore.recordHistory(this@MainActivity, item.uriString)
                        PrettaStore.saveLibrarySnapshot(this@MainActivity)
                        startActivity(Intent(this@MainActivity, GamePlayActivity::class.java).apply {
                            putExtra("rom_title", customName)
                            putExtra("rom_tag", PrettaStore.detectConsole(item.fileName) ?: item.consoleTag)
                            putExtra("rom_uri", item.uriString)
                val linkedS2 = getSharedPreferences("prettads_prefs", android.content.Context.MODE_PRIVATE).getString("slot2_${item.id}", "") ?: ""
                if (linkedS2.isNotEmpty()) putExtra("slot2_uri", linkedS2)
                            putExtra("slot2_uri", PrettaStore.getStr(this@MainActivity, "slot2_${item.fileName}", ""))
                        })
                    }

                    holder.playBtn.setOnClickListener { PrettaRetroSfx.playClick(this@MainActivity); launchGame() }
                    holder.card.setOnClickListener { launchGame() }

                    holder.card.setOnLongClickListener {
                        val opts = arrayOf(
                            if (item.isFavorite) "QUITAR DE FAVORITOS" else "AÑADIR A FAVORITOS",
                            "RENOMBRAR TÍTULO",
                            "INSPECCIONAR CABECERA",
                            "CREAR ACCESO DIRECTO",
                            "ELIMINAR ROM",
                            "VINCULAR CARTUCHO GBA (2DA RANURA / SLOT-2)"
                        )
                        AlertDialog.Builder(this@MainActivity).setTitle(customName).setItems(opts) { _, which ->
                            when (which) {
                                0 -> { PrettaStore.toggleFavorite(this@MainActivity, item); PrettaStore.saveLibrarySnapshot(this@MainActivity); buildSketchUi() }
                                1 -> {
                                    val et = EditText(this@MainActivity).apply { setText(customName); PrettaUiKit.applyPixelStyle(this, false) }
                                    AlertDialog.Builder(this@MainActivity).setTitle("NUEVO NOMBRE").setView(et).setPositiveButton("GUARDAR") { _, _ ->
                                        val nt = et.text.toString().trim()
                                        if (nt.isNotEmpty()) { PrettaStore.setStr(this@MainActivity, "custom_title_${item.fileName}", nt); buildSketchUi() }
                                    }.setNegativeButton("CANCELAR", null).show()
                                }
                                2 -> PrettaDsRomInspector.showRomDetails(this@MainActivity, customName, item.uriString, item.consoleTag)
                                3 -> {
                                    val scIntent = Intent(this@MainActivity, MainActivity::class.java).apply {
                                        action = Intent.ACTION_VIEW
                                        putExtra("shortcut_title", customName); putExtra("shortcut_tag", item.consoleTag); putExtra("shortcut_uri", item.uriString)
                                    }
                                    val icon = if (boxBmp != null) IconCompat.createWithBitmap(boxBmp) else IconCompat.createWithResource(this@MainActivity, R.drawable.ic_launcher)
                                    val scInfo = ShortcutInfoCompat.Builder(this@MainActivity, "rom_${item.fileName.hashCode()}").setShortLabel(customName).setIcon(icon).setIntent(scIntent).build()
                                    ShortcutManagerCompat.requestPinShortcut(this@MainActivity, scInfo, null)
                                }
                                4 -> {
                                    PrettaStore.games.removeAll { it.uriString == item.uriString }
                                    PrettaStore.saveLibrarySnapshot(this@MainActivity)
                                    buildSketchUi()
                                }
                            
                            5 -> {
                                val gbaList = PrettaStore.games.filter { it.consoleTag == "GBA" || it.fileName.lowercase().endsWith(".gba") }
                                if (gbaList.isNotEmpty()) {
                                    val gNames = gbaList.map { it.title }.toTypedArray()
                                    AlertDialog.Builder(this@MainActivity)
                                        .setTitle("Elegir Cartucho GBA para Slot-2")
                                        .setItems(gNames) { _, gIdx ->
                                            val chosenGba = gbaList[gIdx]
                                            val realPath = android.net.Uri.parse(chosenGba.uriString).path ?: chosenGba.uriString
                                            getSharedPreferences("prettads_prefs", android.content.Context.MODE_PRIVATE)
                                                .edit().putString("slot2_${item.id}", realPath).apply()
                                            android.widget.Toast.makeText(this@MainActivity, "Slot-2 vinculado: ${chosenGba.title}", android.widget.Toast.LENGTH_LONG).show()
                                        }
                                        .setNegativeButton("Cancelar", null).show()
                                } else {
                                    android.widget.Toast.makeText(this@MainActivity, "No hay ROMs de GBA en la biblioteca", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
}
                        }.show()
                        true
                    }
                }
            }
        }
        root.addView(grid)
        setContentView(root)
    }

    class GameVH(val card: LinearLayout, val badge: TextView, val name: TextView, val meta: TextView, val playBtn: TextView) : RecyclerView.ViewHolder(card)

    }
