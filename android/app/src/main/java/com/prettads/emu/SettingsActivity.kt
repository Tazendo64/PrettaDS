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
            setTextColor(Color.parseColor("#12100C")); setPadding(22, 12, 22, 12)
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
            textSize = 10f; PrettaUiKit.applyPixelStyle(this, false); setTextColor(Color.parseColor(PrettaUiKit.TEXT_MUTED))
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
            txtCol.addView(TextView(this).apply { text = sub; textSize = 10f; PrettaUiKit.applyPixelStyle(this, false); setTextColor(Color.parseColor(PrettaUiKit.TEXT_MUTED)); setPadding(0, 3, 0, 0) })
            card.addView(txtCol)

            val pill = TextView(this).apply {
                text = btnText; textSize = 11f; PrettaUiKit.applyPixelStyle(this, true)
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
        list.addView(PrettaUiKit.sectionHeader(this, PrettaLocale.t(this@SettingsActivity, "SEC_1"), "GESTION DE FIRMWARE NATIVO, ARCHIVOS COMPLEMENTARIOS Y PARCHES"))
        val biosSummary = PrettaBiosManager.getCoresSummary(this)
        actionRow("NDS", "IMPORTAR BIOS Y ARCHIVOS COMPLEMENTARIOS", biosSummary, "IMPORTAR") {
            biosFilePicker.launch(arrayOf("*/*"))
        }
        actionRow("NDS", "ARRANCAR MENU NATIVO NINTENDO DS", "INICIA FIRMWARE.BIN ORIGINAL DE DS", "ABRIR DS") {
            startActivity(Intent(this, GamePlayActivity::class.java).apply {
                putExtra("rom_title", "NINTENDO DS BIOS"); putExtra("rom_tag", "NDS"); putExtra("rom_uri", "BIOS_BOOT")
            })
        }
        actionRow("DSi", "ARRANCAR MENU NATIVO NINTENDO DSi", "INICIA DSI_NAND.BIN Y DSIWARE", "ABRIR DSi") {
            startActivity(Intent(this, GamePlayActivity::class.java).apply {
                putExtra("rom_title", "NINTENDO DSi NAND"); putExtra("rom_tag", "DSi"); putExtra("rom_uri", "BIOS_BOOT_DSI")
            })
        }
        actionRow("3DS", "ARRANCAR MENU HOME NINTENDO 3DS", "INICIA ENTORNO 3DS DESDE CITRA SYSDATA", "ABRIR 3DS") {
            startActivity(Intent(this, GamePlayActivity::class.java).apply {
                putExtra("rom_title", "NINTENDO 3DS HOME"); putExtra("rom_tag", "3DS"); putExtra("rom_uri", "BIOS_BOOT_3DS")
            })
        }
        actionRow("GBA", "PARCHEAR ROM HACK (.IPS / .UPS / .BPS)", "COMBINA ROM BASE LIMPIA CON PARCHE FAN-GAME", "PARCHEAR") {
            Toast.makeText(this, "PASO 1: ELIGE LA ROM BASE LIMPIA", Toast.LENGTH_LONG).show()
            patchRomBaseLauncher.launch(arrayOf("*/*"))
        }
        actionRow("GEAR", "IMPORTAR NUCLEOS LIBRETRO (.SO)", "INSTALA MOTORES EXTERNOS ACTUALIZADOS", "CARGAR .SO") {
            coreSoPicker.launch(arrayOf("*/*"))
        }

        // 2. GRAFICOS Y RENDIMIENTO
        list.addView(PrettaUiKit.sectionHeader(this, PrettaLocale.t(this@SettingsActivity, "SEC_2"), "MOTOR OPENGL ES 3.0, SHADERS GLSL Y CONTROL TERMICO"))
        val shaders = arrayOf("NITIDO HD", "MATRIZ LCD", "SCANLINES CRT", "BILINEAL")
        val curSh = PrettaStore.getInt(this, "shader_idx", 0)
        actionRow("3DS", "SHADER GPU POR DEFECTO", "FILTRO DE IMAGEN AL INICIAR JUEGOS", shaders[curSh]) {
            PrettaStore.setInt(this, "shader_idx", (curSh + 1) % 4)
            buildSettingsUi()
        }
        toggleRow("3DS", "custom_tex", "TEXTURAS PERSONALIZADAS HD", "CARGA PAQUETES DE TEXTURAS REMASTERIZADAS", true)
        toggleRow("GEAR", "fps_hud", "CONTADOR DE FPS EN PARTIDA", "MUESTRA VELOCIDAD EN TIEMPO REAL", true)
        val raVal = PrettaStore.getInt(this, "run_ahead_frames", 0)
        actionRow("GEAR", "RUN-AHEAD (CERO LATENCIA DE ENTRADA)", "ELIMINA RETARDO DE BOTONES TACTILES Y BLUETOOTH", if (raVal == 0) "OFF" else "${raVal} FRAME(S)") {
            PrettaStore.setInt(this, "run_ahead_frames", (raVal + 1) % 3)
            buildSettingsUi()
        }
        toggleRow("GEAR", "battery_saver", "MODO AHORRO DE BATERIA", "REDUCE TEMPERATURA Y CONSUMO EN SESIONES LARGAS", false)

        // 3. CONTROLES Y AUDIO
        list.addView(PrettaUiKit.sectionHeader(this, PrettaLocale.t(this@SettingsActivity, "SEC_3"), "SONIDO OPENSL ES SINCRONIZADO Y MANDOS FISICOS"))
        toggleRow("GBA", "ui_sfx_en", "EFECTOS RETRO CHIPTUNE EN MENUS", "SONIDOS 8-BIT AL NAVEGAR POR LA INTERFAZ", true)
        toggleRow("GBA", "sound_en", "AUDIO NATIVO OPENSL ES", "SONIDO ESTEREO SINCRONIZADO A LA FRECUENCIA DEL NUCLEO", true)
        toggleRow("GBA", "rumble_en", "VIBRACION HAPTICA (RUMBLE PAK)", "RESPUESTA FISICA EN JUEGOS DE DS Y GBA", true)
        toggleRow("NDS", "touch_vis", "CONTROLES TACTILES EN PANTALLA", "MUESTRA BOTONES VIRTUALES SOBRE EL JUEGO", true)
        toggleRow("NDS", "auto_hide_pad", "OCULTAR TACTIL CON MANDO BLUETOOTH", "ESCONDE BOTONES EN PANTALLA AL USAR CONTROL FISICO", true)

        // 4. RESPALDO, NUBE Y SERVIDOR HOST
        list.addView(PrettaUiKit.sectionHeader(this, PrettaLocale.t(this@SettingsActivity, "SEC_4"), "EXPORTACION .ZIP, RED LOCAL Y ACTUALIZACIONES"))
        actionRow("HOST", "SERVIDOR HOST WI-FI (PUERTO 8080)", "USA TU TABLET COMO SERVIDOR PRINCIPAL DE PARTIDAS", "INICIAR HOST") {
            PrettaProTools.startWifiTransferServer(this)
        }
        actionRow("STAR", "EXPORTAR BACKUP TOTAL (.ZIP)", "EMPAQUETA PARTIDAS, ESTADOS, TRUCOS Y BIOS", "EXPORTAR") {
            exportBackupLauncher.launch("PrettaDS_Backup.zip")
        }
        actionRow("STAR", "RESTAURAR BACKUP TOTAL (.ZIP)", "RECUPERA TODO TU PROGRESO DESDE UN .ZIP", "RESTAURAR") {
            restoreBackupLauncher.launch(arrayOf("application/zip"))
        }
        actionRow("STAR", "TARJETA DE ESTADISTICAS (GAMER CARD)", "HORAS JUGADAS, DESGLOSE POR CONSOLA Y RECORD", "VER STATS") { PrettaRetroSfx.showGamerCard(this) }
        actionRow("GEAR", "ACTUALIZAR PRETTADS (GITHUB OTA)", "COMPRUEBA Y DESCARGA NUEVAS VERSIONES", "BUSCAR UPDATE") {
            PrettaUpdater.checkForUpdates(this)
        }

        scroll.addView(list)
        root.addView(scroll)
        setContentView(root)
    }
}
