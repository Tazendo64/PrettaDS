package com.prettads.emu

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class GameConfigActivity : AppCompatActivity() {

    private var romTitle = ""
    private var romTag = "NDS"
    private var romUri = ""
    private var fileName = ""
    private var activeTab = 0
    private var onGbaPicked: ((String, String) -> Unit)? = null

    private val pickGbaLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            val label = uri.lastPathSegment?.substringAfterLast('/') ?: "Cartucho GBA"
            onGbaPicked?.invoke(uri.toString(), label)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        romTitle = intent.getStringExtra("rom_title") ?: "JUEGO"
        romTag = intent.getStringExtra("rom_tag") ?: "NDS"
        romUri = intent.getStringExtra("rom_uri") ?: ""
        fileName = intent.getStringExtra("rom_filename") ?: romTitle

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#212121"))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(24, 24, 24, 16)
            setBackgroundColor(Color.parseColor("#262626"))
        }

        val btnBack = TextView(this).apply {
            text = "<-"
            textSize = 20f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(12, 8, 24, 8)
            setOnClickListener { finish() }
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvTitle = TextView(this).apply {
            text = romTitle
            textSize = 18f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        val tvSub = TextView(this).apply {
            text = "$fileName  [$romTag]"
            textSize = 12f
            setTextColor(Color.parseColor("#AAAAAA"))
            maxLines = 1
        }
        titleCol.addView(tvTitle)
        titleCol.addView(tvSub)

        val prefs = getSharedPreferences("pretta_game_cfg", MODE_PRIVATE)
        val kp = (intent.getStringExtra("rom_uri") ?: intent.getStringExtra("rom_title") ?: "default").hashCode().toString()
        val lblRes = android.widget.TextView(this).apply { text = "RESOLUCION INTERNA 3D (3DS / DS)"; setTextColor(android.graphics.Color.parseColor("#FFB300")); textSize = 12f; setPadding(0, 24, 0, 8) }
        val spRes = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@GameConfigActivity, android.R.layout.simple_spinner_dropdown_item, listOf("1x (Nativa)", "2x (HD)", "3x (Full HD)"))
            setSelection((prefs.getInt("${kp}_res3d", 1) - 1).coerceIn(0, 2))
        }
        val curS = prefs.getInt("${kp}_solar", 5)
        val lblSolar = android.widget.TextView(this).apply { text = "SENSOR SOLAR GBA (BOKTAI): $curS / 10"; setTextColor(android.graphics.Color.parseColor("#80CBC4")); textSize = 12f; setPadding(0, 24, 0, 8) }
        val sbSolar = android.widget.SeekBar(this).apply {
            max = 10; progress = curS
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, f: Boolean) { lblSolar.text = "SENSOR SOLAR GBA (BOKTAI): $p / 10"; prefs.edit().putInt("${kp}_solar", p).apply(); PrettaCoreBridge.nativeSetSolarLevel(p) }
                override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(s: android.widget.SeekBar?) {}
            })
        }
        val swSd = androidx.appcompat.widget.SwitchCompat(this).apply { text = "Tarjeta SD Virtual DLDI / DSiWare"; setTextColor(android.graphics.Color.WHITE); isChecked = prefs.getBoolean("${kp}_sdcard", true); setPadding(0, 20, 0, 12) }
        spRes.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) { val sc = pos + 1; prefs.edit().putInt("${kp}_res3d", sc).apply(); PrettaCoreBridge.nativeSet3dScale(sc) }
            override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
        }
        swSd.setOnCheckedChangeListener { _, c -> prefs.edit().putBoolean("${kp}_sdcard", c).apply(); PrettaCoreBridge.nativeSetSdCardEnabled(c) }

        val btnProSuite = android.widget.Button(this).apply {
            text = "PANEL PRETTADS PRO (ONLINE / RED / AMIIBO / MII)"
            setTextColor(android.graphics.Color.WHITE)
            setBackgroundColor(android.graphics.Color.parseColor("#3949AB"))
            setOnClickListener { PrettaProSuite.showSuiteDialog(this@GameConfigActivity) }
        }

        val btnPlay = TextView(this).apply {
            text = "JUGAR"
            textSize = 13f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(36, 16, 36, 16)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#D32F2F"))
                cornerRadius = 12f
            }
            setOnClickListener { launchGame() }
        }

        topBar.addView(btnBack)
        topBar.addView(titleCol)
        topBar.addView(btnPlay); (btnPlay.parent as? android.view.ViewGroup)?.let { p -> val idx = p.indexOfChild(btnPlay); p.addView(lblRes, idx); p.addView(spRes, idx + 1); p.addView(lblSolar, idx + 2); p.addView(sbSolar, idx + 3); p.addView(swSd, idx + 4) }
        root.addView(topBar)

        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#262626"))
        }
        val tabCfg = makeTab("CONFIGURACION")
        val tabRa = makeTab("RETROACHIEVEMENTS")
        tabBar.addView(tabCfg)
        tabBar.addView(tabRa)
        root.addView(tabBar)

        val indicatorBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 6)
        }
        val indCfg = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 6, 1f)
            setBackgroundColor(Color.parseColor("#EF5350"))
        }
        val indRa = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 6, 1f)
            setBackgroundColor(Color.TRANSPARENT)
        }
        indicatorBar.addView(indCfg)
        indicatorBar.addView(indRa)
        root.addView(indicatorBar)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val contentCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 24, 32, 48)
        }
        scroll.addView(contentCol)
        root.addView(scroll)

        fun renderTab() {
            contentCol.removeAllViews()
            indCfg.setBackgroundColor(if (activeTab == 0) Color.parseColor("#EF5350") else Color.TRANSPARENT)
            indRa.setBackgroundColor(if (activeTab == 1) Color.parseColor("#EF5350") else Color.TRANSPARENT)

            if (activeTab == 0) {
                val prefKey = "cfg_${fileName}"
                val bootMode = PrettaStore.getStr(this, "${prefKey}_boot", "Por defecto (Con BIOS si existe)")
                val micMode = PrettaStore.getStr(this, "${prefKey}_mic", "Por defecto")
                val layoutMode = PrettaStore.getStr(this, "${prefKey}_layout", "Usar diseno global")
                val slot2Uri = PrettaStore.getStr(this, "slot2_${fileName}", "")
                val slot2Label = if (slot2Uri.isEmpty()) "Ninguno" else PrettaStore.getStr(this, "slot2_name_${fileName}", "Cartucho GBA vinculado")

                contentCol.addView(makeOptionItem("Sistema de arranque / BIOS", bootMode) {
                    val opts = arrayOf(
                        "Por defecto (Con BIOS si existe)",
                        "Arrancar BIOS / Menu Nativo primero",
                        "Arranque directo (Saltar BIOS)"
                    )
                    AlertDialog.Builder(this).setTitle("Sistema de arranque")
                        .setSingleChoiceItems(opts, opts.indexOf(bootMode).coerceAtLeast(0)) { d, idx ->
                            PrettaStore.setStr(this, "${prefKey}_boot", opts[idx])
                            d.dismiss()
                            renderTab()
                        }.setNegativeButton("CANCELAR", null).show()
                })
                contentCol.addView(makeOptionItem("Descargar Caratula HD (GameTDB)", "Automatico por Game ID") {
                    Thread {
                        val f = java.io.File(fileName)
                        val code = PrettaLibraryArtAndShortcuts.extractBinaryGameId(f)
                        val art = PrettaLibraryArtAndShortcuts.fetchBoxArtCached(this, code, romTag)
                        runOnUiThread {
                            val msg = if (art != null) "Caratula descargada ($code)" else "Caratula buscada para $romTitle"
                            android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }.start()
                })
                contentCol.addView(makeOptionItem("Crear Acceso Directo en Inicio", "Icono directo en launcher") {
                    val f = java.io.File(getExternalFilesDir(null) ?: filesDir, "roms/$fileName")
                    val code = PrettaLibraryArtAndShortcuts.extractBinaryGameId(f)
                    val art = java.io.File(getExternalFilesDir(null) ?: filesDir, "boxart/$code.png")
                    val ok = PrettaLibraryArtAndShortcuts.pinGameShortcutToHome(this, f, romTitle, romTag, if (art.exists()) art else null)
                    android.widget.Toast.makeText(this, if (ok) "Acceso directo enviado al escritorio" else "Launcher no soporta acceso directo", android.widget.Toast.LENGTH_SHORT).show()
                })
                contentCol.addView(makeOptionItem("Exportar Respaldo Portable (.pretta)", "Partida + Trucos + Perfil") {
                    val baseName = java.io.File(fileName).nameWithoutExtension
                    val out = PrettaBackupManager.exportPortablePrettaFile(this, baseName)
                    val msg = if (out != null) "Exportado: ${out.name}" else "Sin partida guardada aun para exportar"
                    android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_LONG).show()
                })
                if (slot2Uri.isNotEmpty() && slot2Uri != "MEMORY_EXPANSION") {
                    contentCol.addView(makeOptionItem("Iniciar Cartucho GBA (Intro BIOS + Juego)", slot2Label) {
                        val intent = android.content.Intent(this, GamePlayActivity::class.java).apply {
                            putExtra("rom_uri", slot2Uri)
                            putExtra("rom_title", slot2Label)
                            putExtra("console_tag", "GBA")
                        }
                        startActivity(intent)
                    })
                }

                contentCol.addView(makeOptionItem("Fuente de microfono", micMode) {
                    val opts = arrayOf("Por defecto", "Ninguno", "Soplar (Ruido)", "Microfono del dispositivo")
                    AlertDialog.Builder(this).setTitle("Fuente de microfono")
                        .setSingleChoiceItems(opts, opts.indexOf(micMode).coerceAtLeast(0)) { d, idx ->
                            PrettaStore.setStr(this, "${prefKey}_mic", opts[idx])
                            d.dismiss()
                            renderTab()
                        }.setNegativeButton("CANCELAR", null).show()
                })

                contentCol.addView(makeOptionItem("Disposicion de pantallas", layoutMode) {
                    val opts = arrayOf("Usar diseno global", "Horizontal (Lado a lado)", "Vertical (Arriba / Abajo)", "Pantalla unica")
                    AlertDialog.Builder(this).setTitle("Disposicion de pantallas")
                        .setSingleChoiceItems(opts, opts.indexOf(layoutMode).coerceAtLeast(0)) { d, idx ->
                            PrettaStore.setStr(this, "${prefKey}_layout", opts[idx])
                            d.dismiss()
                            renderTab()
                        }.setNegativeButton("CANCELAR", null).show()
                })

                contentCol.addView(makeOptionItem("GBA Slot-2 (2da Ranura)", slot2Label) {
                    val opts = arrayOf("Ninguno", "Cartucho GBA ROM", "Expansion de memoria")
                    val cur = if (slot2Uri.isEmpty()) 0 else 1
                    AlertDialog.Builder(this).setTitle("GBA Slot-2")
                        .setSingleChoiceItems(opts, cur) { d, idx ->
                            d.dismiss()
                            when (idx) {
                                0 -> {
                                    PrettaStore.setStr(this, "slot2_${fileName}", "")
                                    PrettaStore.setStr(this, "slot2_name_${fileName}", "Ninguno")
                                    renderTab()
                                }
                                1 -> {
                                    val gbaGames = PrettaStore.filteredGames("ALL", false).filter {
                                        it.consoleTag.equals("GBA", true) || it.fileName.lowercase().endsWith(".gba")
                                    }
                                    val items = mutableListOf("Buscar archivo .gba en dispositivo...")
                                    items.addAll(gbaGames.map { it.title })
                                    AlertDialog.Builder(this).setTitle("Elegir cartucho GBA para Slot-2")
                                        .setItems(items.toTypedArray()) { _, gIdx ->
                                            if (gIdx == 0) {
                                                onGbaPicked = { u, lbl ->
                                                    PrettaStore.setStr(this, "slot2_${fileName}", u)
                                                    PrettaStore.setStr(this, "slot2_name_${fileName}", lbl)
                                                    renderTab()
                                                }
                                                pickGbaLauncher.launch(arrayOf("*/*"))
                                            } else {
                                                val chosen = gbaGames[gIdx - 1]
                                                PrettaStore.setStr(this, "slot2_${fileName}", chosen.uriString)
                                                PrettaStore.setStr(this, "slot2_name_${fileName}", chosen.title)
                                                renderTab()
                                            }
                                        }.show()
                                }
                                2 -> {
                                    PrettaStore.setStr(this, "slot2_${fileName}", "MEMORY_EXPANSION")
                                    PrettaStore.setStr(this, "slot2_name_${fileName}", "Expansion de memoria")
                                    renderTab()
                                }
                            }
                        }.setNegativeButton("CANCELAR", null).show()
                })
            } else {
                val raUser = PrettaStore.getStr(this, "ra_user", "")
                val raMsg = TextView(this).apply {
                    text = if (raUser.isEmpty()) {
                        "Inicia sesion en RetroAchievements desde Ajustes para sincronizar trofeos de $romTitle ($romTag)."
                    } else {
                        "Usuario conectado: $raUser - Listo para verificar logros de $romTitle al pulsar JUGAR."
                    }
                    textSize = 14f
                    setTextColor(Color.parseColor("#CCCCCC"))
                    gravity = Gravity.CENTER
                    setPadding(24, 140, 24, 24)
                }
                contentCol.addView(raMsg)
            }
        }

        tabCfg.setOnClickListener { activeTab = 0; renderTab() }
        tabRa.setOnClickListener { activeTab = 1; renderTab() }
        renderTab()
        setContentView(root)
    }

    private fun makeTab(label: String): TextView = TextView(this).apply {
        text = label
        textSize = 12f
        setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(16, 20, 16, 20)
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }

    private fun makeOptionItem(title: String, subtitle: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 22, 8, 22)
            setOnClickListener { onClick() }
            addView(TextView(this@GameConfigActivity).apply {
                text = title
                textSize = 15f
                setTextColor(Color.WHITE)
            })
            addView(TextView(this@GameConfigActivity).apply {
                text = subtitle
                textSize = 13f
                setTextColor(Color.parseColor("#9E9E9E"))
                setPadding(0, 4, 0, 0)
            })
        }
    }

    private fun launchGame() {
        val prefKey = "cfg_${fileName}"
        val bootMode = PrettaStore.getStr(this, "${prefKey}_boot", "Por defecto (Con BIOS si existe)")
        val layoutMode = PrettaStore.getStr(this, "${prefKey}_layout", "Usar diseno global")
        val slot2Uri = PrettaStore.getStr(this, "slot2_${fileName}", "")

        if (layoutMode.startsWith("Horizontal")) PrettaStore.setStr(this, "pg_layout_${fileName}", "Left/Right")
        else if (layoutMode.startsWith("Vertical")) PrettaStore.setStr(this, "pg_layout_${fileName}", "Top/Bottom")
        else if (layoutMode.startsWith("Pantalla")) PrettaStore.setStr(this, "pg_layout_${fileName}", "Single")

        val forceBootBios = bootMode.startsWith("Arrancar BIOS")
        val skipBios = bootMode.startsWith("Arranque directo")

        PrettaStore.recordHistory(this, romUri)
        startActivity(Intent(this, GamePlayActivity::class.java).apply {
            putExtra("rom_title", romTitle)
            putExtra("rom_tag", romTag)
            putExtra("rom_uri", if (forceBootBios) {
                when (romTag.uppercase()) {
                    "GBA" -> "BIOS_BOOT_GBA"
                    "DSI" -> "BIOS_BOOT_DSI"
                    "3DS" -> {
                        val f = java.io.File(romUri)
                        if (f.exists() && f.name.endsWith(".cia", ignoreCase = true)) {
                            PrettaBiosManager.installCiaToSdmcTitle(this@GameConfigActivity, f)
                        }
                        "BIOS_BOOT_3DS"
                    }
                    else -> "BIOS_BOOT_MODE"
                }
            } else romUri)
            if (slot2Uri.isNotEmpty() && slot2Uri != "MEMORY_EXPANSION") {
                putExtra("slot2_uri", slot2Uri)
            }
            putExtra("skip_bios", skipBios)
        })
        finish()
    }
}
