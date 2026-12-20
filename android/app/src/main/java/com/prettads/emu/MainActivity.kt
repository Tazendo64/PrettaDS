package com.prettads.emu

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {
    private var selectedConsole = "DS"
    private var favoritesOnly = false
    private var deleteMode = false
    private var searchQuery = ""
    private val selectedForDelete = mutableSetOf<String>()
    private lateinit var recycler: RecyclerView
    private lateinit var emptyHint: TextView

    // 1. Open resource files -> enfocado en carpetas completas
    private val pickResourceFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            PrettaStore.setStr(this, "saf_folder_uri", uri.toString())
            val biosCount = PrettaBiosManager.importFromTreeUri(this, uri)
            reloadGames()
            val extra = if (biosCount > 0) " ($biosCount archivos BIOS/Firmware detectados)" else ""
            Toast.makeText(this, "Carpeta vinculada$extra", Toast.LENGTH_LONG).show()
        }
    }

    // 2. Open specific Roms (verde) -> archivos libres + cambio automatico de consola + iniciar al toque
    private val pickFreeFilesLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) {
            var lastAddedName = ""
            for (u in uris) {
                if (importUriFile(u, "ROMs")) {
                    lastAddedName = DocumentFile.fromSingleUri(this, u)?.name ?: ""
                }
            }
            if (lastAddedName.isNotEmpty()) {
                val detected = PrettaStore.detectConsole(lastAddedName)
                if (detected != null) {
                    favoritesOnly = false
                    selectedConsole = detected
                }
                buildSketchUi()
                val addedRom = PrettaStore.games.find { it.fileName == lastAddedName }
                if (addedRom != null) {
                    AlertDialog.Builder(this)
                        .setTitle("ROM lista: ${addedRom.title}")
                        .setMessage("Consola detectada: ${addedRom.consoleTag}\n¿Deseas iniciar el juego ahora?")
                        .setPositiveButton("Jugar Ahora") { _, _ ->
                            startActivity(Intent(this, GamePlayActivity::class.java).apply {
                                putExtra("rom_title", addedRom.title)
                                putExtra("rom_tag", addedRom.consoleTag)
                                putExtra("rom_uri", addedRom.uriString)
                            })
                        }
                        .setNegativeButton("Ver en Biblioteca", null)
                        .show()
                }
            }
        }
    }

    // 3. Open from Drive / Link Drive Saves
    private val pickDriveFileLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            importUriFile(uri, "ROMs")
            reloadGames()
        }
    }

    private val linkDriveSavesLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            PrettaStore.setStr(this, "drive_saves_uri", uri.toString())
            buildSketchUi()
            Toast.makeText(this, "Carpeta de Save States y .sav vinculada con Drive", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scUri = intent.getStringExtra("shortcut_uri") ?: ""
        if (scUri.isNotEmpty()) {
            startActivity(Intent(this, GamePlayActivity::class.java).apply {
                putExtra("rom_title", intent.getStringExtra("shortcut_title") ?: "Juego")
                putExtra("rom_tag", intent.getStringExtra("shortcut_tag") ?: "NDS")
                putExtra("rom_uri", scUri)
            })
        }
        PrettaStore.scanAll(this)
        buildSketchUi()
        PrettaUpdater.checkForUpdates(this, silent = true)
    }
    override fun onResume() { super.onResume(); reloadGames() }

    private fun importUriFile(uri: Uri, subFolder: String): Boolean {
        try {
            val doc = DocumentFile.fromSingleUri(this, uri)
            val name = doc?.name ?: ""
            val low = name.lowercase()
            val validExt = low.endsWith(".nds") || low.endsWith(".dsi") || low.endsWith(".3ds") || low.endsWith(".cci") || low.endsWith(".cxi") || low.endsWith(".cia") || low.endsWith(".3dsx") || low.endsWith(".zip") || low.endsWith(".gba") || low.endsWith(".app") || low.endsWith(".zip")
            if (subFolder == "ROMs" && (!validExt || (doc?.length() ?: 0L) <= 0L)) {
                AlertDialog.Builder(this)
                    .setTitle("Aviso")
                    .setMessage("Error al cargar ROM, por favor seleccione un archivo válido (.nds, .dsi, .3ds, .gba).")
                    .setPositiveButton("Aceptar", null)
                    .show()
                return false
            }
            val dir = File(getExternalFilesDir(null), subFolder).apply { mkdirs() }
            val out = File(dir, if (name.isEmpty()) "archivo_importado.nds" else name)
            contentResolver.openInputStream(uri)?.use { inp -> FileOutputStream(out).use { fos -> inp.copyTo(fos) } }
            return out.exists() && out.length() > 0L
        } catch (_: Exception) {
            Toast.makeText(this, "Error al cargar ROM, por favor seleccione un archivo válido", Toast.LENGTH_LONG).show()
            return false
        }
    }

    private fun buildSketchUi() {
        val light = PrettaStore.isLightTheme(this)
        val bgCol = if (light) Color.parseColor("#F2EFE8") else Color.parseColor("#141619")
        val cardCol = if (light) Color.parseColor("#E6E3DC") else Color.parseColor("#1E2025")
        val textCol = if (light) Color.parseColor("#191C20") else Color.parseColor("#F2F4F8")
        val subCol = Color.parseColor("#9095A0")

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bgCol); setPadding(24, 18, 24, 18) }

        // Barra Superior: [ DS ] [ GBA ] [ DSi ] [ 3DS ] [ AJUSTES (Icono blanco) ]
        val topTabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, 16) }
        for (c in listOf("DS", "GBA", "DSi", "3DS")) {
            val active = (!favoritesOnly && selectedConsole == c)
            topTabs.addView(TextView(this).apply {
                text = c; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(if (active) Color.WHITE else textCol); gravity = Gravity.CENTER; setPadding(0, 18, 0, 18)
                background = GradientDrawable().apply { cornerRadius = 20f; setColor(if (active) Color.parseColor("#E59A3C") else cardCol); if (active) setStroke(3, Color.parseColor("#E59A3C")) }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 10 }
                setOnClickListener { favoritesOnly = false; selectedConsole = c; deleteMode = false; selectedForDelete.clear(); buildSketchUi() }
            })
        }

        val settingsBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(24, 15, 24, 15)
            background = GradientDrawable().apply { cornerRadius = 20f; setColor(Color.parseColor("#E59A3C")) }
            addView(TextView(this@MainActivity).apply { text = "AJUSTES  "; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE) })
            addView(ImageView(this@MainActivity).apply { setImageDrawable(PrettaIcons.gear(this@MainActivity, 56)); layoutParams = LinearLayout.LayoutParams(44, 44) })
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }
        topTabs.addView(settingsBtn)
        root.addView(topTabs)
        val mainBody = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f) }
        val leftScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; setPadding(0, 0, 20, 0); layoutParams = LinearLayout.LayoutParams(315, ViewGroup.LayoutParams.MATCH_PARENT) }
        val leftCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val brandRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, 14) }
        brandRow.addView(ImageView(this).apply { setImageResource(R.drawable.ic_launcher); layoutParams = LinearLayout.LayoutParams(86, 86) })
        val brandTxtCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(14, 0, 0, 0)
            addView(TextView(this@MainActivity).apply { text = "PRETTA DS"; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(textCol) })
            addView(TextView(this@MainActivity).apply { text = "POR TAZENDO64"; textSize = 10f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#E59A3C")) })
        }
        brandRow.addView(brandTxtCol); leftCol.addView(brandRow)

        val romTagRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(4, 4, 4, 16) }
        romTagRow.addView(TextView(this).apply { text = "ROMS  "; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(subCol) })
        romTagRow.addView(TextView(this).apply {
            text = if (favoritesOnly) "FAVORITOS" else selectedConsole; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(16, 6, 16, 6)
            background = GradientDrawable().apply { cornerRadius = 12f; setColor(Color.parseColor("#735AE1")) }
        })
        leftCol.addView(romTagRow)

        // Iconos vectoriales blancos estilizados y mas grandes (54x54 px)
        fun leftVectorBtn(iconDraw: android.graphics.drawable.Drawable, label: String, activeHighlight: Boolean = false, onClick: () -> Unit): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(20, 18, 20, 18)
                background = GradientDrawable().apply { cornerRadius = 20f; setColor(if (activeHighlight) Color.parseColor("#E04848") else cardCol) }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14 }
                addView(ImageView(this@MainActivity).apply {
                    setImageDrawable(iconDraw)
                    layoutParams = LinearLayout.LayoutParams(54, 54).apply { marginEnd = 16 }
                })
                addView(TextView(this@MainActivity).apply {
                    text = label; textSize = 13f; setTypeface(null, Typeface.BOLD)
                    setTextColor(if (activeHighlight) Color.WHITE else textCol)
                })
                setOnClickListener { onClick() }
            }
        }

        leftCol.addView(leftVectorBtn(PrettaIcons.gamepad(this, 68), "Activar DS / DSi") {
            val opts = arrayOf("Activar modo DS estándar", "Activar DSi (Experimental)", "Configurar Controles Táctiles")
            AlertDialog.Builder(this).setTitle("Modo de Consola y Mando").setItems(opts) { _, which ->
                when (which) {
                    0 -> { selectedConsole = "DS"; favoritesOnly = false; buildSketchUi() }
                    1 -> { selectedConsole = "DSi"; favoritesOnly = false; buildSketchUi() }
                    2 -> startActivity(Intent(this, SettingsActivity::class.java))
                }
            }.show()
        })

        leftCol.addView(leftVectorBtn(PrettaIcons.folderPlus(this, 68), "Buscar Carpeta") {
            pickResourceFolderLauncher.launch(null)
        })

        leftCol.addView(leftVectorBtn(PrettaIcons.trash(this, 68), if (deleteMode) "Borrar (${selectedForDelete.size})" else "Eliminar ROMs", deleteMode) {
            if (!deleteMode) {
                deleteMode = true; selectedForDelete.clear()
                Toast.makeText(this, "Toca las ROMs a quitar y vuelve a pulsar Borrar", Toast.LENGTH_SHORT).show()
                reloadGames()
            } else {
                if (selectedForDelete.isNotEmpty()) {
                    PrettaStore.games.removeAll { selectedForDelete.contains(it.id) }
                    Toast.makeText(this, "ROMs eliminadas", Toast.LENGTH_SHORT).show()
                }
                deleteMode = false; selectedForDelete.clear(); reloadGames()
            }
        })

        val driveLinked = PrettaStore.getStr(this, "drive_saves_uri", "").isNotEmpty()
        leftCol.addView(leftVectorBtn(PrettaIcons.cloudDrive(this, 68), if (driveLinked) "Drive Saves: ON" else "Link Drive (.sav)", driveLinked) {
            linkDriveSavesLauncher.launch(null)
        })

        val raUser = PrettaStore.getStr(this, "ra_username", "")
        leftCol.addView(leftVectorBtn(PrettaIcons.trophy(this, 68), if (raUser.isNotEmpty()) "RA: $raUser" else "RetroAchievements", raUser.isNotEmpty()) {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 8) }
            val uEt = EditText(this).apply { hint = "Usuario RetroAchievements"; setText(raUser) }
            val pEt = EditText(this).apply { hint = "Contraseña o API Token"; inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
            box.addView(uEt); box.addView(pEt)
            AlertDialog.Builder(this).setTitle("Vincular RetroAchievements").setView(box).setPositiveButton("Conectar") { _, _ ->
                PrettaStore.setStr(this, "ra_username", uEt.text.toString().trim())
                PrettaStore.setBool(this, "ra_en", true)
                buildSketchUi()
                Toast.makeText(this, "RetroAchievements vinculado", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Cancelar", null).show()
        })

        leftCol.addView(leftVectorBtn(PrettaIcons.star(this, 68), "FAVORITOS", favoritesOnly) {
            favoritesOnly = !favoritesOnly
            buildSketchUi()
        })

        leftCol.addView(leftVectorBtn(PrettaIcons.updateIcon(this, 68), "Actualizar App") {
            PrettaUpdater.checkForUpdates(this, silent = false)
        })

        leftScroll.addView(leftCol)
        mainBody.addView(leftScroll)

        // Zona central + panel derecho enriquecido
        val rightCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f) }
        val openRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, 12) }
        fun actionPill(label: String, hex: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(16, 16, 16, 16)
                background = GradientDrawable().apply { cornerRadius = 18f; setColor(Color.parseColor(hex)) }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 10 }
                setOnClickListener { onClick() }
            }
        }
        // Solo 2 botones principales limpios: Open files (carpetas) y Open roms (archivos libres)
        openRow.addView(actionPill("Open files", "#2B2F38") { pickResourceFolderLauncher.launch(null) })
        openRow.addView(actionPill("Open roms", "#3EB85A") { pickFreeFilesLauncher.launch(arrayOf("*/*")) })
        rightCol.addView(openRow)

        if (PrettaStore.getBool(this, "show_extra_add_btns", true)) {
            val addRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, 12) }
            addRow.addView(actionPill("ADD FREE FILE", "#252830") { pickFreeFilesLauncher.launch(arrayOf("*/*")) })
            addRow.addView(actionPill("+ ADD FOLDER", "#252830") { pickResourceFolderLauncher.launch(null) })
            rightCol.addView(addRow)
        }

        emptyHint = TextView(this).apply {
            text = "Sin juegos en $selectedConsole. Usa 'Open files' para carpetas o 'Open roms' para archivos libres."; textSize = 13f; setTextColor(subCol); gravity = Gravity.CENTER; setPadding(24, 36, 24, 36)
        }
        rightCol.addView(emptyHint)

        recycler = RecyclerView(this).apply {
            val cols = if (resources.displayMetrics.widthPixels > 1300) 4 else 2
            layoutManager = GridLayoutManager(this@MainActivity, cols)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        rightCol.addView(recycler)

        mainBody.addView(rightCol); root.addView(mainBody); setContentView(root); reloadGames()
    }

    private fun reloadGames() {
        PrettaStore.scanAll(this)
        val filtered = PrettaStore.games.filter { g -> if (favoritesOnly) g.isFavorite else g.consoleTag.equals(selectedConsole, ignoreCase = true) }
        emptyHint.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        recycler.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
        recycler.adapter = SketchGameAdapter(filtered, PrettaStore.isLightTheme(this))
    }

    inner class SketchGameAdapter(private val items: List<GameRom>, private val light: Boolean) : RecyclerView.Adapter<SketchGameAdapter.VH>() {
        inner class VH(val card: LinearLayout, val badge: TextView, val title: TextView, val cfg: TextView) : RecyclerView.ViewHolder(card)
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val card = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(16, 16, 16, 16)
                layoutParams = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(8, 8, 8, 8) }
            }
            val badge = TextView(parent.context).apply { textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(120, 120) }
            val title = TextView(parent.context).apply { textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(if (light) Color.parseColor("#191C20") else Color.parseColor("#F2F4F8")); gravity = Gravity.CENTER; maxLines = 1; setPadding(0, 10, 0, 4) }
            val cfg = TextView(parent.context).apply { text = "Opciones"; textSize = 11f; setTextColor(Color.parseColor("#E59A3C")) }
            card.addView(badge); card.addView(title); card.addView(cfg)
            return VH(card, badge, title, cfg)
        }
        override fun getItemCount() = items.size
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val isMarkedDel = deleteMode && selectedForDelete.contains(item.id)
            holder.card.background = GradientDrawable().apply {
                cornerRadius = 22f; setColor(if (isMarkedDel) Color.parseColor("#55E04848") else if (light) Color.parseColor("#E6E3DC") else Color.parseColor("#1E2025"))
                if (isMarkedDel) setStroke(3, Color.parseColor("#E04848"))
            }
            val hex = when (item.consoleTag) { "3DS" -> "#F27328"; "GBA" -> "#735AE1"; "DSi" -> "#35A7FF"; else -> "#2D9BEB" }
            val boxBmp = PrettaBoxartFetcher.getCachedBoxart(this@MainActivity, item.title, item.consoleTag) ?: PrettaRomBanner.getIcon(this@MainActivity, item.uriString)
            if (boxBmp != null) {
                holder.badge.text = ""
                holder.badge.background = android.graphics.drawable.BitmapDrawable(resources, boxBmp)
            } else {
                holder.badge.text = item.consoleTag
                holder.badge.background = GradientDrawable().apply { cornerRadius = 20f; setColor(Color.parseColor(hex)) }
                PrettaBoxartFetcher.fetchAsync(this@MainActivity, item.title, item.consoleTag) { dlBmp ->
                    runOnUiThread { holder.badge.text = ""; holder.badge.background = android.graphics.drawable.BitmapDrawable(resources, dlBmp) }
                }
            }
            holder.title.text = item.title
            PrettaUiKit.attachPressBounce(holder.card)
            holder.card.setOnLongClickListener {
                val gbaGames = PrettaStore.games.filter { it.consoleTag == "GBA" }
                val opts = arrayOf(
                    if (item.isFavorite) "Quitar de Favoritos" else "Añadir a Favoritos",
                    "Vincular Cartucho GBA en Slot-2 (Dual-Slot)",
                    "Renombrar Título en Biblioteca",
                    "Crear Acceso Directo en Inicio (Escritorio)",
                    "Respaldar Partida (.sav) en Drive",
                    "Eliminar ROM del Dispositivo"
                )
                AlertDialog.Builder(this@MainActivity).setTitle(item.title).setItems(opts) { _, which ->
                    when (which) {
                        0 -> { PrettaStore.toggleFavorite(this@MainActivity, item); buildSketchUi() }
                        1 -> {
                            if (gbaGames.isEmpty()) Toast.makeText(this@MainActivity, "Importa primero un juego .gba en la pestaña GBA", Toast.LENGTH_LONG).show()
                            else {
                                val names = arrayOf("Ninguno (Desvincular)") + gbaGames.map { it.title }.toTypedArray()
                                AlertDialog.Builder(this@MainActivity).setTitle("Elegir Cartucho Slot-2").setItems(names) { _, gIdx ->
                                    val chosen = if (gIdx == 0) "" else gbaGames[gIdx - 1].uriString
                                    PrettaStore.setStr(this@MainActivity, "slot2_${item.fileName}", chosen)
                                    Toast.makeText(this@MainActivity, if (gIdx == 0) "Slot-2 desvinculado" else "Slot-2 vinculado: ${names[gIdx]}", Toast.LENGTH_SHORT).show()
                                }.show()
                            }
                        }
                        2 -> {
                            val et = EditText(this@MainActivity).apply { setText(item.title) }
                            AlertDialog.Builder(this@MainActivity).setTitle("Nuevo Nombre").setView(et).setPositiveButton("Guardar") { _, _ ->
                                val nt = et.text.toString().trim()
                                if (nt.isNotEmpty()) { PrettaStore.setStr(this@MainActivity, "custom_title_${item.fileName}", nt); Toast.makeText(this@MainActivity, "Título guardado: $nt", Toast.LENGTH_SHORT).show() }
                            }.setNegativeButton("Cancelar", null).show()
                        }
                        3 -> {
                            val scIntent = Intent(this@MainActivity, MainActivity::class.java).apply {
                                action = Intent.ACTION_VIEW
                                putExtra("shortcut_title", item.title)
                                putExtra("shortcut_tag", item.consoleTag)
                                putExtra("shortcut_uri", item.uriString)
                            }
                            val bmp = PrettaBoxartFetcher.getCachedBoxart(this@MainActivity, item.title, item.consoleTag) ?: PrettaRomBanner.getIcon(this@MainActivity, item.uriString)
                            val icon = if (bmp != null) androidx.core.graphics.drawable.IconCompat.createWithBitmap(bmp) else androidx.core.graphics.drawable.IconCompat.createWithResource(this@MainActivity, R.drawable.ic_launcher)
                            val scInfo = androidx.core.content.pm.ShortcutInfoCompat.Builder(this@MainActivity, "rom_${item.fileName.hashCode()}")
                                .setShortLabel(item.title)
                                .setIcon(icon)
                                .setIntent(scIntent)
                                .build()
                            androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(this@MainActivity, scInfo, null)
                        }
                        4 -> { Thread { PrettaCoreBridge.syncSavesToDrive(this@MainActivity) }.start(); Toast.makeText(this@MainActivity, "Sincronizando con Drive...", Toast.LENGTH_SHORT).show() }
                        5 -> { PrettaStore.games.removeAll { it.uriString == item.uriString }; buildSketchUi() }
                    }
                }.show()
                true
            }

            holder.card.setOnClickListener {
                if (deleteMode) { if (selectedForDelete.contains(item.id)) selectedForDelete.remove(item.id) else selectedForDelete.add(item.id); notifyItemChanged(position); buildSketchUi() }
                else startActivity(Intent(this@MainActivity, GamePlayActivity::class.java).apply { putExtra("rom_title", item.title); putExtra("rom_tag", item.consoleTag); putExtra("rom_uri", item.uriString)
                        putExtra("slot2_uri", PrettaStore.getStr(this@MainActivity, "slot2_${item.fileName}", "")) })
            }
            holder.cfg.setOnClickListener { startActivity(Intent(this@MainActivity, GameDetailActivity::class.java).apply { putExtra("rom_id", item.id) }) }
        }
    }
}
