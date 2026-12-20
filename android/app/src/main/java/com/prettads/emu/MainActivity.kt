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
    private val selectedForDelete = mutableSetOf<String>()
    private lateinit var recycler: RecyclerView
    private lateinit var emptyHint: TextView

    // 1. Open resource files -> enfocado en carpetas completas
    private val pickResourceFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            PrettaStore.setStr(this, "saf_folder_uri", uri.toString())
            reloadGames()
            Toast.makeText(this, "Carpeta de recursos y ROMs vinculada", Toast.LENGTH_SHORT).show()
        }
    }

    // 2. Open specific Roms (verde) -> archivos libres (uno o varios)
    private val pickFreeFilesLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) {
            for (u in uris) importUriFile(u, "ROMs")
            reloadGames()
            Toast.makeText(this, "${uris.size} archivo(s) añadidos", Toast.LENGTH_SHORT).show()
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
        PrettaStore.scanAll(this)
        buildSketchUi()
    }
    override fun onResume() { super.onResume(); reloadGames() }

    private fun importUriFile(uri: Uri, subFolder: String) {
        try {
            val doc = DocumentFile.fromSingleUri(this, uri)
            val name = doc?.name ?: "archivo_importado.nds"
            val dir = File(getExternalFilesDir(null), subFolder).apply { mkdirs() }
            val out = File(dir, name)
            contentResolver.openInputStream(uri)?.use { inp -> FileOutputStream(out).use { fos -> inp.copyTo(fos) } }
        } catch (_: Exception) {}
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
                background = GradientDrawable().apply { cornerRadius = 20f; setColor(if (active) Color.parseColor("#E59A3C") else cardCol); if (active) setStroke(3, Color.parseColor("#F28BB2")) }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 10 }
                setOnClickListener { favoritesOnly = false; selectedConsole = c; deleteMode = false; selectedForDelete.clear(); buildSketchUi() }
            })
        }

        val settingsBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(24, 15, 24, 15)
            background = GradientDrawable().apply { cornerRadius = 20f; setColor(Color.parseColor("#F28BB2")) }
            addView(TextView(this@MainActivity).apply { text = "AJUSTES  "; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE) })
            addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.ic_vec_settings); layoutParams = LinearLayout.LayoutParams(44, 44) })
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }
        topTabs.addView(settingsBtn)
        root.addView(topTabs)
        val mainBody = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f) }
        val leftCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 20, 0); layoutParams = LinearLayout.LayoutParams(290, ViewGroup.LayoutParams.MATCH_PARENT) }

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
        fun leftVectorBtn(iconRes: Int, label: String, activeHighlight: Boolean = false, onClick: () -> Unit): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(20, 18, 20, 18)
                background = GradientDrawable().apply { cornerRadius = 20f; setColor(if (activeHighlight) Color.parseColor("#E04848") else cardCol) }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14 }
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(iconRes)
                    layoutParams = LinearLayout.LayoutParams(54, 54).apply { marginEnd = 16 }
                })
                addView(TextView(this@MainActivity).apply {
                    text = label; textSize = 13f; setTypeface(null, Typeface.BOLD)
                    setTextColor(if (activeHighlight) Color.WHITE else textCol)
                })
                setOnClickListener { onClick() }
            }
        }

        leftCol.addView(leftVectorBtn(R.drawable.ic_vec_gamepad, "Activar DS / DSi") {
            val opts = arrayOf("Activar modo DS estándar", "Activar DSi (Experimental)", "Configurar Controles Táctiles")
            AlertDialog.Builder(this).setTitle("Modo de Consola y Mando").setItems(opts) { _, which ->
                when (which) {
                    0 -> { selectedConsole = "DS"; favoritesOnly = false; buildSketchUi() }
                    1 -> { selectedConsole = "DSi"; favoritesOnly = false; buildSketchUi() }
                    2 -> startActivity(Intent(this, SettingsActivity::class.java))
                }
            }.show()
        })

        leftCol.addView(leftVectorBtn(R.drawable.ic_vec_folder_plus, "Buscar Carpeta") {
            pickResourceFolderLauncher.launch(null)
        })

        leftCol.addView(leftVectorBtn(R.drawable.ic_vec_trash, if (deleteMode) "Borrar (${selectedForDelete.size})" else "Eliminar ROMs", deleteMode) {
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
        mainBody.addView(leftCol)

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
        // 1. Resource files -> Carpetas | 2. Verde -> Archivos libres | 3. Naranja -> Google Drive
        openRow.addView(actionPill("Open resource folders", "#2B2F38") { pickResourceFolderLauncher.launch(null) })
        openRow.addView(actionPill("Open free ROM files", "#3EB85A") { pickFreeFilesLauncher.launch(arrayOf("*/*")) })
        openRow.addView(actionPill("Open from Drive", "#E59A3C") { pickDriveFileLauncher.launch("*/*") })
        rightCol.addView(openRow)

        if (PrettaStore.getBool(this, "show_extra_add_btns", true)) {
            val addRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, 12) }
            addRow.addView(actionPill("ADD FREE FILE", "#252830") { pickFreeFilesLauncher.launch(arrayOf("*/*")) })
            addRow.addView(actionPill("+ ADD FOLDER", "#252830") { pickResourceFolderLauncher.launch(null) })
            rightCol.addView(addRow)
        }

        emptyHint = TextView(this).apply {
            text = "Sin juegos en $selectedConsole. Usa 'Open resource folders' para carpetas o el botón verde para archivos libres."; textSize = 13f; setTextColor(subCol); gravity = Gravity.CENTER; setPadding(24, 36, 24, 36)
        }
        rightCol.addView(emptyHint)

        recycler = RecyclerView(this).apply {
            val cols = if (resources.displayMetrics.widthPixels > 1300) 4 else 2
            layoutManager = GridLayoutManager(this@MainActivity, cols)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        rightCol.addView(recycler)

        // Barra inferior derecha con iconos vectoriales blancos: Drive Sync (.sav/States) + RetroAchievements + Favoritos
        val bottomBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END or Gravity.CENTER_VERTICAL; setPadding(0, 10, 0, 0) }
        fun rightServicePill(iconRes: Int, titleTxt: String, active: Boolean, onClick: () -> Unit): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(20, 14, 22, 14)
                background = GradientDrawable().apply {
                    cornerRadius = 20f
                    setColor(if (active) Color.parseColor("#E59A3C") else cardCol)
                    setStroke(2, Color.parseColor("#F28BB2"))
                }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = 12 }
                addView(ImageView(this@MainActivity).apply { setImageResource(iconRes); layoutParams = LinearLayout.LayoutParams(44, 44).apply { marginEnd = 10 } })
                addView(TextView(this@MainActivity).apply { text = titleTxt; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(if (active) Color.WHITE else textCol) })
                setOnClickListener { onClick() }
            }
        }

        val driveLinked = PrettaStore.getStr(this, "drive_saves_uri", "").isNotEmpty()
        bottomBar.addView(rightServicePill(R.drawable.ic_vec_cloud_drive, if (driveLinked) "Drive Saves: ON" else "Link Drive (.sav/States)", driveLinked) {
            linkDriveSavesLauncher.launch(null)
        })

        val raUser = PrettaStore.getStr(this, "ra_username", "")
        bottomBar.addView(rightServicePill(R.drawable.ic_vec_trophy, if (raUser.isNotEmpty()) "RA: $raUser" else "Link RetroAchievements", raUser.isNotEmpty()) {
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

        bottomBar.addView(rightServicePill(R.drawable.ic_vec_star, "FAVORITOS", favoritesOnly) {
            favoritesOnly = !favoritesOnly; buildSketchUi()
        })

        rightCol.addView(bottomBar)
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
            holder.badge.text = item.consoleTag; holder.badge.background = GradientDrawable().apply { cornerRadius = 20f; setColor(Color.parseColor(hex)) }
            holder.title.text = item.title
            holder.card.setOnClickListener {
                if (deleteMode) { if (selectedForDelete.contains(item.id)) selectedForDelete.remove(item.id) else selectedForDelete.add(item.id); notifyItemChanged(position); buildSketchUi() }
                else startActivity(Intent(this@MainActivity, GamePlayActivity::class.java).apply { putExtra("rom_title", item.title); putExtra("rom_tag", item.consoleTag); putExtra("rom_uri", item.uriString) })
            }
            holder.cfg.setOnClickListener { startActivity(Intent(this@MainActivity, GameDetailActivity::class.java).apply { putExtra("rom_id", item.id) }) }
        }
    }
}
