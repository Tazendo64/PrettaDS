package com.prettads.emu

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileOutputStream

class SettingsActivity : AppCompatActivity() {
    private var pendingBaseRomUri: Uri? = null

    private val ciaInstallerPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) {
            val citraDir = PrettaBiosManager.getCitraSysdataDir(this)
            var count = 0
            var lastUri: Uri? = null
            var lastTitle = ""
            for (u in uris) {
                try {
                    val doc = DocumentFile.fromSingleUri(this, u)
                    val name = doc?.name ?: continue
                    val target = File(citraDir, name)
                    contentResolver.openInputStream(u)?.use { inp -> FileOutputStream(target).use { out -> inp.copyTo(out) } }
                    val tid = PrettaBiosManager.installSystemCiaToCitraNand(this, target)
                    var playableTarget = target
                    try {
                        val bytes = target.readBytes()
                        var ncchOff = -1
                        var pos = 0x2000
                        while (pos + 0x200 < bytes.size) {
                            if (bytes[pos + 0x100] == 0x4E.toByte() && bytes[pos + 0x101] == 0x43.toByte() &&
                                bytes[pos + 0x102] == 0x43.toByte() && bytes[pos + 0x103] == 0x48.toByte()) {
                                ncchOff = pos
                                break
                            }
                            pos += 0x40
                        }
                        if (ncchOff > 0) {
                            val cxiOut = File(citraDir, playableTarget.nameWithoutExtension + ".cxi")
                            cxiOut.writeBytes(bytes.copyOfRange(ncchOff, bytes.size))
                            playableTarget = cxiOut
                        }
                    } catch (_: Exception) {}
                    val isSysTid = tid != null && (tid.startsWith("00040010") || tid.startsWith("00040030") || tid.startsWith("0004009b") || tid.startsWith("000400db") || tid.startsWith("00040130") || tid.startsWith("00040138"))
                    if (!isSysTid) {
                        // Extraer NCCH (.cxi) desencriptado del contenedor .cia para ejecucion directa en Citra Libretro
                        var playableFile = target
                        try {
                            val bytes = target.readBytes()
                            var ncchOff = -1
                            var pos = 0x2000
                            while (pos + 0x200 < bytes.size) {
                                if (bytes[pos + 0x100] == 0x4E.toByte() && bytes[pos + 0x101] == 0x43.toByte() &&
                                    bytes[pos + 0x102] == 0x43.toByte() && bytes[pos + 0x103] == 0x48.toByte()) {
                                    ncchOff = pos
                                    break
                                }
                                pos += 0x40
                            }
                            if (ncchOff > 0) {
                                val cxiOut = File(citraDir, target.nameWithoutExtension + ".cxi")
                                cxiOut.writeBytes(bytes.copyOfRange(ncchOff, bytes.size))
                                playableFile = cxiOut
                            }
                        } catch (_: Exception) {}
                        val fileUri = Uri.fromFile(playableFile)
                        PrettaStore.addSingleFileUri(this, fileUri.toString())
                        lastUri = fileUri
                        lastTitle = playableFile.nameWithoutExtension
                    }
                    count++
                } catch (_: Exception) {}
            }
            if (count > 0) {
                PrettaStore.saveLibrarySnapshot(this)
                Toast.makeText(this, "$count ARCHIVO(S) CIA INSTALADOS EN 3DS", Toast.LENGTH_LONG).show()
                if (lastUri != null) {
                    AlertDialog.Builder(this)
                        .setTitle("CIA Instalado")
                        .setMessage("Se instaló $lastTitle en Citra sysdata y se añadió a tu biblioteca.")
                        .setPositiveButton("JUGAR") { _, _ ->
                            startActivity(Intent(this, GamePlayActivity::class.java).apply {
                                putExtra("rom_title", lastTitle)
                                putExtra("rom_tag", "3DS")
                                putExtra("rom_uri", lastUri.toString())
                            })
                        }
                        .setNegativeButton("LISTO", null)
                        .show()
                }
            }
        }
    }

    private val appDir3dsPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) {
            try { contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            getSharedPreferences("prettads_prefs", MODE_PRIVATE).edit().putString("citra_apps_dir", treeUri.lastPathSegment ?: treeUri.toString()).apply()
            val dir = DocumentFile.fromTreeUri(this, treeUri)
            var added = 0
            dir?.listFiles()?.forEach { f ->
                val nm = f.name?.lowercase() ?: ""
                val isSysTitle = nm.startsWith("00040010") || nm.startsWith("00040030") || nm.startsWith("0004009b") || nm.startsWith("000400db") || nm.startsWith("00040130") || nm.startsWith("00040138")
                if (!isSysTitle && (nm.endsWith(".3ds") || nm.endsWith(".cci") || nm.endsWith(".cxi") || nm.endsWith(".3dsx"))) {
                    PrettaStore.addSingleFileUri(this, f.uri.toString())
                    added++
                }
            }
            PrettaStore.saveLibrarySnapshot(this)
            Toast.makeText(this, "Directorio 3DS vinculado ($added títulos)", Toast.LENGTH_LONG).show()
            recreate()
        }
    }

    private val biosFilePicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) {
            val sysDir = PrettaBiosManager.getSystemDir(this)
            val citraDir = PrettaBiosManager.getCitraSysdataDir(this)
            var count = 0
            for (u in uris) {
                try {
                    val doc = DocumentFile.fromSingleUri(this, u)
                    val name = doc?.name ?: continue
                    val low = name.lowercase()
                    val target = if (low == "aes_keys.txt" || low == "seeddb.bin") File(citraDir, name) else File(sysDir, name)
                    contentResolver.openInputStream(u)?.use { inp -> FileOutputStream(target).use { out -> inp.copyTo(out) } }
                    if (low == "aes_keys.txt" || low == "seeddb.bin") {
                        File(sysDir, name).outputStream().use { out -> target.inputStream().use { it.copyTo(out) } }
                    }
                    count++
                } catch (_: Exception) {}
            }
            Toast.makeText(this, "$count ARCHIVO(S) DE SISTEMA INSTALADOS", Toast.LENGTH_LONG).show()
            recreate()
        }
    }

    private val coreSoPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) {
            val coresDir = File(getExternalFilesDir(null), "cores").apply { mkdirs() }
            var count = 0
            for (u in uris) {
                try {
                    val name = DocumentFile.fromSingleUri(this, u)?.name ?: continue
                    if (name.endsWith(".so")) {
                        contentResolver.openInputStream(u)?.use { inp -> FileOutputStream(File(coresDir, name)).use { out -> inp.copyTo(out) } }
                        count++
                    }
                } catch (_: Exception) {}
            }
            Toast.makeText(this, "$count NUCLEO(S) .SO IMPORTADOS", Toast.LENGTH_LONG).show()
        }
    }

    private val patchFileLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { patchUri ->
        val baseUri = pendingBaseRomUri
        if (baseUri != null && patchUri != null) {
            Thread {
                val out = PrettaRomPatcher.applyPatch(this, baseUri, patchUri)
                runOnUiThread {
                    if (out != null) {
                        val tag = PrettaStore.detectConsole(out.name) ?: "GBA"
                        PrettaStore.addSingleFileUri(this, Uri.fromFile(out).toString())
                        PrettaStore.saveLibrarySnapshot(this)
                        AlertDialog.Builder(this)
                            .setTitle("ROM HACK CREADO")
                            .setMessage("ARCHIVO: " + out.name + " (" + tag + ")")
                            .setPositiveButton("JUGAR") { _, _ ->
                                startActivity(Intent(this, GamePlayActivity::class.java).apply {
                                    putExtra("rom_title", out.nameWithoutExtension); putExtra("rom_tag", tag); putExtra("rom_uri", Uri.fromFile(out).toString())
                                })
                            }
                            .setNegativeButton("LISTO", null).show()
                    } else Toast.makeText(this, "PARCHE .IPS/.UPS/.BPS INVALIDO", Toast.LENGTH_LONG).show()
                }
            }.start()
        }
    }

    private val patchRomBaseLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { baseUri ->
        if (baseUri != null) {
            pendingBaseRomUri = baseUri
            Toast.makeText(this, "PASO 2: ELIGE EL PARCHE (.IPS, .UPS, .BPS)", Toast.LENGTH_LONG).show()
            patchFileLauncher.launch("*/*")
        }
    }

    private val exportBackupLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) Thread {
            val n = PrettaBackupManager.exportFullBackup(this, uri)
            runOnUiThread { Toast.makeText(this, "BACKUP EXPORTADO ($n ARCHIVOS)", Toast.LENGTH_LONG).show() }
        }.start()
    }

    private val restoreBackupLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) Thread {
            val n = PrettaBackupManager.restoreFullBackup(this, uri)
            runOnUiThread { Toast.makeText(this, "BACKUP RESTAURADO ($n ARCHIVOS)", Toast.LENGTH_LONG).show(); recreate() }
        }.start()
    }

    private val dsBootLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        startActivity(Intent(this, GamePlayActivity::class.java).apply {
            putExtra("rom_title", "NINTENDO DS"); putExtra("rom_tag", "NDS"); putExtra("rom_uri", uri?.toString() ?: "BIOS_BOOT_MODE")
        })
    }

    private val dsiBootLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        startActivity(Intent(this, GamePlayActivity::class.java).apply {
            putExtra("rom_title", "NINTENDO DSi"); putExtra("rom_tag", "DSi"); putExtra("rom_uri", uri?.toString() ?: "BIOS_BOOT_DSI")
        })
    }

    private val scanDeviceLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) {
            try { contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            Thread {
                val dir = DocumentFile.fromTreeUri(this, treeUri)
                var added = 0
                fun scan(d: DocumentFile?) {
                    d?.listFiles()?.forEach { f ->
                        if (f.isDirectory) scan(f)
                        else if (f.name?.lowercase()?.let { it.endsWith(".nds") || it.endsWith(".3ds") || it.endsWith(".gba") || it.endsWith(".cia") } == true) {
                            PrettaStore.addSingleFileUri(this, f.uri.toString())
                            added++
                        }
                    }
                }
                scan(dir)
                PrettaStore.saveLibrarySnapshot(this)
                runOnUiThread { Toast.makeText(this, "Escaneo completo: $added juegos añadidos", Toast.LENGTH_LONG).show() }
            }.start()
        }
    }

    private val gbaBootLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        startActivity(Intent(this@SettingsActivity, GamePlayActivity::class.java).apply {
            putExtra("rom_title", "GBA"); putExtra("rom_tag", "GBA"); putExtra("rom_uri", uri?.toString() ?: "BIOS_BOOT_GBA")
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PrettaBiosManager.syncFromCommonFolders(this)
        recreate()
    }

    private fun recreate() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(PrettaUiKit.BG_DEEP))
            setPadding(24, 18, 24, 18)
        }

        // Encabezado superior con boton Volver y titulo Pixel Art
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(4, 4, 4, 16)
        }
        val backBtn = TextView(this).apply {
            text = PrettaLocale.t(this@SettingsActivity, "BACK"); textSize = 12f; PrettaUiKit.applyPixelStyle(this, true)
            setTextColor(Color.parseColor("#12100C")); setPadding(28, 16, 28, 16)
            background = PrettaUiKit.accentPillDrawable(16f); PrettaUiKit.attachPressBounce(this)
            setOnClickListener { finish() }
        }
        header.addView(backBtn)

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(22, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = PrettaLocale.t(this@SettingsActivity, "SETTINGS_TITLE"); textSize = 19f; PrettaUiKit.applyPixelStyle(this, true); setTextColor(Color.WHITE)
        })
        titleCol.addView(TextView(this).apply {
            text = PrettaLocale.t(this@SettingsActivity, "SETTINGS_SUB")
            textSize = 13f; PrettaUiKit.applyPixelStyle(this, false); setTextColor(Color.parseColor(PrettaUiKit.TEXT_MUTED))
        })
        header.addView(titleCol)
        root.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(4, 4, 4, 24)
        }

        fun actionRow(iconKey: String, title: String, sub: String, btnText: String, onClick: () -> Unit) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(20, 16, 20, 16)
                background = PrettaUiKit.proCardDrawable(18f, "#382E22", 2)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10 }
            }
            val iconV = ImageView(this).apply {
                setImageDrawable(PrettaPixelIcons.whiteIcon(resources, iconKey, 34))
                layoutParams = LinearLayout.LayoutParams(34, 34).apply { rightMargin = 18 }
            }
            card.addView(iconV)
            val txtCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 14 }
            }
            txtCol.addView(TextView(this).apply { text = title; textSize = 12.5f; PrettaUiKit.applyPixelStyle(this, true); setTextColor(Color.WHITE) })
            txtCol.addView(TextView(this).apply { text = sub; textSize = 13f; PrettaUiKit.applyPixelStyle(this, false); setTextColor(Color.parseColor(PrettaUiKit.TEXT_MUTED)); setPadding(0, 3, 0, 0) })
            card.addView(txtCol)

            val pill = TextView(this).apply {
                text = btnText; textSize = 13f; PrettaUiKit.applyPixelStyle(this, true)
                setTextColor(Color.parseColor("#12100C")); setPadding(20, 11, 20, 11)
                background = PrettaUiKit.accentPillDrawable(14f)
            }
            card.addView(pill)
            PrettaUiKit.attachPressBounce(card)
            card.setOnClickListener { onClick() }
            list.addView(card)
        }

        fun toggleRow(iconKey: String, prefKey: String, title: String, sub: String, defVal: Boolean) {
            var state = PrettaStore.getBool(this, prefKey, defVal)
            actionRow(iconKey, title, sub, if (state) PrettaLocale.t(this@SettingsActivity, "ACTIVE") else PrettaLocale.t(this@SettingsActivity, "INACTIVE")) {
                state = !state
                PrettaStore.setBool(this, prefKey, state)
                recreate()
            }
        }

        // 1. SISTEMA Y BIOS
        list.addView(PrettaUiKit.sectionHeader(this, "CONFIGURACIÓN DE SISTEMA", "Gestión de BIOS, Núcleos y Idioma"))
        actionRow("STAR", "Idioma", "Cambiar idioma de la interfaz", PrettaLocale.currentLangLabel(this)) { 
            val langs = arrayOf("es", "en", "fr", "pt", "it", "de", "ja")
            val names = arrayOf("Español", "English", "Français", "Português", "Italiano", "Deutsch", "日本語")
            AlertDialog.Builder(this).setTitle("Seleccionar Idioma").setItems(names) { _, i -> 
                PrettaStore.setStr(this, "app_lang", langs[i]); recreate() 
            }.show()
        }
        actionRow("NDS", "BIOS y Firmware", PrettaBiosManager.getCoresSummary(this), "IMPORTAR") {
            browseInternalStorage(android.os.Environment.getExternalStorageDirectory(), "ALL")
            if (false) {
            val storageRoot = java.io.File("/storage/emulated/0")
            val subDirs = storageRoot.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.sortedBy { it.name.lowercase() } ?: emptyList()
            val dirNames = (listOf("ESCANEAR TODAS MIS CARPETAS DE BIOS Y FIRMWARE") + subDirs.map { "Carpeta: " + it.name }).toTypedArray()
            android.app.AlertDialog.Builder(this@SettingsActivity)
                .setTitle("Importar BIOS / Firmware (/storage/emulated/0)")
                .setItems(dirNames) { _, dIdx ->
                    Thread {
                        val sysDir = java.io.File(getExternalFilesDir(null), "sysdata").apply { mkdirs() }
                        val targetDirs = if (dIdx == 0) {
                            listOf(
                                java.io.File("/storage/emulated/0/3ds bootroms"),
                                java.io.File("/storage/emulated/0/GBA Bios"),
                                java.io.File("/storage/emulated/0/NDS Bios + Firmware"),
                                java.io.File("/storage/emulated/0/Nintendo DSi Bios and Firmware"),
                                java.io.File("/storage/emulated/0/Download")
                            )
                        } else {
                            listOf(subDirs[dIdx - 1])
                        }
                        var imported = 0
                        val validBiosExts = setOf("bin", "rom", "cxi", "app", "txt", "dat")
                        for (dir in targetDirs) {
                            if (!dir.exists() || !dir.isDirectory) continue
                            dir.walkTopDown().maxDepth(2).forEach { f ->
                                if (!f.isFile || f.extension.lowercase() !in validBiosExts) return@forEach
                                val low = f.name.lowercase()
                                val parentLow = (f.parentFile?.name ?: "").lowercase()
                                val isDsiFolder = "dsi" in parentLow || "dsi" in low
                                val dstName = when {
                                    isDsiFolder && "bios7" in low -> "dsi_bios7.bin"
                                    isDsiFolder && "bios9" in low -> "dsi_bios9.bin"
                                    isDsiFolder && "firmware" in low -> "dsi_firmware.bin"
                                    isDsiFolder && "nand" in low -> "dsi_nand.bin"
                                    "gba" in low && f.length() in 16000..17000 -> "gba_bios.bin"
                                    "bios7" in low && "dsi" !in low && f.length() == 16384L -> "bios7.bin"
                                    "bios9" in low && "dsi" !in low && f.length() == 4096L -> "bios9.bin"
                                    "firmware" in low && "dsi" !in low && f.length() in 131072L..524288L -> "firmware.bin"
                                    "dsi_bios7" in low || ("bios7" in low && "dsi" in low) -> "dsi_bios7.bin"
                                    "dsi_bios9" in low || ("bios9" in low && "dsi" in low) -> "dsi_bios9.bin"
                                    "dsi_firmware" in low || ("firmware" in low && "dsi" in low) -> "dsi_firmware.bin"
                                    "dsi_nand" in low || ("nand" in low && f.length() > 100_000_000L) -> "dsi_nand.bin"
                                    else -> f.name
                                }
                                f.copyTo(java.io.File(sysDir, dstName), overwrite = true)
                                imported++
                            }
                        }
                        PrettaBiosManager.syncFromCommonFolders(this@SettingsActivity)
                        runOnUiThread {
                            recreate()
                            android.widget.Toast.makeText(this@SettingsActivity, "BIOS importadas/actualizadas: $imported archivos", android.widget.Toast.LENGTH_LONG).show()
                        }
                    }.start()
                    }
        }
                .setNegativeButton("Cerrar", null)
                .show() }
        actionRow("GEAR", "Núcleos (Cores)", "Gestionar motores de emulación .so", "CARGAR") { coreSoPicker.launch(arrayOf("*/*")) }
        actionRow("NDS", PrettaLocale.t(this@SettingsActivity, "BOOT_DS"), "INICIA FIRMWARE.BIN O ROM DE DS", "ABRIR DS") {
            dsBootLauncher.launch("*/*")
        }
        actionRow("DSi", PrettaLocale.t(this@SettingsActivity, "BOOT_DSI"), "INICIA DSI_NAND.BIN O ROM DE DSi", "ABRIR DSi") {
            dsiBootLauncher.launch("*/*")
        }
        actionRow("3DS", "BOOT NINTENDO 3DS MENU", "INICIA 3DS_HOMEMENU.CXI O NAND", "ABRIR 3DS") {
            startActivity(android.content.Intent(this@SettingsActivity, GamePlayActivity::class.java).apply {
                putExtra("rom_uri", "BIOS_BOOT_3DS")
                putExtra("rom_title", "Menu HOME 3DS")
                putExtra("console_tag", "3DS")
            })
        }
        actionRow("ONLINE", "Comunidades, Amiibo NFC, Mii y Online", "Wiimmfi, Kaeru, Pretendo, Amiibo 540B y Host AP", "ABRIR") {
            showCommunityAndServicesDialog()
        }
        fun addAzaharGrid(items: List<Triple<String, String, () -> Unit>>, icons: List<String>) {
            val d = resources.displayMetrics.density
            fun dp(v: Int) = (v * d).toInt()
            for (i in items.indices step 2) {
                val row = LinearLayout(this@SettingsActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
                }
                for (col in 0..1) {
                    val idx = i + col
                    if (idx < items.size) {
                        val (title, sub, onClick) = items[idx]
                        val card = LinearLayout(this@SettingsActivity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(dp(14), dp(14), dp(14), dp(14))
                            background = GradientDrawable().apply { setColor(Color.parseColor("#2B2B30")); cornerRadius = 16f * d }
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { if (col == 0 && idx + 1 < items.size) rightMargin = dp(10) }
                        }
                        val iconView = android.widget.ImageView(this@SettingsActivity).apply {
                            setImageDrawable(PrettaPixelIcons.whiteIcon(resources, icons.getOrElse(idx) { "3DS" }, 22))
                            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { rightMargin = dp(12) }
                        }
                        val txtCol = LinearLayout(this@SettingsActivity).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
                        txtCol.addView(android.widget.TextView(this@SettingsActivity).apply { text = title; setTextColor(Color.parseColor("#F2F2F7")); textSize = 14f; setTypeface(null, android.graphics.Typeface.BOLD) })
                        txtCol.addView(android.widget.TextView(this@SettingsActivity).apply { text = sub; setTextColor(Color.parseColor("#A8A8B3")); textSize = 11.5f; setPadding(0, dp(2), 0, 0) })
                        card.addView(iconView); card.addView(txtCol)
                        PrettaUiKit.attachPressBounce(card)
                        card.setOnClickListener { onClick() }
                        row.addView(card)
                    } else {
                        row.addView(android.view.View(this@SettingsActivity).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
                    }
                }
                list.addView(row)
            }
        }

        list.addView(PrettaUiKit.sectionHeader(this, "BIBLIOTECA Y JUEGOS", "Gestión de ROMs y Multijugador"))
        actionRow("3DS", "Escanear Dispositivo", "Buscar ROMs en todo el almacenamiento", "BUSCAR") {
            Thread {
                val folders = listOf("/storage/emulated/0/3DS Games" to "3DS", "/storage/emulated/0/CIA" to "3DS", "/storage/emulated/0/DS Games" to "NDS", "/storage/emulated/0/NDSi Games" to "DSi", "/storage/emulated/0/GBA Games" to "GBA", "/storage/emulated/0/Download" to "")
                val validExts = setOf("3ds", "cci", "cia", "cxi", "app", "nds", "dsi", "srl", "gba", "gb", "gbc")
                for ((dirPath, forcedTag) in folders) {
                    java.io.File(dirPath).listFiles()?.forEach { f ->
                        if (f.isFile && f.extension.lowercase() in validExts) {
                            val ext = f.extension.lowercase()
                            val tag = if (forcedTag.isNotEmpty()) forcedTag else when (ext) { "3ds", "cci", "cia", "cxi", "app" -> "3DS"; "dsi", "srl" -> "DSi"; "gba", "gb", "gbc" -> "GBA"; else -> "NDS" }
                            val uriStr = android.net.Uri.fromFile(f).toString()
                            if (PrettaStore.games.none { it.uriString == uriStr || it.fileName == f.name }) {
                                PrettaStore.games.add(GameRom(f.nameWithoutExtension, f.nameWithoutExtension, f.name, uriStr, tag, false))
                            }
                        }
                    }
                }
                PrettaStore.saveLibrarySnapshot(this@SettingsActivity)
                runOnUiThread { android.widget.Toast.makeText(this@SettingsActivity, "Escaneo directo completado: ${PrettaStore.games.size} juegos", android.widget.Toast.LENGTH_LONG).show() }
            }.start()
        }
        actionRow("NET", "Multijugador", "Salas LAN, Online y Host Universal", "ENTRAR") { startActivity(Intent(this@SettingsActivity, PrettaMultiplayer::class.java)) }
        actionRow("GBA", "ABRIR BIOS GBA", "INICIA GBA_BIOS.BIN O ROM GBA", "ABRIR GBA") {
            gbaBootLauncher.launch("*/*")
        }
            actionRow("GBA", PrettaLocale.t(this@SettingsActivity, "PATCH_ROM"), "IPS / UPS / BPS", PrettaLocale.t(this@SettingsActivity, "PATCH_BTN")) {
            Toast.makeText(this, "PASO 1: ELIGE LA ROM BASE LIMPIA", Toast.LENGTH_LONG).show()
            patchRomBaseLauncher.launch("*/*")
        }
        actionRow("GEAR", PrettaLocale.t(this@SettingsActivity, "CORE_IMP"), "INSTALA MOTORES EXTERNOS ACTUALIZADOS", "CARGAR .SO") {
            coreSoPicker.launch(arrayOf("*/*"))
        }

        // 2. GRAFICOS Y RENDIMIENTO
        list.addView(PrettaUiKit.sectionHeader(this, PrettaLocale.t(this@SettingsActivity, "SEC_2"), PrettaLocale.t(this@SettingsActivity, "SEC_2_SUB")))
        val shaders = arrayOf("NITIDO HD", "MATRIZ LCD", "SCANLINES CRT", "BILINEAL")
        val curSh = PrettaStore.getInt(this, "shader_idx", 0)
        actionRow("3DS", PrettaLocale.t(this@SettingsActivity, "SHADER_DEF"), "FILTRO DE IMAGEN AL INICIAR JUEGOS", shaders[curSh]) {
            PrettaStore.setInt(this, "shader_idx", (curSh + 1) % 4)
            recreate()
        }
        toggleRow("3DS", "custom_tex", PrettaLocale.t(this@SettingsActivity, "TEX_HD"), "CARGA PAQUETES DE TEXTURAS REMASTERIZADAS", true)
        toggleRow("GEAR", "fps_hud", PrettaLocale.t(this@SettingsActivity, "FPS_HUD"), "MUESTRA VELOCIDAD EN TIEMPO REAL", true)
        val raVal = PrettaStore.getInt(this, "run_ahead_frames", 0)
        actionRow("GEAR", PrettaLocale.t(this@SettingsActivity, "RUN_AHEAD"), "ELIMINA RETARDO DE BOTONES TACTILES Y BLUETOOTH", if (raVal == 0) "OFF" else "${raVal} FRAME(S)") {
            PrettaStore.setInt(this, "run_ahead_frames", (raVal + 1) % 3)
            recreate()
        }
        toggleRow("GEAR", "battery_saver", PrettaLocale.t(this@SettingsActivity, "BAT_SAVE"), "REDUCE TEMPERATURA Y CONSUMO EN SESIONES LARGAS", false)

        // 3. CONTROLES Y AUDIO
        list.addView(PrettaUiKit.sectionHeader(this, PrettaLocale.t(this@SettingsActivity, "SEC_3"), PrettaLocale.t(this@SettingsActivity, "SEC_3_SUB")))
        toggleRow("GBA", "ui_sfx_en", PrettaLocale.t(this@SettingsActivity, "UI_SFX"), "SONIDOS 8-BIT AL NAVEGAR POR LA INTERFAZ", true)
        toggleRow("GBA", "sound_en", PrettaLocale.t(this@SettingsActivity, "SND_EN"), "SONIDO ESTEREO SINCRONIZADO A LA FRECUENCIA DEL NUCLEO", true)
        toggleRow("GBA", "rumble_en", PrettaLocale.t(this@SettingsActivity, "RMB_EN"), "RESPUESTA FISICA EN JUEGOS DE DS Y GBA", true)
        toggleRow("NDS", "touch_vis", PrettaLocale.t(this@SettingsActivity, "TCH_VIS"), "MUESTRA BOTONES VIRTUALES SOBRE EL JUEGO", true)
        toggleRow("NDS", "auto_hide_pad", PrettaLocale.t(this@SettingsActivity, "HID_PAD"), "ESCONDE BOTONES EN PANTALLA AL USAR CONTROL FISICO", true)

        // 4. RESPALDO, NUBE Y SERVIDOR HOST
        list.addView(PrettaUiKit.sectionHeader(this, PrettaLocale.t(this@SettingsActivity, "SEC_4"), PrettaLocale.t(this@SettingsActivity, "SEC_4_SUB")))
        val dnsNames = arrayOf("Wiimmfi (DS/DSi)", "Kaeru WFC (DS)", "Sudomemo (DSi)", "Pretendo (3DS)", "Sin DNS personalizado")
        val dnsIps = arrayOf("95.217.77.181", "178.62.43.212", "104.248.0.110", "149.28.124.181", "")
        val dnsIdx = PrettaStore.getInt(this, "dns_srv", 0).coerceIn(0, dnsNames.lastIndex)
        actionRow("HOST", "DNS / Red Online", "PRESET PARA WFC/DSi/3DS: ${dnsNames[dnsIdx]}", "ELEGIR") {
            AlertDialog.Builder(this).setTitle("DNS / Red Online").setItems(dnsNames) { _, idx ->
                PrettaStore.setInt(this, "dns_srv", idx)
                PrettaCoreBridge.nativeSetNetworkConfig(dnsIps[idx])
                Toast.makeText(this, "DNS configurado: ${dnsNames[idx]}", Toast.LENGTH_SHORT).show()
                recreate()
            }.show()
        }
        actionRow("HOST", "EXPLORAR CATALOGO WEB (JSON)", "DESCARGA HOMEBREW O COPIAS DESDE TU SERVIDOR", "ABRIR") { PrettaCatalogClient.openCatalogBrowser(this) }
        actionRow("3DS", "Perfil Mii y Region", "Configurar identidad de consola", "EDITAR") {
            val et = EditText(this).apply { hint = "Apodo Mii"; setText(PrettaStore.getStr(this@SettingsActivity, "mii_nick", "Jugador")) }
            AlertDialog.Builder(this).setTitle("Perfil Mii").setView(et)
                .setPositiveButton("Guardar") { _, _ ->
                    val nick = et.text.toString()
                    PrettaStore.setStr(this@SettingsActivity, "mii_nick", nick)
                    PrettaCoreBridge.nativeSetMiiProfile(nick, PrettaStore.getInt(this@SettingsActivity, "mii_region", 1))
                }.show()
        }
        actionRow("HOST", PrettaLocale.t(this@SettingsActivity, "WIFI_HOST"), "USA TU TABLET COMO SERVIDOR PRINCIPAL DE PARTIDAS", "INICIAR HOST") {
            PrettaProTools.startWifiTransferServer(this)
        }
        actionRow("STAR", PrettaLocale.t(this@SettingsActivity, "EXP_ZIP"), "EMPAQUETA PARTIDAS, ESTADOS, TRUCOS Y BIOS", "EXPORTAR") {
            exportBackupLauncher.launch("PrettaDS_Backup.zip")
        }
        actionRow("STAR", PrettaLocale.t(this@SettingsActivity, "IMP_ZIP"), "RECUPERA TODO TU PROGRESO DESDE UN .ZIP", "RESTAURAR") {
            restoreBackupLauncher.launch("application/zip")
        }
        actionRow("GEAR", "Limpiar Biblioteca", "Elimina todos los juegos escaneados de la lista", "LIMPIAR") {
            AlertDialog.Builder(this).setTitle("¿Limpiar biblioteca?")
                .setMessage("¿Estás seguro de que deseas eliminar todos los juegos de tu biblioteca? Esta acción no se puede deshacer.")
                .setPositiveButton("LIMPIAR") { _, _ ->
                    getSharedPreferences("prettads_store", MODE_PRIVATE).edit().clear().apply()
                    PrettaStore.saveLibrarySnapshot(this)
                    Toast.makeText(this, "Biblioteca vaciada", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("CANCELAR", null).show()
        }
        actionRow("STAR", PrettaLocale.t(this@SettingsActivity, "G_CARD"), "HORAS JUGADAS, DESGLOSE POR CONSOLA Y RECORD", "VER STATS") { PrettaRetroSfx.showGamerCard(this) }
        actionRow("GEAR", PrettaLocale.t(this@SettingsActivity, "OTA_UPD"), "COMPRUEBA Y DESCARGA NUEVAS VERSIONES", "BUSCAR UPDATE") {
            PrettaUpdater.checkForUpdates(this)
        }

        scroll.addView(list)
        root.addView(scroll)
        setContentView(root)
    }


    private fun showCommunityAndServicesDialog() {
        val items = arrayOf(
            "Amiibo NFC: Generar Mario (.bin 540B)",
            "Amiibo NFC: Generar Link (.bin 540B)",
            "Amiibo NFC: Generar Kirby (.bin 540B)",
            "Amiibo NFC: Generar Pikachu (.bin 540B)",
            "Amiibo NFC: Generar Samus (.bin 540B)",
            "Amiibo NFC: Generar Canela (.bin 540B)",
            "Perfil Mii y Region: America (USA)",
            "Perfil Mii y Region: Europa (EUR)",
            "Perfil Mii y Region: Japon (JPN)",
            "DNS Comunidad: Kaeru WFC (178.62.43.212)",
            "DNS Comunidad: Wiimmfi WFC (95.217.77.151)",
            "DNS Comunidad: Pretendo & NetPass (88.198.47.46)",
            "DNS Comunidad: AltWFC / WiiLink",
            "Host Universal AP (Punto de Acceso 4 Consolas)",
            if (PrettaCommunityEngine.verifiedOnlineMode) "Desactivar Modo Online Verificado" else "Activar Modo Online Verificado (Anti-Cheat)"
        )
        android.app.AlertDialog.Builder(this)
            .setTitle("Servicios Online, Amiibo NFC y Comunidades")
            .setItems(items) { _, which ->
                if (which == 6 || which == 7 || which == 8) {
                    val consoles = arrayOf("GBA (Entrenador & Link ID)", "Nintendo DS (Apodo & MAC Virtual)", "Nintendo DSi (Perfil & Cámara)", "Nintendo 3DS (Mii & Friend Code)")
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Perfiles de Jugador por Consola")
                        .setItems(consoles) { _, cIdx ->
                            val cTag = arrayOf("GBA", "NDS", "DSi", "3DS")[cIdx]
                            val curNick = PrettaStore.getStr(this, "profile_nick_$cTag", "Lucky")
                            val curCode = PrettaStore.getStr(this, "profile_code_$cTag", when (cTag) {
                                "GBA" -> "ID-48291"
                                "NDS" -> "02:09:BF:14:2A:88"
                                "DSi" -> "DSi-0019-8842"
                                else -> "3497-6210-8841"
                            })
                            val box = android.widget.LinearLayout(this).apply {
                                orientation = android.widget.LinearLayout.VERTICAL; setPadding(40, 24, 40, 12)
                            }
                            val etNick = android.widget.EditText(this).apply { hint = "Apodo del jugador"; setText(curNick) }
                            val etCode = android.widget.EditText(this).apply { hint = "Friend Code / MAC / Trainer ID"; setText(curCode) }
                            box.addView(etNick); box.addView(etCode)
                            android.app.AlertDialog.Builder(this)
                                .setTitle("Perfil $cTag")
                                .setView(box)
                                .setPositiveButton("Guardar Perfil") { _, _ ->
                                    val n = etNick.text.toString().trim().ifEmpty { "Lucky" }
                                    val cd = etCode.text.toString().trim().ifEmpty { curCode }
                                    PrettaStore.setStr(this, "profile_nick_$cTag", n)
                                    PrettaStore.setStr(this, "profile_code_$cTag", cd)
                                    if (cTag == "3DS") PrettaCommunityEngine.saveMiiAndRegion(this, n, 1)
                                    android.widget.Toast.makeText(this, "Perfil $cTag guardado: $n ($cd)", android.widget.Toast.LENGTH_LONG).show()
                                }
                                .setNegativeButton("Cancelar", null).show()
                        }.show()
                    return@setItems
                }
                val msg = when (which) {
                    0 -> "Amiibo listo: " + PrettaCommunityEngine.generateVirtualAmiibo(this, "Mario").name
                    1 -> "Amiibo listo: " + PrettaCommunityEngine.generateVirtualAmiibo(this, "Link").name
                    2 -> "Amiibo listo: " + PrettaCommunityEngine.generateVirtualAmiibo(this, "Kirby").name
                    3 -> "Amiibo listo: " + PrettaCommunityEngine.generateVirtualAmiibo(this, "Pikachu").name
                    4 -> "Amiibo listo: " + PrettaCommunityEngine.generateVirtualAmiibo(this, "Samus").name
                    5 -> "Amiibo listo: " + PrettaCommunityEngine.generateVirtualAmiibo(this, "Canela").name
                    6 -> PrettaCommunityEngine.saveMiiAndRegion(this, PrettaStore.getStr(this, "mii_nickname", "Jugador"), 1)
                    7 -> PrettaCommunityEngine.saveMiiAndRegion(this, PrettaStore.getStr(this, "mii_nickname", "Jugador"), 2)
                    8 -> PrettaCommunityEngine.saveMiiAndRegion(this, PrettaStore.getStr(this, "mii_nickname", "Jugador"), 0)
                    9 -> PrettaCommunityEngine.applyCommunityDns(this, "Kaeru")
                    10 -> PrettaCommunityEngine.applyCommunityDns(this, "Wiimmfi")
                    11 -> PrettaCommunityEngine.applyCommunityDns(this, "Pretendo")
                    12 -> PrettaCommunityEngine.applyCommunityDns(this, "AltWFC")
                    13 -> PrettaCommunityEngine.startUniversalHostAp(6490)
                    14 -> PrettaCommunityEngine.toggleVerifiedOnline(!PrettaCommunityEngine.verifiedOnlineMode)
                    15 -> "Dashboard Web activo: " + PrettaNetManager.startWebDashboard(this, 8080)
                    16 -> {
                        PrettaCompanionAndTranslator.startWiFiSecondScreen(8899)
                        "Pantalla Tactil Wi-Fi: http://" + PrettaNetManager.getLocalIpAddress() + ":8899"
                    }
                    17 -> {
                        val fc = PrettaNetManager.getOrCreateFriendCode(this)
                        "Tu Codigo de Amigo 12 digitos: $fc"
                    }
                    18 -> {
                        PrettaNetManager.triggerStreetPassRelay(this) { r ->
                            runOnUiThread { android.widget.Toast.makeText(this, r, android.widget.Toast.LENGTH_LONG).show() }
                        }
                        "Sincronizando buzón StreetPass Relay..."
                    }
                    19 -> {
                        val etIp = android.widget.EditText(this).apply { hint = "IP de Dolphin (ej. 192.168.1.50)"; setText("192.168.1.50") }
                        android.app.AlertDialog.Builder(this)
                            .setTitle("Enlace GBA-GameCube (JoyBus TCP :49420)")
                            .setView(etIp)
                            .setPositiveButton("Conectar") { _, _ ->
                                val ip = etIp.text.toString().trim()
                                PrettaNetManager.connectJoyBusGameCube(ip, 49420) { st ->
                                    runOnUiThread { android.widget.Toast.makeText(this, st, android.widget.Toast.LENGTH_LONG).show() }
                                }
                            }
                            .setNegativeButton("Cancelar", null).show()
                        "Configurando JoyBus TCP..."
                    }
                    else -> PrettaCommunityEngine.toggleVerifiedOnline(!PrettaCommunityEngine.verifiedOnlineMode)
                }
                android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private fun makePixelArtFileIcon(type: Int): android.graphics.drawable.BitmapDrawable {
        val bmp = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint().apply { isAntiAlias = false; style = android.graphics.Paint.Style.FILL }
        when (type) {
            0 -> {
                p.color = android.graphics.Color.parseColor("#58A6FF")
                c.drawRect(7f, 2f, 9f, 13f, p)
                c.drawRect(5f, 4f, 11f, 6f, p)
                c.drawRect(3f, 6f, 13f, 8f, p)
            }
            1 -> {
                p.color = android.graphics.Color.parseColor("#3FB950")
                c.drawRect(6f, 2f, 10f, 14f, p)
                c.drawRect(2f, 6f, 14f, 10f, p)
            }
            2 -> {
                p.color = android.graphics.Color.parseColor("#D29922")
                c.drawRect(1f, 3f, 7f, 5f, p)
                p.color = android.graphics.Color.parseColor("#F2CC60")
                c.drawRect(1f, 5f, 15f, 13f, p)
                p.color = android.graphics.Color.parseColor("#B07D16")
                c.drawRect(1f, 12f, 15f, 14f, p)
            }
            else -> {
                p.color = android.graphics.Color.parseColor("#C9D1D9")
                c.drawRect(3f, 1f, 11f, 15f, p)
                c.drawRect(11f, 3f, 13f, 15f, p)
                p.color = android.graphics.Color.parseColor("#58A6FF")
                c.drawRect(5f, 5f, 11f, 9f, p)
                p.color = android.graphics.Color.parseColor("#8B949E")
                c.drawRect(5f, 11f, 11f, 12f, p)
            }
        }
        val scaled = android.graphics.Bitmap.createScaledBitmap(bmp, 48, 48, false)
        return android.graphics.drawable.BitmapDrawable(resources, scaled)
    }

    private fun showImportSourceDialog(consoleTag: String, fallbackSafAction: () -> Unit) {
        val opts = arrayOf(
            "Explorar Almacenamiento Interno (/storage/emulated/0)",
            "Selector de Archivos del Sistema (Android)"
        )
        android.app.AlertDialog.Builder(this)
            .setTitle("Importar BIOS / Archivos $consoleTag")
            .setItems(opts) { _, which ->
                if (which == 0) {
                    browseInternalStorage(android.os.Environment.getExternalStorageDirectory(), consoleTag)
                } else {
                    fallbackSafAction()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun browseInternalStorage(dir: java.io.File, consoleTag: String) {
        val entries = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
        val labels = mutableListOf<String>()
        val iconTypes = mutableListOf<Int>()
        if (dir.parentFile != null && dir.absolutePath != "/storage/emulated/0") {
            labels.add(".. (Subir carpeta)")
            iconTypes.add(0)
        }
        labels.add("IMPORTAR TODA ESTA CARPETA")
        iconTypes.add(1)
        entries.forEach { f ->
            if (f.isDirectory) {
                labels.add(f.name)
                iconTypes.add(2)
            } else {
                labels.add("${f.name} (${f.length() / 1024} KB)")
                iconTypes.add(3)
            }
        }

        val adapter = object : android.widget.ArrayAdapter<String>(this, android.R.layout.select_dialog_item, labels) {
            override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup): android.view.View {
                val tv = super.getView(position, convertView, parent) as android.widget.TextView
                tv.setCompoundDrawablesWithIntrinsicBounds(makePixelArtFileIcon(iconTypes[position]), null, null, null)
                tv.compoundDrawablePadding = 24
                tv.textSize = 14f
                return tv
            }
        }

        android.app.AlertDialog.Builder(this)
            .setTitle(dir.name.ifEmpty { "Almacenamiento Interno" })
            .setAdapter(adapter) { _, idx ->
                var cursor = 0
                if (dir.parentFile != null && dir.absolutePath != "/storage/emulated/0") {
                    if (idx == 0) {
                        dir.parentFile?.let { browseInternalStorage(it, consoleTag) }
                        return@setAdapter
                    }
                    cursor++
                }
                if (idx == cursor) {
                    Thread {
                        val count = importFolderRecursive(dir, consoleTag)
                        runOnUiThread {
                            recreate()
                            android.widget.Toast.makeText(this, "Importados $count archivos de ${dir.name}", android.widget.Toast.LENGTH_LONG).show()
                        }
                    }.start()
                    return@setAdapter
                }
                val chosen = entries[idx - cursor - 1]
                if (chosen.isDirectory) {
                    browseInternalStorage(chosen, consoleTag)
                } else {
                    Thread {
                        val count = importSingleFile(chosen, consoleTag)
                        runOnUiThread {
                            recreate()
                            android.widget.Toast.makeText(this, if (count > 0) "Importado: ${chosen.name}" else "Archivo copiado a system/", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }.start()
                }
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private fun importFolderRecursive(folder: java.io.File, consoleTag: String): Int {
        var total = 0
        folder.walkTopDown().maxDepth(3).filter { it.isFile }.forEach { f ->
            total += importSingleFile(f, consoleTag)
        }
        return total
    }

    private fun importSingleFile(src: java.io.File, consoleTag: String): Int {
        val sysDir = java.io.File(filesDir, "system").apply { mkdirs() }
        val extSys = java.io.File(getExternalFilesDir(null) ?: filesDir, "sysdata").apply { mkdirs() }
        val citraDir = java.io.File(sysDir, "Citra").apply { mkdirs() }
        val low = src.name.lowercase()
        return try {
            when {
                low.endsWith(".cia") -> {
                    val citraSo = "${applicationInfo.nativeLibraryDir}/libcitra_libretro_android.so"
                    val ok = PrettaCoreBridge.nativeInstall3dsCia(citraSo, src.absolutePath, sysDir.absolutePath, filesDir.absolutePath)
                    if (ok) 1 else 0
                }
                low.endsWith(".3dsx") -> {
                    val sdmc = java.io.File(filesDir, "Citra/sdmc").apply { mkdirs() }
                    src.copyTo(java.io.File(sdmc, src.name), overwrite = true)
                    1
                }
                consoleTag == "3DS" || low in listOf("boot9.bin", "boot11.bin", "otp.bin", "aes_keys.txt", "seeddb.bin", "shared_font.bin", "movable.sed", "secureinfo_a") -> {
                    src.copyTo(java.io.File(sysDir, src.name), overwrite = true); src.copyTo(java.io.File(extSys, src.name), overwrite = true)
                    src.copyTo(java.io.File(citraDir, src.name), overwrite = true)
                    1
                }
                consoleTag == "DSi" || src.length() > 100_000_000L -> {
                    val dstName = when {
                        src.length() > 100_000_000L -> "dsi_nand.bin"
                        low == "bios7.bin" || low == "dsi_bios7.bin" -> "dsi_bios7.bin"
                        low == "bios9.bin" || low == "dsi_bios9.bin" -> "dsi_bios9.bin"
                        low == "firmware.bin" || low == "dsi_firmware.bin" -> "dsi_firmware.bin"
                        else -> src.name
                    }
                    src.copyTo(java.io.File(sysDir, dstName), overwrite = true); src.copyTo(java.io.File(extSys, dstName), overwrite = true)
                    1
                }
                else -> {
                    src.copyTo(java.io.File(sysDir, src.name), overwrite = true); src.copyTo(java.io.File(extSys, src.name), overwrite = true)
                    1
                }
            }
        } catch (_: Exception) { 0 }
    }

}
