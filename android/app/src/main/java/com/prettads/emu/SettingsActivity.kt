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
            buildSettingsUi()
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
            buildSettingsUi()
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

    private val patchFileLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { patchUri ->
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

    private val patchRomBaseLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { baseUri ->
        if (baseUri != null) {
            pendingBaseRomUri = baseUri
            Toast.makeText(this, "PASO 2: ELIGE EL PARCHE (.IPS, .UPS, .BPS)", Toast.LENGTH_LONG).show()
            patchFileLauncher.launch(arrayOf("*/*"))
        }
    }

    private val exportBackupLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) Thread {
            val n = PrettaBackupManager.exportFullBackup(this, uri)
            runOnUiThread { Toast.makeText(this, "BACKUP EXPORTADO ($n ARCHIVOS)", Toast.LENGTH_LONG).show() }
        }.start()
    }

    private val restoreBackupLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) Thread {
            val n = PrettaBackupManager.restoreFullBackup(this, uri)
            runOnUiThread { Toast.makeText(this, "BACKUP RESTAURADO ($n ARCHIVOS)", Toast.LENGTH_LONG).show(); buildSettingsUi() }
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PrettaBiosManager.syncFromCommonFolders(this)
        buildSettingsUi()
    }

    private fun buildSettingsUi() {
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
                buildSettingsUi()
            }
        }

        // 1. SISTEMA, BIOS Y ROM HACKS
        actionRow("STAR", PrettaLocale.t(this@SettingsActivity, "LANG_TITLE"), PrettaLocale.t(this@SettingsActivity, "LANG_SUB"), PrettaLocale.currentLangLabel(this)) { PrettaLocale.cycleLanguage(this); buildSettingsUi() }
        list.addView(PrettaUiKit.sectionHeader(this, PrettaLocale.t(this@SettingsActivity, "SEC_1"), PrettaLocale.t(this@SettingsActivity, "SEC_1_SUB")))
        val biosSummary = PrettaBiosManager.getCoresSummary(this)
        actionRow("NDS", PrettaLocale.t(this@SettingsActivity, "BIOS_IMP"), biosSummary, PrettaLocale.t(this@SettingsActivity, "BIOS_BTN")) {
            biosFilePicker.launch(arrayOf("*/*"))
        }
        actionRow("NDS", PrettaLocale.t(this@SettingsActivity, "BOOT_DS"), "INICIA FIRMWARE.BIN ORIGINAL DE DS", "ABRIR DS") {
            startActivity(Intent(this, GamePlayActivity::class.java).apply {
                putExtra("rom_title", "NINTENDO DS BIOS"); putExtra("rom_tag", "NDS"); putExtra("rom_uri", "BIOS_BOOT_MODE")
            })
        }
        actionRow("DSi", PrettaLocale.t(this@SettingsActivity, "BOOT_DSI"), "INICIA DSI_NAND.BIN Y DSIWARE", "ABRIR DSi") {
            startActivity(Intent(this, GamePlayActivity::class.java).apply {
                putExtra("rom_title", "NINTENDO DSi NAND"); putExtra("rom_tag", "DSi"); putExtra("rom_uri", "BIOS_BOOT_DSI")
            })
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

        list.addView(PrettaUiKit.sectionHeader(this, "CENTRO NINTENDO 3DS // CITRA", "INSTALADOR CIA, MENÚ HOME, ARTIC BASE Y CARPETAS DE SISTEMA"))
        val appsDirLabel = getSharedPreferences("prettads_prefs", MODE_PRIVATE).getString("citra_apps_dir", "Seleccionar carpeta de juegos 3DS") ?: "Seleccionar carpeta de juegos 3DS"
        val sysDataLabel = PrettaBiosManager.getCitraSysdataDir(this).absolutePath
        addAzaharGrid(
            items = listOf(
                Triple("Conectar con Artic Base", "Conéctate a una consola 3DS real ejecutando Artic Base") {
                    val input = android.widget.EditText(this@SettingsActivity).apply { hint = "IP de la consola 3DS"; setText(getSharedPreferences("prettads_prefs", MODE_PRIVATE).getString("artic_base_ip", "")) }
                    AlertDialog.Builder(this@SettingsActivity).setTitle("Conectar con Artic Base").setView(input)
                        .setPositiveButton("CONECTAR") { _, _ ->
                            val ip = input.text.toString().trim()
                            getSharedPreferences("prettads_prefs", MODE_PRIVATE).edit().putString("artic_base_ip", ip).apply()
                            if (ip.isNotEmpty()) startActivity(Intent(this@SettingsActivity, GamePlayActivity::class.java).apply { putExtra("rom_title", "ARTIC BASE ($ip)"); putExtra("rom_tag", "3DS"); putExtra("rom_uri", "artic://$ip") })
                        }.setNegativeButton("CANCELAR", null).show()
                },
                Triple("Instalar archivo CIA", "Instalar aplicaciones, actualizaciones o DLC (.cia)") { ciaInstallerPicker.launch(arrayOf("*/*")) },
                Triple("Archivos del sistema", "Instalar archivos del sistema o iniciar el Menú HOME") {
                    AlertDialog.Builder(this@SettingsActivity).setTitle("Archivos del sistema 3DS")
                        .setItems(arrayOf("Iniciar Menú HOME 3DS", "Importar 3ds_homemenu.cxi / aes_keys.txt / boot9")) { _, w ->
                            if (w == 0) startActivity(Intent(this@SettingsActivity, GamePlayActivity::class.java).apply { putExtra("rom_title", "NINTENDO 3DS HOME"); putExtra("rom_tag", "3DS"); putExtra("rom_uri", "BIOS_BOOT_3DS") })
                            else biosFilePicker.launch(arrayOf("*/*"))
                        }.show()
                },
                Triple("Multijugador", "Crea tu propia sala de juego o únete a una existente") { startActivity(Intent(this@SettingsActivity, PrettaMultiplayer::class.java)) },
                Triple("Directorio de aplicaciones", appsDirLabel) { appDir3dsPicker.launch(null) },
                Triple("Carpeta de usuario (sysdata)", sysDataLabel) { Toast.makeText(this@SettingsActivity, "Carpeta sysdata: $sysDataLabel", Toast.LENGTH_LONG).show() }
            ),
            icons = listOf("NET", "3DS", "3DS", "NET", "3DS", "GEAR")
        )
        actionRow("GBA", "ABRIR BIOS GBA", "INICIA GBA_BIOS.BIN", "ABRIR GBA") {
                startActivity(Intent(this@SettingsActivity, GamePlayActivity::class.java).apply {
                    putExtra("rom_title", "GBA BIOS"); putExtra("rom_tag", "GBA"); putExtra("rom_uri", "BIOS_BOOT_GBA")
                })
            }
            actionRow("GBA", PrettaLocale.t(this@SettingsActivity, "PATCH_ROM"), "IPS / UPS / BPS", PrettaLocale.t(this@SettingsActivity, "PATCH_BTN")) {
            Toast.makeText(this, "PASO 1: ELIGE LA ROM BASE LIMPIA", Toast.LENGTH_LONG).show()
            patchRomBaseLauncher.launch(arrayOf("*/*"))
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
            buildSettingsUi()
        }
        toggleRow("3DS", "custom_tex", PrettaLocale.t(this@SettingsActivity, "TEX_HD"), "CARGA PAQUETES DE TEXTURAS REMASTERIZADAS", true)
        toggleRow("GEAR", "fps_hud", PrettaLocale.t(this@SettingsActivity, "FPS_HUD"), "MUESTRA VELOCIDAD EN TIEMPO REAL", true)
        val raVal = PrettaStore.getInt(this, "run_ahead_frames", 0)
        actionRow("GEAR", PrettaLocale.t(this@SettingsActivity, "RUN_AHEAD"), "ELIMINA RETARDO DE BOTONES TACTILES Y BLUETOOTH", if (raVal == 0) "OFF" else "${raVal} FRAME(S)") {
            PrettaStore.setInt(this, "run_ahead_frames", (raVal + 1) % 3)
            buildSettingsUi()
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
                buildSettingsUi()
            }.show()
        }
        actionRow("HOST", "EXPLORAR CATALOGO WEB (JSON)", "DESCARGA HOMEBREW O COPIAS DESDE TU SERVIDOR", "ABRIR") { PrettaCatalogClient.openCatalogBrowser(this) }
        actionRow("HOST", PrettaLocale.t(this@SettingsActivity, "WIFI_HOST"), "USA TU TABLET COMO SERVIDOR PRINCIPAL DE PARTIDAS", "INICIAR HOST") {
            PrettaProTools.startWifiTransferServer(this)
        }
        actionRow("STAR", PrettaLocale.t(this@SettingsActivity, "EXP_ZIP"), "EMPAQUETA PARTIDAS, ESTADOS, TRUCOS Y BIOS", "EXPORTAR") {
            exportBackupLauncher.launch("PrettaDS_Backup.zip")
        }
        actionRow("STAR", PrettaLocale.t(this@SettingsActivity, "IMP_ZIP"), "RECUPERA TODO TU PROGRESO DESDE UN .ZIP", "RESTAURAR") {
            restoreBackupLauncher.launch(arrayOf("application/zip"))
        }
        actionRow("STAR", PrettaLocale.t(this@SettingsActivity, "G_CARD"), "HORAS JUGADAS, DESGLOSE POR CONSOLA Y RECORD", "VER STATS") { PrettaRetroSfx.showGamerCard(this) }
        actionRow("GEAR", PrettaLocale.t(this@SettingsActivity, "OTA_UPD"), "COMPRUEBA Y DESCARGA NUEVAS VERSIONES", "BUSCAR UPDATE") {
            PrettaUpdater.checkForUpdates(this)
        }

        scroll.addView(list)
        root.addView(scroll)
        setContentView(root)
    }
}
