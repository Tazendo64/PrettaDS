package com.prettads.emu

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.materialswitch.MaterialSwitch

class SettingsActivity : AppCompatActivity() {
    private var subPage = -1

    private var pendingBaseRomUri: Uri? = null
    private val patchFileLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { patchUri ->
        val baseUri = pendingBaseRomUri
        if (baseUri != null && patchUri != null) {
            Toast.makeText(this, "Aplicando parche de ROM Hack...", Toast.LENGTH_SHORT).show()
            Thread {
                val out = PrettaRomPatcher.applyPatch(this, baseUri, patchUri)
                runOnUiThread {
                    if (out != null) {
                        val tag = PrettaStore.detectConsole(out.name) ?: "GBA"
                        AlertDialog.Builder(this)
                            .setTitle("¡ROM Hack Creado!")
                            .setMessage("Archivo generado:
${out.name}

Consola: $tag
¿Quieres jugarlo ahora mismo?")
                            .setPositiveButton("Jugar Ahora") { _, _ ->
                                startActivity(Intent(this, GamePlayActivity::class.java).apply {
                                    putExtra("rom_title", out.nameWithoutExtension)
                                    putExtra("rom_tag", tag)
                                    putExtra("rom_uri", Uri.fromFile(out).toString())
                                })
                            }
                            .setNegativeButton("Guardar en Biblioteca", null)
                            .show()
                    } else {
                        Toast.makeText(this, "No se pudo aplicar el parche (usa .ips, .ups o .bps válido)", Toast.LENGTH_LONG).show()
                    }
                }
            }.start()
        }
    }
    private val patchRomBaseLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { baseUri ->
        if (baseUri != null) {
            pendingBaseRomUri = baseUri
            Toast.makeText(this, "Ahora selecciona el archivo de parche (.ips, .ups o .bps)", Toast.LENGTH_LONG).show()
            patchFileLauncher.launch(arrayOf("*/*"))
        }
    }
    private val exportBackupLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            Thread {
                val n = PrettaBackupManager.exportFullBackup(this, uri)
                runOnUiThread { Toast.makeText(this, "Backup exportado ($n archivos incluidos)", Toast.LENGTH_LONG).show() }
            }.start()
        }
    }
    private val restoreBackupLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            Thread {
                val n = PrettaBackupManager.restoreFullBackup(this, uri)
                runOnUiThread { Toast.makeText(this, "Backup restaurado ($n archivos recuperados)", Toast.LENGTH_LONG).show() }
            }.start()
        }
    }
    private val coreSoPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) {
            var count = 0
            for (u in uris) { if (PrettaBiosManager.importExternalCore(this, u) != null) count++ }
            Toast.makeText(this, if (count > 0) "$count núcleo(s) .so importados a /cores" else "Selecciona archivos .so válidos", Toast.LENGTH_LONG).show()
            renderSettings()
        }
    }
    private val biosPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            PrettaStore.setStr(this, "bios_uri", uri.toString())
            val n = PrettaBiosManager.importFromTreeUri(this, uri)
            Toast.makeText(this, "Se importaron $n archivos de sistema a /system", Toast.LENGTH_LONG).show()
            renderSettings()
        }
    }

    private val driveSyncPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            PrettaStore.setStr(this, "drive_saves_uri", uri.toString())
            renderSettings()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderSettings()
    }

    private fun renderSettings() {
        val light = PrettaStore.isLightTheme(this)
        val bgCol = if (light) Color.parseColor("#F2EFE8") else Color.parseColor("#141619")
        val cardCol = if (light) Color.parseColor("#E6E3DC") else Color.parseColor("#1E2025")
        val textCol = if (light) Color.parseColor("#191C20") else Color.parseColor("#F2F4F8")
        val subCol = Color.parseColor("#9095A0")

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bgCol) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(20, 20, 24, 20) }
        top.addView(TextView(this).apply {
            text = "←"; textSize = 22f; setTextColor(textCol); setPadding(16, 8, 28, 8)
            setOnClickListener { if (subPage >= 0) { subPage = -1; renderSettings() } else finish() }
        })
        val titles = listOf(
            "Video & Shaders", "Pantallas & Apariencia", "Controles Táctiles",
            "Mando Físico & Vibración", "Audio & Micrófono", "Sistema DS / DSi / 3DS / GBA & BIOS",
            "Guardados, .sav & Cloud Drive", "Avanzado, Red & Comunidades", "RetroAchievements", "Créditos & Licencias"
        )
        top.addView(TextView(this).apply {
            text = if (subPage < 0) "Ajustes Avanzados • PrettaDS" else titles[subPage]
            textSize = 18f; setTypeface(null, Typeface.BOLD); setTextColor(textCol)
        })
        root.addView(top)

        val scroll = ScrollView(this).apply { setPadding(32, 8, 32, 24); layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f) }
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        fun switchCard(key: String, title: String, sub: String, def: Boolean = false) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(28, 20, 24, 20)
                background = GradientDrawable().apply { cornerRadius = 22f; setColor(cardCol) }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14 }
            }
            val tCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@SettingsActivity).apply { text = title; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(textCol) })
                addView(TextView(this@SettingsActivity).apply { text = sub; textSize = 12f; setTextColor(subCol); setPadding(0, 4, 0, 0) })
            }
            val sw = MaterialSwitch(this).apply {
                isChecked = PrettaStore.getBool(this@SettingsActivity, key, def)
                setOnCheckedChangeListener { _, chk -> PrettaStore.setBool(this@SettingsActivity, key, chk) }
            }
            row.addView(tCol); row.addView(sw); listBox.addView(row)
        }

        fun choiceCard(title: String, sub: String, valTxt: String, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(28, 20, 24, 20)
                background = GradientDrawable().apply { cornerRadius = 22f; setColor(cardCol) }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14 }
                setOnClickListener { onClick(); renderSettings() }
            }
            val tCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@SettingsActivity).apply { text = title; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(textCol) })
                addView(TextView(this@SettingsActivity).apply { text = sub; textSize = 12f; setTextColor(subCol); setPadding(0, 4, 0, 0) })
            }
            row.addView(tCol)
            row.addView(TextView(this).apply { text = "$valTxt >"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#3EB85A")) })
            listBox.addView(row)
        }

        fun sliderCard(key: String, title: String, sub: String, maxVal: Int, defVal: Int, suffix: String) {
            val curVal = PrettaStore.getInt(this, key, defVal)
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(28, 20, 28, 20)
                background = GradientDrawable().apply { cornerRadius = 22f; setColor(cardCol) }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14 }
            }
            val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val valTv = TextView(this).apply { text = "$curVal$suffix"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#E59A3C")) }
            header.addView(TextView(this).apply { text = title; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(textCol); layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
            header.addView(valTv)
            box.addView(header)
            box.addView(TextView(this).apply { text = sub; textSize = 12f; setTextColor(subCol); setPadding(0, 4, 0, 10) })
            val sb = SeekBar(this).apply {
                max = maxVal; progress = curVal
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { valTv.text = "$p$suffix"; PrettaStore.setInt(this@SettingsActivity, key, p) }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            box.addView(sb); listBox.addView(box)
        }
        if (subPage < 0) {
            val subs = listOf(
                "Resolución 3D (1x–4x), Shaders (LCD/CRT/HD), Frameskip y límite de FPS",
                "Tema Claro/Oscuro, disposición de pantallas, botones extra y salida TV",
                "Estilo Pretta/Citra/melonDS, opacidad, escala y vibración háptica",
                "Zona muerta de sticks, gatillos analógicos L2/R2, mapeo y vibración",
                "Volumen maestro (0–100%), latencia de audio, refuerzo de graves y micrófono",
                "BIOS/Firmware obligatorios, Nickname, idioma, Slot-2 GBA y reloj RTC",
                "Vincular Google Drive (.sav y Save States), autoguardado y formato raw",
                "Host Universal AP, DNS Wiimmfi/Kaeru/Sudomemo/Pretendo, trucos y Lua",
                "Usuario y Token RetroAchievements, notificaciones, sonido y modo Hardcore",
                "Owner Tazendo64, Pretta Edition, Citra, melonDS, My Boy! y seedlessDS"
            )
            for (i in titles.indices) {
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(24, 20, 24, 20)
                    background = GradientDrawable().apply { cornerRadius = 22f; setColor(cardCol) }
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14 }
                    setOnClickListener { subPage = i; renderSettings() }
                }
                val dot = TextView(this).apply {
                    text = "${i + 1}"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
                    background = GradientDrawable().apply { cornerRadius = 18f; setColor(Color.parseColor(if (i % 2 == 0) "#3EB85A" else "#E65548")) }
                    layoutParams = LinearLayout.LayoutParams(70, 70)
                }
                val col = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(20, 0, 12, 0); layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    addView(TextView(this@SettingsActivity).apply { text = titles[i]; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(textCol) })
                    addView(TextView(this@SettingsActivity).apply { text = subs[i]; textSize = 12f; setTextColor(subCol); setPadding(0, 4, 0, 0) })
                }
                card.addView(dot); card.addView(col); card.addView(TextView(this).apply { text = ">"; textSize = 16f; setTextColor(subCol) })
                listBox.addView(card)
            }
        } else if (subPage == 0) {
            val rOpts = listOf("1x Nativo", "2x HD", "3x Full HD", "4x Ultra HD"); val cur = PrettaStore.getInt(this, "res_3d", 1)
            choiceCard("Resolución Interna 3D", "Mejora la nitidez poligonal en DS y 3DS", rOpts[cur]) { PrettaStore.setInt(this, "res_3d", (cur + 1) % 4) }
            val shd = listOf("Píxel Puro (Nearest)", "Matriz LCD Portátil", "CRT Scanlines", "Realce HD Nítido"); val curS = PrettaStore.getInt(this, "shader_idx", 0)
            choiceCard("Filtro / Shader de Pantalla", "Efecto visual aplicado sobre el juego", shd[curS]) { PrettaStore.setInt(this, "shader_idx", (curS + 1) % 4) }
            val ff = listOf("2x", "4x", "Ilimitado"); val curF = PrettaStore.getInt(this, "ff_speed", 0)
            choiceCard("Velocidad Fast-Forward", "Multiplicador al activar avance rápido", ff[curF]) { PrettaStore.setInt(this, "ff_speed", (curF + 1) % 3) }
            sliderCard("fskip_val", "Frameskip Manual", "Fotogramas saltados en dispositivos de gama baja (0 = desactivado)", 6, 0, " fps")
            switchCard("safe_fskip", "Frameskip Seguro", "Evita parpadeos en menús y efectos 2D/3D", true)
            switchCard("mt_3d", "Renderizado 3D Multi-Hilo", "Aprovecha todos los núcleos ARM64 de tu dispositivo", true)
            switchCard("show_fps", "Mostrar Contador FPS", "Muestra fotogramas por segundo en esquina superior", false)
        } else if (subPage == 1) {
            switchCard("light_theme", "Tema Claro (Crema Suave)", "Cambia entre el modo oscuro carbón y el modo claro", false)
            switchCard("show_extra_add_btns", "Botones ADD FREE FILE / + ADD FOLDER", "Muestra la barra secundaria en la pantalla principal", true)
            val ly = listOf("Horizontal (Lado a Lado)", "Vertical (Arriba / Abajo)", "Pantalla Única", "Híbrido Grande"); val cL = PrettaStore.getInt(this, "scr_layout", 0)
            choiceCard("Disposición de Pantallas", "Organización de las pantallas superior e inferior", ly[cL]) { PrettaStore.setInt(this, "scr_layout", (cL + 1) % 4) }
            val tv = listOf("Modo Pantalla Dual Independiente", "Espejo en TV / Monitor"); val cTv = PrettaStore.getInt(this, "tv_mode", 0)
            choiceCard("Segunda Pantalla / Salida HDMI", "Configuración al conectar a televisor o monitor externo", tv[cTv]) { PrettaStore.setInt(this, "tv_mode", (cTv + 1) % 2) }
        } else if (subPage == 2) {
            val st = listOf("Pretta Edition (Rosa + Ámbar)", "Seedless Dark", "Citra Orange"); val cur = PrettaStore.getInt(this, "pad_style", 0)
            choiceCard("Estilo Visual de Controles", "Apariencia de botones táctiles en partida", st[cur]) { PrettaStore.setInt(this, "pad_style", (cur + 1) % 3) }
            sliderCard("pad_opacity", "Opacidad de Botones Táctiles", "Transparencia de cruceta y botones A/B/X/Y", 100, 75, "%")
            sliderCard("pad_scale", "Escala de Tamaño de Botones", "Ajusta el tamaño de los botones según tu pantalla", 150, 100, "%")
            switchCard("touch_vis", "Mostrar Controles en Pantalla", "Muestra cruceta, Circle Pad y botones", true)
            switchCard("touch_vib", "Vibración al Presionar", "Respuesta háptica al tocar cada botón", true)
            switchCard("hide_gamepad", "Ocultar al Conectar Mando Físico", "Oculta botones táctiles si detecta control Bluetooth/USB", true)
        } else if (subPage == 3) {
            sliderCard("stick_dz", "Zona Muerta de Sticks Analógicos", "Evita movimientos involuntarios en joysticks gastados", 30, 8, "%")
            val rs = listOf("Cursor Táctil", "Cámara / C-Stick", "Desactivado"); val cRs = PrettaStore.getInt(this, "rstick_mode", 0)
            choiceCard("Modo de Stick Derecho", "Función asignada al segundo joystick", rs[cRs]) { PrettaStore.setInt(this, "rstick_mode", (cRs + 1) % 3) }
            switchCard("analog_trig", "Gatillos Analógicos L2 / R2", "Mapea L2 y R2 como botones L y R", true)
            switchCard("rumble_en", "Vibración de Mando Físico", "Activa el motor Rumble Pak en mandos compatibles", true)
        } else if (subPage == 4) {
            sliderCard("master_vol", "Volumen Maestro", "Nivel de salida de audio general del emulador", 100, 90, "%")
            val lat = listOf("Baja (64ms)", "Equilibrada (128ms)", "Alta Estabilidad (256ms)"); val cLat = PrettaStore.getInt(this, "aud_lat", 1)
            choiceCard("Latencia de Audio", "Menor latencia responde más rápido; mayor evita cortes", lat[cLat]) { PrettaStore.setInt(this, "aud_lat", (cLat + 1) % 3) }
            switchCard("sound_en", "Audio Activado", "Activa o silencia el sonido", true)
            switchCard("bass_boost", "Refuerzo de Graves (Bass Boost)", "Mejora el sonido en altavoces de tablet y celular", true)
            switchCard("dev_mic", "Usar Micrófono del Dispositivo", "Permite soplar o hablar en juegos de DS y 3DS", true)
        } else if (subPage == 5) {
            val statusTxt = PrettaBiosManager.getStatusSummary(this)
            choiceCard("Parchear ROM Hack (.ips / .ups / .bps)", "Combina una ROM base limpia con un parche de fan-game o traducción", "Crear ROM Hack") { Toast.makeText(this, "Paso 1: Selecciona la ROM base limpia (.gba, .nds, .3ds)", Toast.LENGTH_LONG).show(); patchRomBaseLauncher.launch(arrayOf("*/*")) }
            choiceCard("Importar Núcleos Externos (.so)", "Carga melonds, citra o mgba_libretro_android.so desde tu almacenamiento", PrettaBiosManager.getCoresSummary(this)) { coreSoPicker.launch(arrayOf("*/*")) }
            choiceCard("Importar Carpeta de BIOS y Firmware", "Escanea y copia bios7.bin, bios9.bin, firmware.bin, dsi_nand.bin, gba_bios.bin y aes_keys.txt", statusTxt) { biosPicker.launch(null) }
            choiceCard("Ver Estado y Ruta Interna de BIOS", "Comprueba qué archivos ya están detectados en /system y /sysdata", "Inspeccionar") {
                AlertDialog.Builder(this)
                    .setTitle("Estado de Archivos BIOS / Firmware")
                    .setMessage(PrettaBiosManager.getDetailedReport(this))
                    .setPositiveButton("Entendido", null)
                    .show()
            }
            choiceCard("Iniciar Menú Nativo BIOS / Firmware DS", "Abre la interfaz original de la consola si tienes firmware.bin instalado", "Arrancar BIOS") {
                startActivity(Intent(this, GamePlayActivity::class.java).apply {
                    putExtra("rom_title", "Nintendo DS Firmware BIOS")
                    putExtra("rom_tag", "NDS")
                    putExtra("rom_uri", "BIOS_BOOT")
                })
            }
            choiceCard("Iniciar Menú Nativo Nintendo DSi (NAND)", "Arranca el sistema operativo DSi y DSiWare (requiere dsi_nand.bin)", "Arrancar DSi") {
                startActivity(Intent(this, GamePlayActivity::class.java).apply {
                    putExtra("rom_title", "Nintendo DSi System Menu")
                    putExtra("rom_tag", "DSi")
                    putExtra("rom_uri", "BIOS_BOOT_DSI")
                })
            }
            choiceCard("Iniciar Menú HOME Nintendo 3DS", "Arranca el entorno de sistema 3DS desde /system/sysdata", "Arrancar 3DS") {
                startActivity(Intent(this, GamePlayActivity::class.java).apply {
                    putExtra("rom_title", "Nintendo 3DS HOME Menu")
                    putExtra("rom_tag", "3DS")
                    putExtra("rom_uri", "BIOS_BOOT_3DS")
                })
            }
            switchCard("boot_bios_first", "Arrancar siempre pasando por logo/menú BIOS", "Muestra la animación de inicio original antes de cargar el cartucho", true)
            val langs = listOf("Español", "English", "日本語"); val cLang = PrettaStore.getInt(this, "sys_lang", 0)
            choiceCard("Idioma del Firmware", "Idioma interno reportado a los juegos", langs[cLang]) { PrettaStore.setInt(this, "sys_lang", (cLang + 1) % 3) }
            val s2 = listOf("Cartucho GBA Vinculado", "Rumble Pak", "Ninguno"); val cS2 = PrettaStore.getInt(this, "slot2_idx", 0)
            choiceCard("Accesorio en Slot-2 (DS)", "Simula cartucho insertado en ranura inferior", s2[cS2]) { PrettaStore.setInt(this, "slot2_idx", (cS2 + 1) % 3) }
            switchCard("rtc_clock", "Sincronizar Reloj en Tiempo Real (RTC)", "Usa la hora y fecha actual de tu dispositivo", true)
        } else if (subPage == 6) {
            val dUri = PrettaStore.getStr(this, "drive_saves_uri", "")
            choiceCard("Carpeta Cloud Drive para .sav y Save States", "Sincroniza tus partidas guardadas directamente con Google Drive", if (dUri.isEmpty()) "Vincular Drive" else "Conectado") { driveSyncPicker.launch(null) }
            switchCard("auto_cloud_sync", "Subida Automática al Guardar", "Respalda el archivo .sav y Save State al pausar o salir", true)
            switchCard("auto_save", "Autoguardado Periódico", "Crea un Save State de respaldo cada 5 minutos", true)
            switchCard("auto_load", "Cargar Última Partida al Abrir", "Reanuda automáticamente desde el último Save State", false)
            switchCard("inc_sav_state", "Incluir .sav dentro del Save State", "Evita pérdida de progreso al cargar estados antiguos", true)
            switchCard("raw_sav", "Formato .sav Puro (Sin Cabecera)", "Máxima compatibilidad con otros emuladores y PC", false)
        } else if (subPage == 7) {
            val dnsList = listOf("Wiimmfi (DS/DSi - 95.217.77.181)", "Kaeru WFC (178.62.43.212)", "Sudomemo DSi (104.248.0.110)", "Pretendo Network (3DS)"); val cDns = PrettaStore.getInt(this, "dns_srv", 0)
            choiceCard("Transferencia Wi-Fi Local (Tablet ↔ PC)", "Abre servidor web en puerto 8080 para descargar .sav y estados desde tu PC sin cables", "Iniciar Wi-Fi") { PrettaProTools.startWifiTransferServer(this) }
            choiceCard("Servidor Online / Comunidad Activa", "Red comunitaria para juego en línea y eventos", dnsList[cDns]) { PrettaStore.setInt(this, "dns_srv", (cDns + 1) % 4) }
            switchCard("ap_host_auto", "Host Universal AP (Multijugador Local)", "Permite jugar entre consolas cercanas por Wi-Fi/Hotspot", true)
            switchCard("unzip_rom", "Descomprimir .zip Automáticamente", "Extrae ROMs comprimidas antes de iniciar", true)
            switchCard("auto_trim", "Recorte Automático (ROM Auto-Trim)", "Elimina espacio vacío para ahorrar almacenamiento", false)
            switchCard("cheats_en", "Activar Trucos (Action Replay / GameShark)", "Habilita códigos de trucos en partida", true)
            switchCard("lua_en", "Activar Scripts Lua", "Permite ejecutar automatizaciones y mods Lua", true)
        } else if (subPage == 8) {
            val raU = PrettaStore.getStr(this, "ra_username", "")
            choiceCard("Cuenta RetroAchievements", "Inicia sesión para registrar tus logros y trofeos", if (raU.isEmpty()) "Iniciar Sesión" else "Conectado: $raU") {
                val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 8) }
                val uEt = EditText(this).apply { hint = "Usuario RetroAchievements"; setText(raU) }
                val pEt = EditText(this).apply { hint = "Contraseña o API Token"; inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
                box.addView(uEt); box.addView(pEt)
                AlertDialog.Builder(this).setTitle("Vincular RetroAchievements").setView(box).setPositiveButton("Guardar") { _, _ ->
                    PrettaStore.setStr(this, "ra_username", uEt.text.toString().trim())
                    PrettaStore.setBool(this, "ra_en", true); renderSettings()
                }.setNegativeButton("Cancelar", null).show()
            }
            switchCard("ra_en", "Activar RetroAchievements", "Identifica el juego y rastrea tus logros", true)
            switchCard("ra_notif", "Notificación al Desbloquear Logro", "Muestra alerta visual en pantalla al ganar un trofeo", true)
            switchCard("ra_sound", "Sonido al Desbloquear Logro", "Reproduce efecto sonoro al conseguir un logro", true)
            switchCard("ra_hardcore", "Modo Hardcore (Clasificatorio)", "Desactiva Save States y rebobinado para puntos oficiales", false)
            switchCard("ra_encore", "Modo Encore", "Permite volver a desbloquear logros ya obtenidos", false)
        } else {
            val credits = listOf(
                "PrettaDS v3.2.0 — Owner & Creador: Tazendo64",
                "Pretta Mascot Edition — Diseño e Identidad Visual",
                "Citra Team — Inspiración Núcleo Nintendo 3DS",
                "Arisotura (melonDS) — Inspiración DS / DSi y Wi-Fi",
                "My Boy! Developers — Inspiración Game Boy Advance",
                "seedlessDS — Inspiración de Diseño Material Móvil"
            )
            for (c in credits) choiceCard(c, "Créditos y Reconocimientos", "★") {}
        }

        scroll.addView(listBox); root.addView(scroll); setContentView(root)
    }
}
