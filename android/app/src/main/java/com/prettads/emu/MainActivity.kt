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

    private val pickFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            PrettaStore.setStr(this, "saf_folder_uri", uri.toString())
            reloadGames()
        }
    }
    private val pickFileLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) importUriFile(uri, "ROMs")
    }
    private val pickResourceLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) importUriFile(uri, "system")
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
            val name = doc?.name ?: "archivo_importado.bin"
            val dir = File(getExternalFilesDir(null), subFolder).apply { mkdirs() }
            val out = File(dir, name)
            contentResolver.openInputStream(uri)?.use { inp -> FileOutputStream(out).use { fos -> inp.copyTo(fos) } }
            if (subFolder == "system") {
                PrettaStore.setStr(this, "bios_uri", out.absolutePath)
                Toast.makeText(this, "Recurso guardado: $name", Toast.LENGTH_SHORT).show()
            } else {
                reloadGames()
                Toast.makeText(this, "ROM añadida: $name", Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {}
    }

    private fun buildSketchUi() {
        val light = PrettaStore.isLightTheme(this)
        val bgCol = if (light) Color.parseColor("#F2EFE8") else Color.parseColor("#141619")
        val cardCol = if (light) Color.parseColor("#E6E3DC") else Color.parseColor("#1E2025")
        val textCol = if (light) Color.parseColor("#191C20") else Color.parseColor("#F2F4F8")
        val subCol = Color.parseColor("#9095A0")

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bgCol); setPadding(24, 18, 24, 18) }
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
        topTabs.addView(TextView(this).apply {
            text = "AJUSTES ⚙"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(24, 18, 24, 18)
            background = GradientDrawable().apply { cornerRadius = 20f; setColor(Color.parseColor("#F28BB2")) }
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        })
        root.addView(topTabs)
        val mainBody = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f) }
        val leftCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 20, 0); layoutParams = LinearLayout.LayoutParams(270, ViewGroup.LayoutParams.MATCH_PARENT) }

        val brandRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, 14) }
        brandRow.addView(ImageView(this).apply { setImageResource(R.drawable.ic_launcher); layoutParams = LinearLayout.LayoutParams(82, 82) })
        val brandTxtCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(14, 0, 0, 0)
            addView(TextView(this@MainActivity).apply { text = "PRETTA DS"; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(textCol) })
            addView(TextView(this@MainActivity).apply { text = "POR TAZENDO64"; textSize = 10f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#E59A3C")) })
        }
        brandRow.addView(brandTxtCol); leftCol.addView(brandRow)

        val romTagRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(4, 4, 4, 14) }
        romTagRow.addView(TextView(this).apply { text = "ROMS  "; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(subCol) })
        romTagRow.addView(TextView(this).apply {
            text = if (favoritesOnly) "★ FAV" else selectedConsole; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(16, 6, 16, 6)
            background = GradientDrawable().apply { cornerRadius = 12f; setColor(Color.parseColor("#735AE1")) }
        })
        leftCol.addView(romTagRow)

        fun leftActionBtn(iconTxt: String, label: String, activeHighlight: Boolean = false, onClick: () -> Unit): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(18, 16, 18, 16)
                background = GradientDrawable().apply { cornerRadius = 18f; setColor(if (activeHighlight) Color.parseColor("#E04848") else cardCol) }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 12 }
                addView(TextView(this@MainActivity).apply { text = iconTxt; textSize = 17f; setPadding(0, 0, 14, 0) })
                addView(TextView(this@MainActivity).apply { text = label; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(if (activeHighlight) Color.WHITE else textCol) })
                setOnClickListener { onClick() }
            }
        }

        leftCol.addView(leftActionBtn("🎮", "Activar DS / DSi") {
            val opts = arrayOf("Activar modo DS estándar", "Activar DSi (Experimental)", "Configurar Controles Táctiles")
            AlertDialog.Builder(this).setTitle("Modo de Consola y Mando").setItems(opts) { _, which ->
                when (which) {
                    0 -> { selectedConsole = "DS"; favoritesOnly = false; buildSketchUi() }
                    1 -> { selectedConsole = "DSi"; favoritesOnly = false; buildSketchUi() }
                    2 -> startActivity(Intent(this, SettingsActivity::class.java))
                }
            }.show()
        })
        leftCol.addView(leftActionBtn("📁+", "Buscar Carpeta") { pickFolderLauncher.launch(null) })
        leftCol.addView(leftActionBtn("🗑️", if (deleteMode) "Borrar (${selectedForDelete.size})" else "Eliminar ROMs", deleteMode) {
            if (!deleteMode) { deleteMode = true; selectedForDelete.clear(); Toast.makeText(this, "Toca las ROMs a quitar y vuelve a pulsar Borrar", Toast.LENGTH_SHORT).show(); reloadGames() }
            else { if (selectedForDelete.isNotEmpty()) { PrettaStore.games.removeAll { selectedForDelete.contains(it.id) }; Toast.makeText(this, "ROMs eliminadas", Toast.LENGTH_SHORT).show() }; deleteMode = false; selectedForDelete.clear(); reloadGames() }
        })
        mainBody.addView(leftCol)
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
        openRow.addView(actionPill("Open resource files", "#2B2F38") { pickResourceLauncher.launch("*/*") })
        openRow.addView(actionPill("Open specific Roms", "#3EB85A") { pickFileLauncher.launch("*/*") })
        openRow.addView(actionPill("Open from Drive", "#E59A3C") { pickFileLauncher.launch("*/*") })
        rightCol.addView(openRow)

        if (PrettaStore.getBool(this, "show_extra_add_btns", true)) {
            val addRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, 12) }
            addRow.addView(actionPill("ADD FILE", "#252830") { pickFileLauncher.launch("*/*") })
            addRow.addView(actionPill("+ ADD ROMS", "#252830") { pickFolderLauncher.launch(null) })
            rightCol.addView(addRow)
        }

        emptyHint = TextView(this).apply {
            text = "Sin juegos en $selectedConsole. Usa 'Open specific Roms', 'Open from Drive' o 'Buscar Carpeta'."; textSize = 13f; setTextColor(subCol); gravity = Gravity.CENTER; setPadding(24, 48, 24, 48)
        }
        rightCol.addView(emptyHint)

        recycler = RecyclerView(this).apply {
            val cols = if (resources.displayMetrics.widthPixels > 1300) 4 else 2
            layoutManager = GridLayoutManager(this@MainActivity, cols)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        rightCol.addView(recycler)

        val bottomBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END or Gravity.CENTER_VERTICAL; setPadding(0, 10, 0, 0) }
        bottomBar.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(26, 14, 26, 14)
            background = GradientDrawable().apply { cornerRadius = 20f; setColor(if (favoritesOnly) Color.parseColor("#E59A3C") else cardCol); setStroke(3, Color.parseColor("#F28BB2")) }
            addView(TextView(this@MainActivity).apply { text = "📁★  FAVORITOS"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(if (favoritesOnly) Color.WHITE else textCol) })
            setOnClickListener { favoritesOnly = !favoritesOnly; buildSketchUi() }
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
            val cfg = TextView(parent.context).apply { text = "⚙ Opciones"; textSize = 11f; setTextColor(Color.parseColor("#E59A3C")) }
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
            holder.title.text = (if (item.isFavorite) "★ " else "") + item.title
            holder.card.setOnClickListener {
                if (deleteMode) { if (selectedForDelete.contains(item.id)) selectedForDelete.remove(item.id) else selectedForDelete.add(item.id); notifyItemChanged(position); buildSketchUi() }
                else startActivity(Intent(this@MainActivity, GamePlayActivity::class.java).apply { putExtra("rom_title", item.title); putExtra("rom_tag", item.consoleTag); putExtra("rom_uri", item.uriString) })
            }
            holder.cfg.setOnClickListener { startActivity(Intent(this@MainActivity, GameDetailActivity::class.java).apply { putExtra("rom_id", item.id) }) }
        }
    }
}
