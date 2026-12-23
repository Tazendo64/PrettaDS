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

    private fun reloadLibrary() {
        Thread {
            PrettaStore.scanAll(this)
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
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor(PrettaUiKit.BG_DEEP))
            setPadding(20, 18, 20, 18)
        }

        val sideNav = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = PrettaUiKit.proCardDrawable(20f, "#2E271E", 2)
            setPadding(16, 20, 16, 20)
            layoutParams = LinearLayout.LayoutParams(262, ViewGroup.LayoutParams.MATCH_PARENT).apply { rightMargin = 20 }
        }

        sideNav.addView(TextView(this).apply {
            text = "PRETTADS"
            setOnClickListener { PrettaRetroSfx.showGamerCard(this@MainActivity) }
            textSize = 20f
            PrettaUiKit.applyPixelStyle(this, true)
            setTextColor(Color.parseColor(PrettaUiKit.HONEY_LIGHT))
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 2)
        })
        sideNav.addView(TextView(this).apply {
            text = "V3.7.0 CARBON HONEY"
            textSize = 9f
            PrettaUiKit.applyPixelStyle(this, false)
            setTextColor(Color.parseColor(PrettaUiKit.TEXT_MUTED))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 18)
        })

        fun navPill(iconKey: String, label: String, active: Boolean, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 11f
                maxLines = 1
                PrettaUiKit.applyPixelStyle(this, active)
                setTextColor(if (active) Color.parseColor("#12100C") else Color.WHITE)
                gravity = Gravity.CENTER_VERTICAL
                compoundDrawablePadding = 14
                setCompoundDrawables(PrettaPixelIcons.whiteIcon(resources, iconKey, 30), null, null, null)
                setPadding(20, 14, 16, 14)
                background = if (active) PrettaUiKit.accentPillDrawable(16f) else GradientDrawable().apply {
                    cornerRadius = 16f; setColor(Color.parseColor("#1C1F29"))
                }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10 }
                PrettaUiKit.attachPressBounce(this)
                setOnClickListener { PrettaRetroSfx.playClick(this@MainActivity); onClick() }
            }
        }

        val consoles = listOf("NDS" to "NINTENDO DS", "DSi" to "NINTENDO DSi", "3DS" to "NINTENDO 3DS", "GBA" to "GBA")
        for ((tag, title) in consoles) {
            sideNav.addView(navPill(tag, title, !favoritesOnly && selectedConsole == tag) {
                favoritesOnly = false; historyOnly = false; deleteMode = false; selectedToDelete.clear(); selectedConsole = tag; buildSketchUi()
            })
        }
        sideNav.addView(navPill("STAR", PrettaLocale.t(this@MainActivity, "FAVORITES"), favoritesOnly && !historyOnly) {
            favoritesOnly = true; historyOnly = false; deleteMode = false; selectedToDelete.clear(); buildSketchUi()
        })
        sideNav.addView(navPill("NDS", PrettaLocale.t(this@MainActivity, "HISTORY"), historyOnly) {
            historyOnly = true; favoritesOnly = false; historyOnly = false; deleteMode = false; selectedToDelete.clear(); buildSketchUi()
        })

        sideNav.addView(navPill("STAR", "PANEL PRETTADS", true) {
            PrettaCommandPanel.show(this, selectedConsole)
        })
        sideNav.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, 0, 1f) })

        sideNav.addView(navPill("HOST", PrettaLocale.t(this@MainActivity, "HOST_SERVER"), false) {
            PrettaProTools.startWifiTransferServer(this)
        })
        sideNav.addView(navPill("TRASH", if (deleteMode) "${PrettaLocale.t(this@MainActivity, "DELETE")} (${selectedToDelete.size})" else PrettaLocale.t(this@MainActivity, "SELECT"), deleteMode) {
            if (deleteMode && selectedToDelete.isNotEmpty()) {
                PrettaStore.games.removeAll { selectedToDelete.contains(it.uriString) }
                selectedToDelete.clear(); deleteMode = false
            } else {
                deleteMode = !deleteMode; selectedToDelete.clear()
            }
            buildSketchUi()
        })
        sideNav.addView(navPill("GEAR", PrettaLocale.t(this@MainActivity, "SETTINGS"), false) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })

        root.addView(sideNav)

        val mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }

        val list = (if (historyOnly) PrettaStore.historyGames(this@MainActivity) else PrettaStore.filteredGames(selectedConsole, favoritesOnly)).filter {
            val customName = PrettaStore.getStr(this, "custom_title_${it.fileName}", it.title)
            searchQuery.isEmpty() || customName.contains(searchQuery, ignoreCase = true)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(6, 2, 6, 14)
        }
        val titleStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleStack.addView(TextView(this).apply {
            text = consoleFullName(selectedConsole); textSize = 20f; PrettaUiKit.applyPixelStyle(this, true); setTextColor(Color.WHITE)
        })
        titleStack.addView(TextView(this).apply {
            text = "${list.size} ${PrettaLocale.t(this@MainActivity, "ROMS_AVAIL")}"
            textSize = 10.5f; PrettaUiKit.applyPixelStyle(this, false); setTextColor(Color.parseColor(PrettaUiKit.TEXT_MUTED))
        })
        topBar.addView(titleStack)

        val addBtn = TextView(this).apply {
            text = PrettaLocale.t(this@MainActivity, "ADD_ROMS"); textSize = 12f; PrettaUiKit.applyPixelStyle(this, true)
            setTextColor(Color.parseColor("#12100C")); setPadding(26, 14, 26, 14)
            background = PrettaUiKit.accentPillDrawable(16f); PrettaUiKit.attachPressBounce(this)
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("IMPORTAR JUEGOS A PRETTADS")
                    .setItems(arrayOf("SELECCIONAR ARCHIVOS ROM (.NDS, .DSI, .3DS, .GBA, .ZIP)", "VINCULAR CARPETA DE JUEGOS")) { _, w ->
                        if (w == 0) singleRomPicker.launch(arrayOf("*/*")) else romFolderPicker.launch(null)
                    }.show()
            }
        }
        val webCatBtn = TextView(this).apply {
            text = "CATALOGO WEB"; textSize = 12f; PrettaUiKit.applyPixelStyle(this, true)
            setTextColor(Color.WHITE); setPadding(22, 14, 22, 14)
            background = PrettaUiKit.proCardDrawable(16f, "#E59A3C", 2); PrettaUiKit.attachPressBounce(this)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = 12 }
            setOnClickListener { PrettaRetroSfx.playClick(this@MainActivity); PrettaCatalogClient.openCatalogBrowser(this@MainActivity) }
        }
        val hostBtn = TextView(this).apply {
            text = "HOST"; textSize = 12f; PrettaUiKit.applyPixelStyle(this, true)
            setTextColor(Color.WHITE); setPadding(18, 14, 18, 14)
            background = PrettaUiKit.proCardDrawable(16f, "#4CAF50", 2); PrettaUiKit.attachPressBounce(this)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = 12 }
            setOnClickListener { PrettaRetroSfx.playClick(this@MainActivity); PrettaProTools.startWifiTransferServer(this@MainActivity) }
        }
        val refreshBtn = TextView(this).apply {
            text = "REFRESCAR"; textSize = 12f; PrettaUiKit.applyPixelStyle(this, true)
            setTextColor(Color.WHITE); setPadding(18, 14, 18, 14)
            background = PrettaUiKit.proCardDrawable(16f, "#3A3024", 2); PrettaUiKit.attachPressBounce(this)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = 12 }
            setOnClickListener { PrettaRetroSfx.playClick(this@MainActivity); Toast.makeText(this@MainActivity, "Escaneando ROMs...", Toast.LENGTH_SHORT).show(); reloadLibrary() }
        }
        topBar.addView(refreshBtn)
        topBar.addView(hostBtn)
        topBar.addView(webCatBtn)
        topBar.addView(addBtn); mainCol.addView(topBar)

        val searchEt = EditText(this).apply {
            hint = "${PrettaLocale.t(this@MainActivity, "SEARCH_IN")} ${consoleFullName(selectedConsole)}..."
            setText(searchQuery); setSelection(searchQuery.length)
            PrettaUiKit.applyPixelStyle(this, false)
            compoundDrawablePadding = 14
            setCompoundDrawables(PrettaPixelIcons.whiteIcon(resources, "SEARCH", 28), null, null, null)
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor(PrettaUiKit.TEXT_MUTED)); textSize = 12.5f
            setPadding(22, 14, 22, 14)
            background = PrettaUiKit.proCardDrawable(16f, "#3A3024", 2)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14 }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    val q = s?.toString()?.trim() ?: ""
                    if (q != searchQuery) { searchQuery = q; (mainCol.getChildAt(2) as? RecyclerView)?.adapter?.notifyDataSetChanged() }
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        mainCol.addView(searchEt)

        val cols = if (resources.displayMetrics.widthPixels >= 1500) 4 else 3
        val grid = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, cols)
            setHasFixedSize(true)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            adapter = object : RecyclerView.Adapter<GameVH>() {
                private fun currentItems() = (if (historyOnly) PrettaStore.historyGames(this@MainActivity) else PrettaStore.filteredGames(selectedConsole, favoritesOnly)).filter {
                    val cn = PrettaStore.getStr(this@MainActivity, "custom_title_${it.fileName}", it.title)
                    searchQuery.isEmpty() || cn.contains(searchQuery, ignoreCase = true)
                }
                override fun getItemCount(): Int = currentItems().size
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GameVH {
                    val card = LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(18, 18, 18, 16)
                        background = PrettaUiKit.proCardDrawable(18f, "#382E22", 2)
                        layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(10, 10, 10, 10) }
                    }
                    val badge = TextView(this@MainActivity).apply {
                        textSize = 15f; PrettaUiKit.applyPixelStyle(this, true); setTextColor(Color.WHITE); gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(124, 124).apply { bottomMargin = 12 }
                    }
                    val name = TextView(this@MainActivity).apply {
                        textSize = 12.5f; PrettaUiKit.applyPixelStyle(this, true); setTextColor(Color.WHITE); gravity = Gravity.CENTER
                        maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                    }
                    val meta = TextView(this@MainActivity).apply {
                        textSize = 10f; PrettaUiKit.applyPixelStyle(this, false); setTextColor(Color.parseColor(PrettaUiKit.HONEY_LIGHT)); gravity = Gravity.CENTER
                        setPadding(0, 4, 0, 0)
                    }
                    card.addView(badge); card.addView(name); card.addView(meta)
                    return GameVH(card, badge, name, meta)
                }

                override fun onBindViewHolder(holder: GameVH, position: Int) {
                    val item = currentItems()[position]
                    val customName = PrettaStore.getStr(this@MainActivity, "custom_title_${item.fileName}", item.title)
                    val mins = PrettaStore.getInt(this@MainActivity, "playtime_${item.fileName}", 0)
                    holder.name.text = customName
                    val rm = PrettaRomInspector.inspectHeader(this@MainActivity, item.uriString, item.consoleTag, item.fileName)
                    val idStr = if (rm.gameCode.isNotEmpty()) " [${rm.region} • ${rm.gameCode}]" else " [${rm.region}]"
                    holder.meta.text = if (mins > 0) "${item.consoleTag}$idStr // ${if (mins >= 60) String.format("%.1fH", mins / 60f) else "${mins}M"}" else "${item.consoleTag}$idStr"

                    val hex = when (item.consoleTag) { "3DS" -> "#E59A3C"; "GBA" -> "#B87A2E"; "DSi" -> "#D98E32"; else -> "#C9822B" }
                    val boxBmp = PrettaBoxartFetcher.getCachedBoxart(this@MainActivity, item.title, item.consoleTag) ?: PrettaRomBanner.getIcon(this@MainActivity, item.uriString, item.consoleTag)
                    if (boxBmp != null) {
                        holder.badge.text = ""; holder.badge.background = BitmapDrawable(resources, boxBmp)
                    } else {
                        holder.badge.text = item.consoleTag
                        holder.badge.background = GradientDrawable().apply { cornerRadius = 18f; setColor(Color.parseColor(hex)) }
                        PrettaBoxartFetcher.fetchAsync(this@MainActivity, item.title, item.consoleTag) { dlBmp ->
                            runOnUiThread { holder.badge.text = ""; holder.badge.background = BitmapDrawable(resources, dlBmp) }
                        }
                    }

                    PrettaUiKit.attachPressBounce(holder.card)
                    holder.card.alpha = if (deleteMode && selectedToDelete.contains(item.uriString)) 0.5f else 1.0f

                    holder.card.setOnLongClickListener {
                        val gbaGames = PrettaStore.games.filter { it.consoleTag == "GBA" }
                        val opts = if (item.consoleTag == "GBA") arrayOf(
                            if (item.isFavorite) "QUITAR DE FAVORITOS" else "ANADIR A FAVORITOS",
                            "EJECUTAR GBA DENTRO DE NINTENDO DS (SLOT-2)",
                            "EJECUTAR GBA EN MODO NINTENDO DSi",
                            "EJECUTAR GBA EN MODO NINTENDO 3DS",
                            "INSPECCIONAR CABECERA ROM",
                            "RENOMBRAR TITULO",
                            "CREAR ACCESO DIRECTO EN INICIO",
                            "TRANSFERIR PARTIDA (DS / DSi / 3DS)",
                            "RESPALDAR PARTIDA (.SAV) EN DRIVE",
                            "ELIMINAR ROM DE LA LISTA"
                        ) else arrayOf(
                            if (item.isFavorite) "QUITAR DE FAVORITOS" else "ANADIR A FAVORITOS",
                            "VINCULAR CARTUCHO GBA SLOT-2",
                            "INSPECCIONAR CABECERA ROM",
                            "RENOMBRAR TITULO",
                            "CREAR ACCESO DIRECTO EN INICIO",
                            "TRANSFERIR PARTIDA (DS / DSi / 3DS)",
                            "RESPALDAR PARTIDA (.SAV) EN DRIVE",
                            "ELIMINAR ROM DE LA LISTA"
                        )
                        AlertDialog.Builder(this@MainActivity).setTitle(customName).setItems(opts) { _, which ->
                            if (item.consoleTag == "GBA") {
                                when (which) {
                                    0 -> { PrettaStore.toggleFavorite(this@MainActivity, item); PrettaStore.saveLibrarySnapshot(this@MainActivity); buildSketchUi() }
                                    1 -> {
                                        PrettaStore.recordHistory(this@MainActivity, item.uriString)
                                        startActivity(Intent(this@MainActivity, GamePlayActivity::class.java).apply {
                                            putExtra("rom_title", customName + " (DS SLOT-2)")
                                            putExtra("rom_tag", "NDS")
                                            putExtra("rom_uri", "BIOS_BOOT_MODE")
                                            putExtra("slot2_uri", item.uriString)
                                        })
                                    }
                                    2 -> {
                                        PrettaStore.recordHistory(this@MainActivity, item.uriString)
                                        startActivity(Intent(this@MainActivity, GamePlayActivity::class.java).apply {
                                            putExtra("rom_title", customName + " (MODO DSi)")
                                            putExtra("rom_tag", "GBA")
                                            putExtra("rom_uri", item.uriString)
                            val linkedS2 = PrettaStore.getStr(this@MainActivity, "slot2_${item.fileName}", "")
                            if (linkedS2.isNotEmpty()) putExtra("slot2_uri", linkedS2)
                                            putExtra("host_console_skin", "DSi")
                                        })
                                    }
                                    3 -> {
                                        PrettaStore.recordHistory(this@MainActivity, item.uriString)
                                        startActivity(Intent(this@MainActivity, GamePlayActivity::class.java).apply {
                                            putExtra("rom_title", customName + " (MODO 3DS VC)")
                                            putExtra("rom_tag", "GBA")
                                            putExtra("rom_uri", item.uriString)
                                            putExtra("host_console_skin", "3DS")
                                        })
                                    }
                                    4 -> PrettaDsRomInspector.showRomDetails(this@MainActivity, customName, item.uriString, item.consoleTag)
                                    5 -> {
                                        val et = EditText(this@MainActivity).apply { setText(customName); PrettaUiKit.applyPixelStyle(this, false) }
                                        AlertDialog.Builder(this@MainActivity).setTitle("NUEVO NOMBRE").setView(et).setPositiveButton("GUARDAR") { _, _ ->
                                            val nt = et.text.toString().trim()
                                            if (nt.isNotEmpty()) { PrettaStore.setStr(this@MainActivity, "custom_title_${item.fileName}", nt); buildSketchUi() }
                                        }.setNegativeButton("CANCELAR", null).show()
                                    }
                                    6 -> {
                                        val scIntent = Intent(this@MainActivity, MainActivity::class.java).apply {
                                            action = Intent.ACTION_VIEW
                                            putExtra("shortcut_title", customName); putExtra("shortcut_tag", item.consoleTag); putExtra("shortcut_uri", item.uriString)
                                        }
                                        val icon = if (boxBmp != null) IconCompat.createWithBitmap(boxBmp) else IconCompat.createWithResource(this@MainActivity, R.drawable.ic_launcher)
                                        val scInfo = ShortcutInfoCompat.Builder(this@MainActivity, "rom_${item.fileName.hashCode()}").setShortLabel(customName).setIcon(icon).setIntent(scIntent).build()
                                        ShortcutManagerCompat.requestPinShortcut(this@MainActivity, scInfo, null)
                                    }
                                    7 -> PrettaSaveTransfer.showTransferDialog(this@MainActivity, customName, item.fileName, item.consoleTag)
                                    8 -> { Thread { PrettaCoreBridge.syncSavesToDrive(this@MainActivity) }.start(); Toast.makeText(this@MainActivity, "SINCRONIZANDO CON DRIVE...", Toast.LENGTH_SHORT).show() }
                                    9 -> { PrettaStore.games.removeAll { it.uriString == item.uriString }; PrettaStore.saveLibrarySnapshot(this@MainActivity); buildSketchUi() }
                                }
                                return@setItems
                            }
                            when (which) {
                                0 -> { PrettaStore.toggleFavorite(this@MainActivity, item); PrettaStore.saveLibrarySnapshot(this@MainActivity); buildSketchUi() }
                                1 -> {
                                    if (gbaGames.isEmpty()) Toast.makeText(this@MainActivity, "IMPORTA UN JUEGO .GBA PRIMERO", Toast.LENGTH_LONG).show()
                                    else {
                                        val names = arrayOf("NINGUNO (DESVINCULAR)") + gbaGames.map { it.title }.toTypedArray()
                                        AlertDialog.Builder(this@MainActivity).setTitle("CARTUCHO SLOT-2").setItems(names) { _, gIdx ->
                                            val chosen = if (gIdx == 0) "" else gbaGames[gIdx - 1].uriString
                                            PrettaStore.setStr(this@MainActivity, "slot2_${item.fileName}", chosen)
                                            Toast.makeText(this@MainActivity, if (gIdx == 0) "SLOT-2 DESVINCULADO" else "VINCULADO: ${names[gIdx]}", Toast.LENGTH_SHORT).show()
                                        }.show()
                                    }
                                }
                                2 -> {
                                    val et = EditText(this@MainActivity).apply { setText(customName); PrettaUiKit.applyPixelStyle(this, false) }
                                    AlertDialog.Builder(this@MainActivity).setTitle("NUEVO NOMBRE").setView(et).setPositiveButton("GUARDAR") { _, _ ->
                                        val nt = et.text.toString().trim()
                                        if (nt.isNotEmpty()) { PrettaStore.setStr(this@MainActivity, "custom_title_${item.fileName}", nt); buildSketchUi() }
                                    }.setNegativeButton("CANCELAR", null).show()
                                }
                                3 -> {
                                    val scIntent = Intent(this@MainActivity, MainActivity::class.java).apply {
                                        action = Intent.ACTION_VIEW
                                        putExtra("shortcut_title", customName); putExtra("shortcut_tag", item.consoleTag); putExtra("shortcut_uri", item.uriString)
                                    }
                                    val icon = if (boxBmp != null) IconCompat.createWithBitmap(boxBmp) else IconCompat.createWithResource(this@MainActivity, R.drawable.ic_launcher)
                                    val scInfo = ShortcutInfoCompat.Builder(this@MainActivity, "rom_${item.fileName.hashCode()}").setShortLabel(customName).setIcon(icon).setIntent(scIntent).build()
                                    ShortcutManagerCompat.requestPinShortcut(this@MainActivity, scInfo, null)
                                }
                                4 -> { Thread { PrettaCoreBridge.syncSavesToDrive(this@MainActivity) }.start(); Toast.makeText(this@MainActivity, "SINCRONIZANDO CON DRIVE...", Toast.LENGTH_SHORT).show() }
                                5 -> { PrettaStore.games.removeAll { it.uriString == item.uriString }; PrettaStore.saveLibrarySnapshot(this@MainActivity); buildSketchUi() }
                            }
                        }.show()
                        true
                    }

                    holder.card.setOnClickListener {
                        if (deleteMode) {
                            if (selectedToDelete.contains(item.uriString)) selectedToDelete.remove(item.uriString) else selectedToDelete.add(item.uriString)
                            buildSketchUi()
                        } else {
                            PrettaStore.recordHistory(this@MainActivity, item.uriString)
                            PrettaStore.saveLibrarySnapshot(this@MainActivity)
                            startActivity(Intent(this@MainActivity, GamePlayActivity::class.java).apply {
                                putExtra("rom_title", customName)
                                putExtra("rom_tag", PrettaStore.detectConsole(item.fileName) ?: item.consoleTag)
                                putExtra("rom_uri", item.uriString)
                                putExtra("slot2_uri", PrettaStore.getStr(this@MainActivity, "slot2_${item.fileName}", ""))
                            })
                        }
                    }
                }
            }
        }
        mainCol.addView(grid)
        root.addView(mainCol)
        val cornerLogo = android.widget.ImageView(this).apply {
            setImageResource(R.drawable.prettads_logo)
            alpha = 0.85f
            isClickable = false
            isFocusable = false
        }
        val d = resources.displayMetrics.density
        val logoLp = FrameLayout.LayoutParams((42 * d).toInt(), (42 * d).toInt(), Gravity.BOTTOM or Gravity.END).apply {
            setMargins(0, 0, (14 * d).toInt(), (14 * d).toInt())
        }
        root.addView(cornerLogo, logoLp)
        setContentView(root)
    }

    class GameVH(val card: LinearLayout, val badge: TextView, val name: TextView, val meta: TextView) : RecyclerView.ViewHolder(card)
}
