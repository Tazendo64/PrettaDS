package com.prettads.emu

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {
    private var activeFilter = "ALL"
    private var sortMode = "A-Z"
    private var gridMode = true
    private var queryText = ""
    private lateinit var recycler: RecyclerView
    private lateinit var subtitleTv: TextView
    private lateinit var emptyBox: LinearLayout

    private val pickFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            PrettaStore.setStr(this, "saf_folder_uri", uri.toString())
            reloadGames()
        }
    }

    private val pickFileLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            importSingleFile(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PrettaStore.scanAll(this)
        buildNativeUi()
    }

    override fun onResume() {
        super.onResume()
        reloadGames()
    }

    private fun importSingleFile(uri: Uri) {
        try {
            val doc = DocumentFile.fromSingleUri(this, uri)
            val name = doc?.name ?: "juego_importado.nds"
            val dir = File(getExternalFilesDir(null), "ROMs").apply { mkdirs() }
            val out = File(dir, name)
            contentResolver.openInputStream(uri)?.use { inp ->
                FileOutputStream(out).use { fos -> inp.copyTo(fos) }
            }
            reloadGames()
            Toast.makeText(this, "Importado: $name", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {}
    }

    private fun buildNativeUi() {
        val light = PrettaStore.isLightTheme(this)
        val bgCol = if (light) Color.parseColor("#F2EFE8") else Color.parseColor("#141619")
        val cardCol = if (light) Color.parseColor("#E6E3DC") else Color.parseColor("#1E2025")
        val textCol = if (light) Color.parseColor("#191C20") else Color.parseColor("#F2F4F8")
        val subCol = if (light) Color.parseColor("#656A72") else Color.parseColor("#9095A0")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgCol)
            setPadding(32, 24, 32, 16)
        }

        // --- TOP BAR ESTILO SEEDLESSDS ---
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val logoView = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(96, 96)
        }
        topBar.addView(logoView)

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 0, 16, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleTv = TextView(this).apply {
            text = "PrettaDS"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textCol)
        }
        subtitleTv = TextView(this).apply {
            text = "${PrettaStore.games.size} juegos • Owner: Tazendo64"
            textSize = 12f
            setTextColor(subCol)
        }
        titleCol.addView(titleTv)
        titleCol.addView(subtitleTv)
        topBar.addView(titleCol)

        fun pillBtn(label: String, bgHex: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(28, 16, 28, 16)
                background = GradientDrawable().apply {
                    cornerRadius = 40f
                    setColor(Color.parseColor(bgHex))
                }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = 12
                }
                setOnClickListener { onClick() }
            }
        }

        topBar.addView(pillBtn("+ Carpeta", "#3EB85A") { pickFolderLauncher.launch(null) })
        topBar.addView(pillBtn("+ ROM / Drive", "#E59A3C") { pickFileLauncher.launch("*/*") })
        topBar.addView(pillBtn(if (gridMode) "Lista" else "Grid", "#2B2F38") {
            gridMode = !gridMode
            updateLayoutManager()
        })
        topBar.addView(pillBtn(if (light) "Oscuro" else "Claro", "#2B2F38") {
            PrettaStore.setLightTheme(this, !light)
            buildNativeUi()
        })
        topBar.addView(pillBtn("Ajustes", "#F28BB2") {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        root.addView(topBar)

        // --- FILTROS DE CONSOLA + BUSQUEDA ---
        val filterScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 20, 0, 12)
        }
        val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val filters = listOf("ALL", "FAVORITES", "GBA", "NDS", "DSi", "3DS")
        for (f in filters) {
            val isAct = (activeFilter == f)
            val chip = TextView(this).apply {
                text = if (f == "FAVORITES") "★ FAVORITES" else f
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (isAct) Color.WHITE else subCol)
                setPadding(28, 12, 28, 12)
                background = GradientDrawable().apply {
                    cornerRadius = 36f
                    setColor(if (isAct) Color.parseColor("#E65548") else cardCol)
                }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = 12
                }
cd ~/PrettaDS
cat << 'EOF' >> android/app/src/main/java/com/prettads/emu/MainActivity.kt
                setOnClickListener { activeFilter = f; buildNativeUi() }
            }
            filterRow.addView(chip)
        }
        filterScroll.addView(filterRow)
        root.addView(filterScroll)

        val sortBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 4, 0, 14) }
        val searchEt = EditText(this).apply {
            hint = "Buscar juego..."; setText(queryText); setHintTextColor(subCol); setTextColor(textCol); textSize = 13f; setPadding(24, 14, 24, 14)
            background = GradientDrawable().apply { cornerRadius = 24f; setColor(cardCol) }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { queryText = s?.toString() ?: ""; reloadGames() }
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            })
        }
        sortBar.addView(searchEt)
        for (sm in listOf("A-Z", "RECENT")) {
            sortBar.addView(pillBtn(sm, if (sortMode == sm) "#3EB85A" else "#2B2F38") { sortMode = sm; buildNativeUi() })
        }
        root.addView(sortBar)

        emptyBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            addView(TextView(this@MainActivity).apply { text = "Tu biblioteca está vacía"; textSize = 18f; setTypeface(null, Typeface.BOLD); setTextColor(textCol); gravity = Gravity.CENTER })
            addView(TextView(this@MainActivity).apply { text = "Añade una carpeta con ROMs o abre un archivo desde tu dispositivo o Google Drive"; textSize = 13f; setTextColor(subCol); gravity = Gravity.CENTER; setPadding(0, 12, 0, 28) })
            val btnRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                addView(pillBtn("+ Añadir carpeta", "#3EB85A") { pickFolderLauncher.launch(null) })
                addView(pillBtn("+ Abrir ROM / Drive", "#2B2F38") { pickFileLauncher.launch("*/*") })
            }
            addView(btnRow)
        }
        root.addView(emptyBox)

        recycler = RecyclerView(this).apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f) }
        updateLayoutManager()
        root.addView(recycler)
        setContentView(root)
        reloadGames()
    }

    private fun updateLayoutManager() {
        val cols = if (resources.displayMetrics.widthPixels > 1400) 5 else 3
        recycler.layoutManager = if (gridMode) GridLayoutManager(this, cols) else LinearLayoutManager(this)
    }

    private fun reloadGames() {
        PrettaStore.scanAll(this)
        var list = PrettaStore.games.filter { g ->
            val okF = when (activeFilter) { "ALL" -> true; "FAVORITES" -> g.isFavorite; else -> g.consoleTag == activeFilter }
            okF && (queryText.isEmpty() || g.title.contains(queryText, ignoreCase = true))
        }
        if (sortMode == "A-Z") list = list.sortedBy { it.title.lowercase() }
        subtitleTv.text = "${list.size} juegos • Owner: Tazendo64"
        emptyBox.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        recycler.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        recycler.adapter = GameAdapter(list, gridMode, PrettaStore.isLightTheme(this))
    }

    inner class GameAdapter(private val items: List<GameRom>, private val isGrid: Boolean, private val light: Boolean) : RecyclerView.Adapter<GameAdapter.VH>() {
        inner class VH(val box: LinearLayout, val badge: TextView, val title: TextView, val sub: TextView, val cfg: TextView) : RecyclerView.ViewHolder(box)
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val box = LinearLayout(parent.context).apply {
                orientation = if (isGrid) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
                gravity = if (isGrid) Gravity.CENTER else Gravity.CENTER_VERTICAL
                setPadding(20, 20, 20, 20)
                background = GradientDrawable().apply { cornerRadius = 24f; setColor(if (light) Color.parseColor("#E6E3DC") else Color.parseColor("#1E2025")) }
                layoutParams = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(10, 10, 10, 10) }
            }
            val badge = TextView(parent.context).apply {
                textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(if (isGrid) 140 else 96, if (isGrid) 140 else 96)
            }
            box.addView(badge)
            val infoCol = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL; gravity = if (isGrid) Gravity.CENTER_HORIZONTAL else Gravity.START
                setPadding(if (isGrid) 0 else 22, if (isGrid) 14 else 0, 12, 0)
                layoutParams = if (isGrid) LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) else LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val title = TextView(parent.context).apply { textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(if (light) Color.parseColor("#191C20") else Color.parseColor("#F2F4F8")); maxLines = 1 }
            val sub = TextView(parent.context).apply { textSize = 11f; setTextColor(Color.parseColor("#9095A0")); maxLines = 1 }
            infoCol.addView(title); infoCol.addView(sub); box.addView(infoCol)
            val cfg = TextView(parent.context).apply { text = "⚙"; textSize = 18f; setTextColor(Color.parseColor("#E59A3C")); setPadding(20, 10, 20, 10) }
            box.addView(cfg)
            return VH(box, badge, title, sub, cfg)
        }
        override fun getItemCount() = items.size
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val hex = when (item.consoleTag) { "3DS" -> "#F27328"; "GBA" -> "#735AE1"; "DSi" -> "#35A7FF"; else -> "#2D9BEB" }
            holder.badge.text = item.consoleTag
            holder.badge.background = GradientDrawable().apply { cornerRadius = 22f; setColor(Color.parseColor(hex)) }
            holder.title.text = (if (item.isFavorite) "★ " else "") + item.title
            holder.sub.text = item.fileName
            holder.box.setOnClickListener {
                startActivity(Intent(this@MainActivity, GamePlayActivity::class.java).apply {
                    putExtra("rom_title", item.title); putExtra("rom_tag", item.consoleTag); putExtra("rom_uri", item.uriString)
                })
            }
            holder.cfg.setOnClickListener {
                startActivity(Intent(this@MainActivity, GameDetailActivity::class.java).apply { putExtra("rom_id", item.id) })
            }
        }
    }
}
