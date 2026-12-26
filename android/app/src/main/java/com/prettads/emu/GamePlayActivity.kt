package com.prettads.emu

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class GamePlayActivity : AppCompatActivity() {
    @Volatile private var running = false
    @Volatile private var paused = false
    private var emuThread: Thread? = null
    private var fastForward = false
    @Volatile private var turboAB = false
    private var editLayoutMode = false
    private var currentRomTitle = "PrettaDS"
    private var gameKey = "default"
    private var romFileName = ""
    private var sessionStartMs = 0L
    @Volatile private var liveMicActive = false
    private var padLayerRef: FrameLayout? = null
    private var touchVisible = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bootLog = File(filesDir, "last_boot.log")
        bootLog.writeText("START title=${intent.getStringExtra("rom_title")} tag=${intent.getStringExtra("rom_tag")} uri=${intent.getStringExtra("rom_uri")}\n")
        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            bootLog.appendText("CRASH: ${e.stackTraceToString()}\n")
        }
        window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        val title = intent.getStringExtra("rom_title") ?: "PrettaDS Game"
        val tag = intent.getStringExtra("rom_tag") ?: "NDS"
        val uriStr = intent.getStringExtra("rom_uri") ?: ""
        val slot2Uri = intent.getStringExtra("slot2_rom_uri") ?: ""
        val hostSkin = intent.getStringExtra("host_console_skin") ?: ""
        currentRomTitle = title
        romFileName = android.net.Uri.parse(uriStr).lastPathSegment?.substringAfterLast('/') ?: title
        gameKey = title.replace(Regex("[^a-zA-Z0-9]"), "_")

        if (uriStr.isEmpty()) {
            Toast.makeText(this, "URI de ROM vacía", Toast.LENGTH_SHORT).show()
            finish(); return
        }
        showAnimatedLoadingSplash(title, tag, uriStr, slot2Uri)
    }

    private fun showAnimatedLoadingSplash(title: String, tag: String, uriStr: String, slot2Uri: String) {
        val hex = when (tag) { "3DS" -> "#F27328"; "GBA" -> "#735AE1"; "DSi" -> "#35A7FF"; else -> "#2D9BEB" }
        val root = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0D0F14")) }
        val bannerBmp = PrettaBoxartFetcher.getCachedBoxart(this, title, tag) ?: PrettaRomBanner.getIcon(this, uriStr)

        val bgArtwork = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; alpha = 0.22f
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            addView(ImageView(this@GamePlayActivity).apply {
                if (bannerBmp != null) setImageBitmap(bannerBmp) else setImageResource(R.drawable.ic_launcher)
                layoutParams = LinearLayout.LayoutParams(420, 420)
            })
            addView(TextView(this@GamePlayActivity).apply { text = title.uppercase(); textSize = 38f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor(hex)); gravity = Gravity.CENTER })
        }
        root.addView(bgArtwork)

        val bannerBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(44, 34, 52, 34)
            background = GradientDrawable().apply { cornerRadius = 26f; setColor(Color.parseColor("#CC1A1D24")); setStroke(3, Color.parseColor("#E59A3C")) }
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            translationX = -140f; alpha = 0f
        }
        bannerBox.addView(TextView(this).apply {
            text = if (bannerBmp != null) "" else tag; textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = if (bannerBmp != null) BitmapDrawable(resources, bannerBmp) else GradientDrawable().apply { cornerRadius = 24f; setColor(Color.parseColor(hex)) }
            layoutParams = LinearLayout.LayoutParams(132, 132)
        })

        val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 0, 0, 0) }
        textCol.addView(TextView(this).apply { text = title; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#E59A3C")) })
        val loadingRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 4, 0, 6) }
        loadingRow.addView(TextView(this).apply { text = "LOADING "; textSize = 26f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE) })
        val dots = List(3) { idx -> TextView(this).apply { text = "● "; textSize = 16f; setTextColor(Color.parseColor(if (idx == 1) "#E59A3C" else "#E59A3C")) }.also { loadingRow.addView(it) } }
        textCol.addView(loadingRow)
        val statusDataTv = TextView(this).apply { text = "Cargando perfil individual, GPU y Rumble..."; textSize = 13f; setTextColor(Color.parseColor("#9AA0AB")) }
        textCol.addView(statusDataTv); bannerBox.addView(textCol); root.addView(bannerBox); setContentView(root)

        bannerBox.animate().translationX(0f).alpha(1f).setDuration(420L).setInterpolator(DecelerateInterpolator()).start()
        dots.forEachIndexed { idx, dotView ->
            ObjectAnimator.ofFloat(dotView, "translationY", 0f, -12f, 0f).apply { duration = 600L; startDelay = (idx * 140).toLong(); repeatCount = ValueAnimator.INFINITE; start() }
        }

        Thread {
            val romFile = PrettaCoreBridge.prepareLocalRom(this, uriStr, tag)
            val s2File = if (slot2Uri.isNotEmpty()) PrettaCoreBridge.prepareLocalRom(this, slot2Uri, "GBA") else null
            val realTag = if (romFile != null) (PrettaStore.detectConsole(romFile.name) ?: tag) else (PrettaStore.detectConsole(title) ?: tag)
            val normTag = when (realTag.uppercase()) { "3DS" -> "3DS"; "GBA" -> "GBA"; "DSI" -> "DSi"; else -> "NDS" }
            val coresDir = File(getExternalFilesDir(null), "cores")
            val coreSo = PrettaCoreBridge.resolveCoreSo(this, normTag)
            val customCore = File(coresDir, "lib${normTag.lowercase()}_libretro_android.so")
            val finalCore = if (customCore.exists()) customCore.absolutePath else coreSo
            PrettaBiosManager.normalizeExistingFiles(this)
            val sysDir = File(getExternalFilesDir(null), "system").apply { mkdirs() }.absolutePath
            val savDir = File(getExternalFilesDir(null), "saves").apply { mkdirs() }.absolutePath

            val perGameShader = PrettaStore.getInt(this, "pg_shader_$gameKey", PrettaStore.getInt(this, "shader_idx", 0))
            val perGameLayout = PrettaStore.getStr(this, "pg_layout_$gameKey", "Left/Right")
            PrettaCoreBridge.nativeSetDualSlotGba(s2File?.absolutePath ?: "")
            PrettaCoreBridge.nativeSetConsoleMode(when (tag.uppercase()) { "3DS" -> "3DS"; "GBA" -> "GBA"; "DSI" -> "DSi"; else -> "DS" })
            if (intent.getBooleanExtra("multiplayer_enabled", false)) {
                PrettaCoreBridge.nativeSetMultiplayerMode(true)
            }
            PrettaCoreBridge.nativeSetScreenLayout(perGameLayout)
            PrettaCoreBridge.nativeSetShaderMode(perGameShader)
            PrettaCoreBridge.nativeSetRunAhead(PrettaStore.getInt(this, "run_ahead_frames", 0))
            PrettaCoreBridge.nativeSetMuted(false) // Force audio stream initialization
            PrettaCoreBridge.nativeSetAudioLatency(20) // Reduce audio buffer jitter
            val dnsIps = arrayOf("95.217.77.181", "178.62.43.212", "104.248.0.110", "149.28.124.181", "")
            val dnsIdx = PrettaStore.getInt(this, "dns_srv", 0).coerceIn(0, dnsIps.lastIndex)
            PrettaCoreBridge.nativeSetNetworkConfig(dnsIps[dnsIdx])
            PrettaCoreBridge.nativeSetMultiplayerOptions(true, true, true) // Enable Anti-Cheat, Reconnect, and Compatibility
            val intentRomUri = intent.getStringExtra("rom_uri") ?: ""
            val rPath = if (intentRomUri.startsWith("BIOS_BOOT")) intentRomUri else (romFile?.absolutePath ?: "")
            val loaded = if (rPath.isNotEmpty()) {
            // Perfil individual por juego (escala 3D, nivel solar, SD) antes de cargar el nucleo
            val gpCfg = getSharedPreferences("pretta_game_cfg", MODE_PRIVATE)
            val gKey = (intent.getStringExtra("rom_uri") ?: intent.getStringExtra("rom_title") ?: "default").hashCode().toString()
            PrettaCoreBridge.nativeSet3dScale(4) // Force HD internal resolution
            PrettaCoreBridge.nativeSetSolarLevel(gpCfg.getInt("${gKey}_solar", 5))
            PrettaCoreBridge.nativeSetSdCardEnabled(gpCfg.getBoolean("${gKey}_sdcard", true))
            PrettaCoreBridge.nativeSetMicBlow(false)
        var ok = try { PrettaCoreBridge.nativeLoadGame(finalCore, rPath, sysDir, savDir) } catch (e: Exception) { false }
            if (!ok) {
                val altCores = listOf("libdesmume_libretro_android.so", "libgpsp_libretro_android.so", "libmgba_libretro_android.so")
                for (coreName in altCores) {
                    val alt = File(applicationInfo.nativeLibraryDir, coreName).absolutePath
                    if (File(alt).exists()) {
                        ok = try { PrettaCoreBridge.nativeLoadGame(alt, rPath, sysDir, savDir) } catch (e: Exception) { false }
                        if (ok) break
                    }
                }
            }
            ok
        } else false

            Handler(Looper.getMainLooper()).postDelayed({
                if (!loaded) {
                    Toast.makeText(this, "Error al cargar ROM (${PrettaCoreBridge.nativeGetLastError()})", Toast.LENGTH_LONG).show()
                    finish()
                } else {
                    val rTag = intent.getStringExtra("rom_tag") ?: tag
                    if (rTag.equals("NDS", true) || rTag.equals("DS", true) || rTag.equals("DSI", true)) {
                        val bMic = android.widget.Button(this).apply {
                            text = "MIC"; textSize = 11f; setTextColor(Color.WHITE)
                            setBackgroundColor(Color.parseColor("#661E88E5"))
                            setOnTouchListener { v, ev ->
                                when (ev.action) {
                                    MotionEvent.ACTION_DOWN -> { PrettaCoreBridge.nativeSetMicBlow(true); v.setBackgroundColor(Color.parseColor("#CCFF5252")); true }
                                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { PrettaCoreBridge.nativeSetMicBlow(false); v.setBackgroundColor(Color.parseColor("#661E88E5")); true }
                                    else -> false
                                }
                            }
                        }
                        val lpMic = FrameLayout.LayoutParams(-2, -2).apply { gravity = Gravity.TOP or Gravity.END; topMargin = 140; marginEnd = 24 }
                        (window.decorView as? ViewGroup)?.addView(bMic, lpMic)
                    }
                    bannerBox.animate().translationX(120f).alpha(0f).setDuration(200L).withEndAction {             val bRew = android.widget.Button(this).apply {
                text = "REW"; textSize = 11f; setTextColor(android.graphics.Color.WHITE)
                setBackgroundColor(android.graphics.Color.parseColor("#6600897B"))
                setOnClickListener {
                    val okRew = PrettaCoreBridge.nativePopRewindSnapshot()
                    android.widget.Toast.makeText(this@GamePlayActivity, if (okRew) "Rebobinado 1 paso" else "Sin historial Rewind", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            val lpRew = android.widget.FrameLayout.LayoutParams(-2, -2).apply {
                gravity = android.view.Gravity.TOP or android.view.Gravity.END
                topMargin = 140
                marginEnd = 170
            }
            (window.decorView as? android.view.ViewGroup)?.addView(bRew, lpRew)
                                        val gpCfg = getSharedPreferences("pretta_game_cfg", MODE_PRIVATE)
            val gKey = (intent.getStringExtra("rom_uri") ?: intent.getStringExtra("rom_title") ?: "default").hashCode().toString()
            val bHub = android.widget.Button(this).apply {
                text = "MENU+"; textSize = 11f; setTextColor(android.graphics.Color.WHITE)
                setBackgroundColor(android.graphics.Color.parseColor("#885E35B1"))
                setOnClickListener {
                    val opts = arrayOf(
                        "Intercambiar Pantallas (Swap)",
                        "Guardar Estado (Ranura 1)",
                        "Cargar Estado (Ranura 1)",
                        "Guardar Estado (Ranura 2)",
                        "Cargar Estado (Ranura 2)",
                        "Activar Truco / Cheat rapido",
                        "Cargar Amiibo / NFC activo",
                        "Rebobinar (Rewind)"
                    )
                    android.app.AlertDialog.Builder(this@GamePlayActivity)
                        .setTitle("PrettaDS Control Rapido")
                        .setItems(opts) { _, which ->
                            when (which) {
                                0 -> {
                                    val curS = gpCfg.getBoolean("${gKey}_swap", false)
                                    gpCfg.edit().putBoolean("${gKey}_swap", !curS).apply()
                                    PrettaCoreBridge.nativeSetScreenLayout(if (!curS) "swap" else gpCfg.getInt("${gKey}_layout", 0).toString())
                                }
                                1 -> PrettaCoreBridge.nativeSaveState("1")
                                2 -> PrettaCoreBridge.nativeLoadState("1")
                                3 -> PrettaCoreBridge.nativeSaveState("2")
                                4 -> PrettaCoreBridge.nativeLoadState("2")
                                5 -> {
                                    val et = android.widget.EditText(this@GamePlayActivity).apply { hint = "Codigo ActionReplay / GameShark" }
                                    android.app.AlertDialog.Builder(this@GamePlayActivity)
                                        .setTitle("Aplicar Truco (Cheat)")
                                        .setView(et)
                                        .setPositiveButton("Activar") { _, _ ->
                                            val code = et.text.toString().trim()
                                            if (code.isNotEmpty()) PrettaCoreBridge.nativeApplyCheat(code)
                                        }.show()
                                }
                                6 -> {
                                    val am = java.io.File(PrettaBiosManager.getSystemDir(this@GamePlayActivity), "Citra/amiibo_active.bin")
                                    if (am.exists()) PrettaCoreBridge.nativeLoadAmiibo(am.absolutePath)
                                }
                                7 -> PrettaCoreBridge.nativePopRewindSnapshot()
                            }
                        }.show()
                }
            }
            val lpHub = android.widget.FrameLayout.LayoutParams(-2, -2).apply {
                gravity = android.view.Gravity.TOP or android.view.Gravity.END
                topMargin = 140
                marginEnd = 310
            }
            (window.decorView as? android.view.ViewGroup)?.addView(bHub, lpHub)
                showGameScreen(title, tag) }.start()
                }
            }, 30L)
        }.start()
    }

    private fun showGameScreen(title: String, tag: String) {
        val frame = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0D0F14")) }
        var layoutStr = PrettaStore.getStr(this, "pg_layout_$gameKey", "Left/Right")
        var shaderMode = PrettaStore.getInt(this, "pg_shader_$gameKey", PrettaStore.getInt(this, "shader_idx", 0))
        var lidClosed = false
        
        var swapScreens = false
        var bezelTheme = when (intent.getStringExtra("host_console_skin")) { "DSi" -> 1; "3DS" -> 2; else -> 0 }
        PrettaCoreBridge.nativeSetBezelTheme(bezelTheme)
        var customTex = PrettaStore.getBool(this, "custom_tex", true)
        PrettaCoreBridge.nativeSetCustomTextures(customTex)
        var solarLevel = 5
        val audioMgr = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(3)
            setRenderer(object : GLSurfaceView.Renderer {
                override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) { PrettaCoreBridge.nativeGlInit(); startEmuLoop() }
                override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { PrettaCoreBridge.nativeGlResize(w, h) }
                override fun onDrawFrame(gl: GL10?) { PrettaCoreBridge.nativeGlDraw() }
            })
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            var gestureStartY = 0f
            setOnTouchListener { v, ev ->
                val edgeZone = v.width * 0.08f
                if (ev.action == MotionEvent.ACTION_DOWN) gestureStartY = ev.y

                if (ev.x > v.width - edgeZone && ev.action == MotionEvent.ACTION_MOVE) {
                    val dy = gestureStartY - ev.y
                    if (kotlin.math.abs(dy) > 35f) {
                        gestureStartY = ev.y
        // [Desactivado] Gesto de volumen lateral eliminado
                    }
                    return@setOnTouchListener true
                }
                val down = (ev.action == MotionEvent.ACTION_DOWN || ev.action == MotionEvent.ACTION_MOVE)
                if (!down) { PrettaCoreBridge.nativeSetTouch(0, 0, false); return@setOnTouchListener true }
                val w = v.width.coerceAtLeast(1).toFloat(); val h = v.height.coerceAtLeast(1).toFloat()
                var rx = ev.x / w; var ry = ev.y / h
                if (tag != "GBA") {
                    if (layoutStr == "Left/Right") {
                        val touchOnRight = !swapScreens
                        if (touchOnRight && rx < 0.5f) return@setOnTouchListener true
                        if (!touchOnRight && rx > 0.5f) return@setOnTouchListener true
                        rx = if (touchOnRight) (rx - 0.5f) * 2f else rx * 2f
                    } else {
                        val touchOnBottom = !swapScreens
                        if (touchOnBottom && ry < 0.5f) return@setOnTouchListener true
                        if (!touchOnBottom && ry > 0.5f) return@setOnTouchListener true
                        ry = if (touchOnBottom) (ry - 0.5f) * 2f else ry * 2f
                    }
                }
                val nx = ((rx * 2f - 1f) * 32767f).toInt().coerceIn(-32767, 32767)
                val ny = ((ry * 2f - 1f) * 32767f).toInt().coerceIn(-32767, 32767)
                PrettaCoreBridge.nativeSetTouch(nx, ny, true); true
            }
        }
        frame.addView(glView)

        touchVisible = PrettaStore.getBool(this, "touch_vis", true)
        val padLayer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            visibility = if (touchVisible) View.VISIBLE else View.GONE
        }
        padLayerRef = padLayer

        fun setPausedState(p: Boolean) {
            paused = p
            PrettaCoreBridge.nativeSetMuted(p || !PrettaStore.getBool(this, "sound_en", true))
        }

        val fpsBadge = TextView(this).apply {
            text = "60 FPS"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#E59A3C"))
            setPadding(18, 8, 18, 8)
            background = PrettaUiKit.glassHudDrawable(16f, "#44E59A3C")
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { rightMargin = 160; topMargin = 18 }
        }

                val swapPill = TextView(this).apply {
            text = " SWAP"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#E59A3C")); setPadding(22, 12, 22, 12)
            background = PrettaUiKit.glassHudDrawable(20f, "#66E59A3C")
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply { leftMargin = 160; topMargin = 14 }
            setOnClickListener {
                swapScreens = !swapScreens
                PrettaCoreBridge.nativeSetSwapScreens(swapScreens)
                Toast.makeText(this@GamePlayActivity, if (swapScreens) "Pantallas intercambiadas" else "Orden normal de pantallas", Toast.LENGTH_SHORT).show()
            }
        }

        val menuPill = TextView(this).apply {
            text = PrettaLocale.t(this@GamePlayActivity, "PAUSE_MENU"); textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(30, 12, 30, 12)
            background = PrettaUiKit.glassHudDrawable(22f, "#77F28BB2")
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = 14 }
            setOnClickListener {
                setPausedState(true)
                val shaders = arrayOf("Nítido HD", "Matriz LCD", "Scanlines CRT", "Bilineal")
                val opts = arrayOf(
                    " Reanudar Partida",
                    PrettaLocale.t(this@GamePlayActivity, "SAVE_STATE"),
                    PrettaLocale.t(this@GamePlayActivity, "LOAD_STATE"),
                    " Rebobinar Últimos Segundos (Rewind)",
                    " Captura de Pantalla HD (Galería)",
                    "Shader GPU (Perfil Juego): ${shaders[shaderMode]}",
                    "Pantalla (Perfil Juego): ${if (layoutStr == "Left/Right") "Lado a Lado" else "Vertical"}",
                    if (editLayoutMode) "Terminar Edición de Botones" else "Mover / Editar Posición de Controles",
                    if (fastForward) "DESACTIVAR AVANCE RAPIDO (1X)" else "ACTIVAR AVANCE RAPIDO (2X)",
                    if (turboAB) "DESACTIVAR TURBO AUTO (A/B)" else "ACTIVAR TURBO AUTO (A/B)",
                    if (lidClosed) "Abrir Tapa (Lid Open)" else "Cerrar Tapa (Lid Close)",
                    "Soplar Micrófono • Solar GBA ($solarLevel/10)",
                    "RTC (Reloj en Tiempo Real Pokémon): ${if (PrettaStore.getBool(this@GamePlayActivity, "pg_rtc_$gameKey", true)) "Activado" else "Desactivado"}",
                    "Filtro Gráfico Pantalla LCD/Sharp GBA",
                    "Velocidad Rápida Fast Forward (1x / 2x / 4x)",
                    if (liveMicActive) "Desactivar Micrófono Real en Vivo" else "Activar Micrófono Real en Vivo (Voz/Soplido)",
                    "Base de Datos de Trucos (.cht / Casillas)",
                    if (customTex) "Texturas Personalizadas HD: Activadas" else "Texturas Personalizadas HD: Desactivadas",
                    "Marco de Consola (Bezel): ${arrayOf("Negro Puro", "Azul DS Lite", "Rosa Pretta")[bezelTheme]}",
                    "3DS: Resolución Interna (1x-4x)",
                    "3DS: Profundidad 3D Estereoscópica",
                    "3DS: Botón Home",
                    "3DS: Cargar Amiibo (.bin)",
                    "Transferencia Wi-Fi Local (Tablet ↔ PC)",
                    "Multijugador LAN / Salas Online / Wi-Fi",
                    "Sincronizar .sav / states a Drive ahora",
                    PrettaLocale.t(this@GamePlayActivity, "EXIT_MENU")
                )
                AlertDialog.Builder(this@GamePlayActivity)
                    .setTitle("JUEGO PAUSADO • $currentRomTitle")
                    .setOnDismissListener { if (running && !editLayoutMode) setPausedState(false) }
                    .setItems(opts) { _, which ->
                        when (which) {
                            0 -> setPausedState(false)
                            1 -> PrettaSaveManager.showSlotsDialog(this@GamePlayActivity, currentRomTitle, true) { setPausedState(false) }
                            2 -> PrettaSaveManager.showSlotsDialog(this@GamePlayActivity, currentRomTitle, false) { setPausedState(false) }
                            3 -> {
                                var steps = 0
                                while (steps < 8 && PrettaCoreBridge.nativeRewindStep()) steps++
                                Toast.makeText(this@GamePlayActivity, if (steps > 0) "Rebobinado ($steps bloques)" else "Sin historial suficiente aún", Toast.LENGTH_SHORT).show()
                                setPausedState(false)
                            }
                            4 -> { PrettaSaveManager.saveScreenshotToGallery(this@GamePlayActivity, currentRomTitle); setPausedState(false) }
                            5 -> {
                                shaderMode = (shaderMode + 1) % 4
                                PrettaStore.setInt(this@GamePlayActivity, "pg_shader_$gameKey", shaderMode)
                                PrettaCoreBridge.nativeSetShaderMode(shaderMode)
                                Toast.makeText(this@GamePlayActivity, "Shader guardado para este juego: ${shaders[shaderMode]}", Toast.LENGTH_SHORT).show()
                                setPausedState(false)
                            }
                            6 -> {
                                val dsLayouts = arrayOf("Left/Right", "Top/Bottom", "Hybrid", "Single", "swap")
                                val dsLayoutNames = arrayOf("Lado a lado", "Vertical (Top/Bottom)", "Híbrido", "Pantalla Principal Única", "Intercambiar Pantallas")
                                AlertDialog.Builder(this@GamePlayActivity)
                                    .setTitle("Distribución de Pantallas (DS / DSi)")
                                    .setItems(dsLayoutNames) { _, whichLayout ->
                                        layoutStr = dsLayouts[whichLayout]
                                        if (layoutStr == "swap") {
                                            swapScreens = !swapScreens
                                            PrettaCoreBridge.nativeSetSwapScreens(swapScreens)
                                            Toast.makeText(this@GamePlayActivity, "Intercambiar Pantallas: $swapScreens", Toast.LENGTH_SHORT).show()
                                        } else {
                                            PrettaStore.setStr(this@GamePlayActivity, "pg_layout_$gameKey", layoutStr)
                                            PrettaCoreBridge.nativeSetScreenLayout(layoutStr)
                                            Toast.makeText(this@GamePlayActivity, "Pantalla: ${dsLayoutNames[whichLayout]}", Toast.LENGTH_SHORT).show()
                                        }
                                        setPausedState(false)
                                    }
                                    .setOnCancelRequest { setPausedState(false) }
                                    .show()
                            }
                            7 -> {
                                editLayoutMode = !editLayoutMode
                                Toast.makeText(this@GamePlayActivity, if (editLayoutMode) "Arrastra los botones; se guardan para este juego" else "Posiciones guardadas en perfil", Toast.LENGTH_LONG).show()
                                setPausedState(false)
                            }
                            8 -> { fastForward = !fastForward; setPausedState(false) }
                            9 -> { turboAB = !turboAB; Toast.makeText(this@GamePlayActivity, if (turboAB) "TURBO AUTO A/B ACTIVO" else "TURBO DESACTIVADO", Toast.LENGTH_SHORT).show(); setPausedState(false) }
                            10 -> {
                                lidClosed = !lidClosed
                                PrettaCoreBridge.nativeSetLidClosed(lidClosed)
                                Toast.makeText(this@GamePlayActivity, if (lidClosed) "Tapa Cerrada (Lid Close)" else "Tapa Abierta (Lid Open)", Toast.LENGTH_SHORT).show()
                                setPausedState(false)
                            }
                            11 -> {
                                val micLayout = LinearLayout(this@GamePlayActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 30, 40, 10) }
                                val infoTv = TextView(this@GamePlayActivity).apply { text = "Ajusta la sensibilidad del micrófono o sopla:"; textSize = 14f; setTextColor(Color.WHITE) }
                                val seekBar = SeekBar(this@GamePlayActivity).apply { max = 32767; progress = 16384; setPadding(0, 30, 0, 30) }
                                micLayout.addView(infoTv); micLayout.addView(seekBar)
                                AlertDialog.Builder(this@GamePlayActivity)
                                    .setTitle("Sensibilidad de Micrófono / Soplar")
                                    .setView(micLayout)
                                    .setPositiveButton("Soplar Breve") { _, _ ->
                                        PrettaCoreBridge.nativeSetMicBlow(true)
                                        Handler(Looper.getMainLooper()).postDelayed({ PrettaCoreBridge.nativeSetMicBlow(false) }, 1200L)
                                        Toast.makeText(this@GamePlayActivity, "¡Soplido enviado!", Toast.LENGTH_SHORT).show()
                                        setPausedState(false)
                                    }
                                    .setNeutralButton("Aplicar Nivel") { _, _ ->
                                        PrettaCoreBridge.nativeSetMicLevel(seekBar.progress)
                                        Toast.makeText(this@GamePlayActivity, "Nivel de mic fijado a ${seekBar.progress}", Toast.LENGTH_SHORT).show()
                                        setPausedState(false)
                                    }
                                    .setOnCancelListener { setPausedState(false) }
                                    .show()
                            }
                            11.let { it + 1 } -> {
                                val rtcEnabled = PrettaStore.getBool(this@GamePlayActivity, "pg_rtc_$gameKey", true).let { !it }
                                PrettaStore.setBool(this@GamePlayActivity, "pg_rtc_$gameKey", rtcEnabled)
                                PrettaCoreBridge.nativeSetGbaRtcEnabled(rtcEnabled)
                                Toast.makeText(this@GamePlayActivity, if (rtcEnabled) "RTC (Reloj Pokémon) Activado" else "RTC Desactivado", Toast.LENGTH_SHORT).show()
                                setPausedState(false)
                            }
                            11.let { it + 2 } -> {
                                val filters = arrayOf("Normal", "Filtro LCD GBA", "Sharp Grid", "Smooth LCD")
                                val curF = PrettaStore.getInt(this@GamePlayActivity, "pg_gba_filter_$gameKey", 0)
                                val nextF = (curF + 1) % filters.size
                                PrettaStore.setInt(this@GamePlayActivity, "pg_gba_filter_$gameKey", nextF)
                                PrettaCoreBridge.nativeSetGbaLcdFilter(nextF)
                                Toast.makeText(this@GamePlayActivity, "Filtro GBA: ${filters[nextF]}", Toast.LENGTH_SHORT).show()
                                setPausedState(false)
                            }
                            11.let { it + 3 } -> {
                                val speeds = intArrayOf(1, 2, 4)
                                val curSIdx = PrettaStore.getInt(this@GamePlayActivity, "pg_gba_spd_idx_$gameKey", 0)
                                val nextSIdx = (curSIdx + 1) % speeds.size
                                PrettaStore.setInt(this@GamePlayActivity, "pg_gba_spd_idx_$gameKey", nextSIdx)
                                val spd = speeds[nextSIdx]
                                fastForward = spd > 1
                                PrettaCoreBridge.nativeSetFastForwardSpeed(spd)
                                Toast.makeText(this@GamePlayActivity, "Velocidad de Avance: ${spd}x", Toast.LENGTH_SHORT).show()
                                setPausedState(false)
                            }
                            11.let { it + 4 } -> {
                                val romsDir = File(getExternalFilesDir(null) ?: filesDir, "roms")
                                val gbaFiles = romsDir.listFiles { f -> f.isFile && f.name.endsWith(".gba", ignoreCase = true) } ?: emptyArray()
                                val choices = mutableListOf("Ninguno (Expulsar Slot-2)")
                                gbaFiles.forEach { choices.add(it.name) }
                                AlertDialog.Builder(this@GamePlayActivity)
                                    .setTitle("Seleccionar Cartucho GBA Slot-2 en Caliente")
                                    .setItems(choices.toTypedArray()) { _, idx ->
                                        if (idx == 0) {
                                            PrettaCoreBridge.nativeSetSlot2Gba("")
                                            Toast.makeText(this@GamePlayActivity, "Slot-2 GBA vacío", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val selectedGba = gbaFiles[idx - 1]
                                            PrettaCoreBridge.nativeSetSlot2Gba(selectedGba.absolutePath)
                                            Toast.makeText(this@GamePlayActivity, "Cartucho GBA insertado: ${selectedGba.name}", Toast.LENGTH_SHORT).show()
                                        }
                                        setPausedState(false)
                                    }
                                    .setOnCancelListener { setPausedState(false) }
                                    .show()
                            }
                            16 -> {
                                liveMicActive = !liveMicActive
                                if (liveMicActive) {
                                    if (androidx.core.content.ContextCompat.checkSelfPermission(this@GamePlayActivity, android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                        androidx.core.app.ActivityCompat.requestPermissions(this@GamePlayActivity, arrayOf(android.Manifest.permission.RECORD_AUDIO), 99)
                                        liveMicActive = false
                                    } else {
                                        Thread {
                                            try {
                                                val rec = android.media.AudioRecord(android.media.MediaRecorder.AudioSource.MIC, 16000, android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT, 2048)
                                                val buf = ShortArray(1024)
                                                rec.startRecording()
                                                while (liveMicActive && running) {
                                                    val n = rec.read(buf, 0, buf.size)
                                                    var peak = 0
                                                    for (i in 0 until n) { val a = kotlin.math.abs(buf[i].toInt()); if (a > peak) peak = a }
                                                    PrettaCoreBridge.nativeSetMicLevel(peak)
                                                }
                                                rec.stop(); rec.release(); PrettaCoreBridge.nativeSetMicBlow(false)
                                            } catch (_: Exception) {}
                                        }.start()
                                        Toast.makeText(this@GamePlayActivity, "Micrófono real activo (habla o sopla)", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                setPausedState(false)
                            }
                            17 -> PrettaProTools.showCheatsDatabaseDialog(this@GamePlayActivity, gameKey) { setPausedState(false) }
                            18 -> { customTex = !customTex; PrettaStore.setBool(this@GamePlayActivity, "custom_tex", customTex); PrettaCoreBridge.nativeSetCustomTextures(customTex); Toast.makeText(this@GamePlayActivity, if (customTex) "Texturas HD activadas" else "Texturas HD desactivadas", Toast.LENGTH_SHORT).show(); setPausedState(false) }
                            19 -> { bezelTheme = (bezelTheme + 1) % 3; PrettaCoreBridge.nativeSetBezelTheme(bezelTheme); setPausedState(false) }
                            20 -> {
                                val scales = arrayOf("1x (Nativo)", "2x (HD)", "3x (HD+)", "4x (UHD)")
                                AlertDialog.Builder(this@GamePlayActivity)
                                    .setTitle("Factor Resolución 3DS")
                                    .setItems(scales) { _, idx ->
                                        val scl = idx + 1
                                        PrettaCoreBridge.nativeSet3dsResolutionScale(scl)
                                        Toast.makeText(this@GamePlayActivity, "Resolución 3DS fijada a ${scl}x", Toast.LENGTH_SHORT).show()
                                        setPausedState(false)
                                    }
                                    .setOnCancelListener { setPausedState(false) }
                                    .show()
                            }
                            21 -> {
                                val depths = arrayOf("Apagado (0%)", "Suave (33%)", "Medio (66%)", "Máximo (100%)")
                                AlertDialog.Builder(this@GamePlayActivity)
                                    .setTitle("Profundidad 3D Estereoscópica")
                                    .setItems(depths) { _, idx ->
                                        PrettaCoreBridge.nativeSet3dsStereoDepth(idx)
                                        Toast.makeText(this@GamePlayActivity, "Profundidad 3D ajustada", Toast.LENGTH_SHORT).show()
                                        setPausedState(false)
                                    }
                                    .setOnCancelListener { setPausedState(false) }
                                    .show()
                            }
                            22 -> {
                                PrettaCoreBridge.nativePress3dsHome()
                                Toast.makeText(this@GamePlayActivity, "Botón Home de 3DS presionado", Toast.LENGTH_SHORT).show()
                                setPausedState(false)
                            }
                            23 -> {
                                val amDir = File(PrettaBiosManager.getSystemDir(this@GamePlayActivity), "Citra/amiibo")
                                amDir.mkdirs()
                                val bins = amDir.listFiles { f -> f.isFile && f.name.endsWith(".bin", ignoreCase = true) } ?: emptyArray()
                                if (bins.isEmpty()) {
                                    Toast.makeText(this@GamePlayActivity, "No hay archivos .bin en ${amDir.absolutePath}", Toast.LENGTH_LONG).show()
                                    setPausedState(false)
                                } else {
                                    val names = bins.map { it.name }.toTypedArray()
                                    AlertDialog.Builder(this@GamePlayActivity)
                                        .setTitle("Seleccionar Amiibo (.bin)")
                                        .setItems(names) { _, i ->
                                            val okAmiibo = PrettaCoreBridge.nativeLoadAmiibo(bins[i].absolutePath)
                                            Toast.makeText(this@GamePlayActivity, if (okAmiibo) "Amiibo cargado: ${names[i]}" else "Error al cargar Amiibo", Toast.LENGTH_SHORT).show()
                                            setPausedState(false)
                                        }
                                        .setOnCancelListener { setPausedState(false) }
                                        .show()
                                }
                            }
                            24 -> { PrettaProTools.startWifiTransferServer(this@GamePlayActivity); setPausedState(false) }
                            25 -> PrettaMultiplayer.showMultiplayerDialog(this@GamePlayActivity, tag, currentRomTitle)
                            26 -> {
                                Thread { try { PrettaCoreBridge.syncSavesToDrive(this@GamePlayActivity) } catch (_: Exception) {} }.start()
                                Toast.makeText(this@GamePlayActivity, "Sincronizando partidas/estados...", Toast.LENGTH_SHORT).show()
                                setPausedState(false)
                            }
                            27 -> exitGameCleanly()
                        }
                    }.show()
            }
        }
        frame.addView(menuPill); frame.addView(swapPill); frame.addView(fpsBadge)

        val btnFill = "#55F28BB2"; val btnStroke = "#E59A3C"
        fun makeDraggable(v: View, idTag: String) {
            val savedX = PrettaStore.getStr(this, "pg_bx_${gameKey}_$idTag", "")
            val savedY = PrettaStore.getStr(this, "pg_by_${gameKey}_$idTag", "")
            if (savedX.isNotEmpty() && savedY.isNotEmpty()) {
                v.post { v.x = savedX.toFloatOrNull() ?: v.x; v.y = savedY.toFloatOrNull() ?: v.y }
            }
            var dX = 0f; var dY = 0f
            v.setOnTouchListener { view, ev ->
                if (!editLayoutMode) return@setOnTouchListener false
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { dX = view.x - ev.rawX; dY = view.y - ev.rawY }
                    MotionEvent.ACTION_MOVE -> { view.x = ev.rawX + dX; view.y = ev.rawY + dY }
                    MotionEvent.ACTION_UP -> {
                        PrettaStore.setStr(this, "pg_bx_${gameKey}_$idTag", view.x.toString())
                        PrettaStore.setStr(this, "pg_by_${gameKey}_$idTag", view.y.toString())
                    }
                }; true
            }
        }

        fun realPadBtn(label: String, retroId: Int, circle: Boolean, size: Int) = TextView(this).apply {
            text = label; textSize = 17f; setPadding(0, 0, 0, 0); includeFontPadding = false; setTypeface(Typeface.MONOSPACE, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = if (circle) GradientDrawable.OVAL else GradientDrawable.RECTANGLE; if (!circle) cornerRadius = 22f; setColor(Color.parseColor(btnFill)); setStroke(3, Color.parseColor(btnStroke)) }
            layoutParams = FrameLayout.LayoutParams(size, size)
            setOnTouchListener { v, ev ->
                if (editLayoutMode) return@setOnTouchListener false
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { v.alpha = 0.55f; PrettaCoreBridge.nativeSetButton(retroId, true) }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.alpha = 1.0f; PrettaCoreBridge.nativeSetButton(retroId, false) }
                }; true
            }
        }

        padLayer.addView(realPadBtn("L", 10, false, 100).apply { layoutParams = FrameLayout.LayoutParams(110, 76, Gravity.TOP or Gravity.START).apply { leftMargin = 28; topMargin = 24 } })
        padLayer.addView(realPadBtn("R", 11, false, 100).apply { layoutParams = FrameLayout.LayoutParams(110, 76, Gravity.TOP or Gravity.END).apply { rightMargin = 28; topMargin = 24 } })
        padLayer.addView(realPadBtn("ZL", 12, false, 80).apply { layoutParams = FrameLayout.LayoutParams(90, 60, Gravity.TOP or Gravity.START).apply { leftMargin = 145; topMargin = 24 } })
        padLayer.addView(realPadBtn("ZR", 13, false, 80).apply { layoutParams = FrameLayout.LayoutParams(90, 60, Gravity.TOP or Gravity.END).apply { rightMargin = 145; topMargin = 24 } })

        val dpadBox = FrameLayout(this).apply { layoutParams = FrameLayout.LayoutParams(270, 270, Gravity.BOTTOM or Gravity.START).apply { leftMargin = 28; bottomMargin = 26 }; makeDraggable(this, "dpad") }
        dpadBox.addView(realPadBtn("\u25B2\uFE0E", 4, false, 84).apply { layoutParams = FrameLayout.LayoutParams(84, 84, Gravity.TOP or Gravity.CENTER_HORIZONTAL) })
        dpadBox.addView(realPadBtn("\u25BC\uFE0E", 5, false, 84).apply { layoutParams = FrameLayout.LayoutParams(84, 84, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) })
        dpadBox.addView(realPadBtn("◀", 6, false, 84).apply { layoutParams = FrameLayout.LayoutParams(84, 84, Gravity.CENTER_VERTICAL or Gravity.START) })
        dpadBox.addView(realPadBtn("\u25B6\uFE0E", 7, false, 84).apply { layoutParams = FrameLayout.LayoutParams(84, 84, Gravity.CENTER_VERTICAL or Gravity.END) })
        padLayer.addView(dpadBox)

        val abxyBox = FrameLayout(this).apply { layoutParams = FrameLayout.LayoutParams(280, 280, Gravity.BOTTOM or Gravity.END).apply { rightMargin = 28; bottomMargin = 26 }; makeDraggable(this, "abxy") }
        abxyBox.addView(realPadBtn("X", 9, true, 90).apply { layoutParams = FrameLayout.LayoutParams(90, 90, Gravity.TOP or Gravity.CENTER_HORIZONTAL) })
        abxyBox.addView(realPadBtn("B", 0, true, 90).apply { layoutParams = FrameLayout.LayoutParams(90, 90, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) })
        abxyBox.addView(realPadBtn("Y", 1, true, 90).apply { layoutParams = FrameLayout.LayoutParams(90, 90, Gravity.CENTER_VERTICAL or Gravity.START) })
        abxyBox.addView(realPadBtn("A", 8, true, 90).apply { layoutParams = FrameLayout.LayoutParams(90, 90, Gravity.CENTER_VERTICAL or Gravity.END) })
        padLayer.addView(abxyBox)

        val midBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = 20 }; makeDraggable(this, "mid") }
        midBtns.addView(realPadBtn("SELECT", 2, false, 110).apply { layoutParams = LinearLayout.LayoutParams(124, 54).apply { marginEnd = 14 } })
        midBtns.addView(realPadBtn("START", 3, false, 110).apply { layoutParams = LinearLayout.LayoutParams(124, 54) })
        padLayer.addView(midBtns)

        frame.addView(padLayer); setContentView(frame)
        PrettaProTools.showAchievementPopup(this, "Sesión Iniciada: $title", 5)
    }

    private fun startEmuLoop() {
        if (running) return
        running = true
        if (sessionStartMs == 0L) sessionStartMs = System.currentTimeMillis()
        
        // Run performance diagnostic
        Thread {
            val log = File(filesDir, "perf_test.log")
            log.appendText("DIAGNOSTIC START: ${System.currentTimeMillis()}\n")
            val coreOk = PrettaCoreBridge.nativeGetAudioFill() >= 0
            log.appendText("CORE_STATUS: ${if (coreOk) "STABLE" else "UNSTABLE"}\n")
        }.start()

        var fpsFrames = 0; var fpsLastMs = System.currentTimeMillis()
        val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        val rumbleOn = PrettaStore.getBool(this, "rumble_en", true)
        val batterySaver = PrettaStore.getBool(this, "battery_saver", false)
        val targetFrameMs = 16L // Force 60 FPS target

        emuThread = Thread {
            try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO) } catch (_: Exception) {}
            while (running) {
                if (paused) { try { Thread.sleep(40L) } catch (_: Exception) {}; continue }
                val t0 = System.nanoTime()
                PrettaCoreBridge.nativeStepFrame()
                if (fastForward) PrettaCoreBridge.nativeStepFrame()
                if (turboAB) { val on = (fpsFrames % 4) < 2; PrettaCoreBridge.nativeSetButton(8, on); PrettaCoreBridge.nativeSetButton(0, on) }

                if (rumbleOn && vib != null) {
                    val rStr = PrettaCoreBridge.nativeConsumeRumble()
                    if (rStr > 2000) {
                        try {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) vib.vibrate(VibrationEffect.createOneShot(45L, (rStr / 257).coerceIn(40, 255)))
                            else @Suppress("DEPRECATION") vib.vibrate(45L)
                        } catch (_: Exception) {}
                    }
                }

                fpsFrames++
                val now = System.currentTimeMillis()
                if (now - fpsLastMs >= 1000L) {
                    val f = fpsFrames; fpsFrames = 0; fpsLastMs = now
                    runOnUiThread {
                        val rootV = window.decorView.findViewById<ViewGroup>(android.R.id.content)
                        (rootV.getChildAt(0) as? FrameLayout)?.let { fl ->
                            for (i in 0 until fl.childCount) (fl.getChildAt(i) as? TextView)?.let { if (it.text.contains("FPS")) it.text = "$f FPS" }
                        }
                    }
                }
                val fill = PrettaCoreBridge.nativeGetAudioFill()
                val audioAdj = when { fill < 3000 -> -2L; fill > 9000 -> 3L; else -> 0L }
                val frameTime = (System.nanoTime() - t0) / 1_000_000L
                val sleepMs = (targetFrameMs + audioAdj) - frameTime
                
                // Performance monitoring
                if (frameTime > 32L) {
                    android.util.Log.w("PrettaPerf", "Frame drop detected: ${frameTime}ms")
                }

                if (sleepMs > 0L) { try { Thread.sleep(sleepMs) } catch (_: Exception) {} }
            }
        }.apply { start() }
    }

    private fun exitGameCleanly() {
        running = false; liveMicActive = false
        if (sessionStartMs > 0L) {
            val addedMins = ((System.currentTimeMillis() - sessionStartMs) / 60000L).toInt().coerceAtLeast(1)
            val prev = PrettaStore.getInt(this, "playtime_$romFileName", 0)
            PrettaStore.setInt(this, "playtime_$romFileName", prev + addedMins)
        }
        try { PrettaSaveManager.saveSlot(this, currentRomTitle, 5) } catch (_: Exception) {}
        try { emuThread?.join(1500L) } catch (_: Exception) {}
        PrettaCoreBridge.nativeUnload()
        Thread { try { PrettaCoreBridge.syncSavesToDrive(this) } catch (_: Exception) {} }.start()
        finish()
    }

    override fun onPause() { super.onPause(); paused = true; PrettaCoreBridge.nativeSetMuted(true) }
    override fun onResume() { super.onResume(); paused = false; PrettaCoreBridge.nativeSetMuted(!PrettaStore.getBool(this, "sound_en", true)) }
    override fun onDestroy() {
        running = false; liveMicActive = false
        try { emuThread?.join(1500L) } catch (_: Exception) {}
        PrettaCoreBridge.nativeUnload(); super.onDestroy()
    }

    private fun open3dsNetUi() {
        val opts = arrayOf(
            "Host Universal (Público/Privado)",
            "Multijugador (LAN / Online / Local)",
            "Descargar DLCs / Extras (Protocolo Comunidad)",
            "Configurar Servidor Proxy / Custom API"
        )
        AlertDialog.Builder(this).setTitle("Servicios de Red y Comunidad").setItems(opts) { _, which ->
            when (which) {
                0 -> {
                    val port = 24872
                    AlertDialog.Builder(this).setTitle("Host Universal").setMessage("¿Iniciar servidor universal en puerto $port?")
                        .setPositiveButton("INICIAR") { _, _ ->
                            Thread {
                                PrettaCoreBridge.nativeSetMultiplayerOptions(true, true, true)
                                val status = PrettaCoreBridge.nativeStartUniversalHost(port)
                                runOnUiThread { Toast.makeText(this, "Host: $status", Toast.LENGTH_LONG).show() }
                            }.start()
                        }.show()
                }
                1 -> {
                    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(36, 20, 36, 10) }
                    val hIn = EditText(this).apply { hint = "IP / Host"; setText("127.0.0.1") }
                    val pIn = EditText(this).apply { hint = "Puerto"; setText("24872"); inputType = android.text.InputType.TYPE_CLASS_NUMBER }
                    val rIn = EditText(this).apply { hint = "Sala"; setText("PUBLIC_ROOM") }
                    box.addView(hIn); box.addView(pIn); box.addView(rIn)
                    AlertDialog.Builder(this).setTitle("Multijugador").setView(box)
                        .setPositiveButton("Host") { _, _ -> Thread { PrettaCoreBridge.nativeHost3dsRoom(pIn.text.toString().toIntOrNull() ?: 24872, rIn.text.toString()) }.start() }
                        .setNeutralButton("Unirse") { _, _ -> Thread { PrettaCoreBridge.nativeJoin3dsRoom(hIn.text.toString(), pIn.text.toString().toIntOrNull() ?: 24872, "Player", rIn.text.toString()) }.start() }
                        .show()
                }
                1 -> {
                    AlertDialog.Builder(this).setTitle("Descargas Comunidad").setMessage("¿Conectar al servidor de DLCs y parches?")
                        .setPositiveButton("Conectar") { _, _ -> PrettaCatalogClient.openCatalogBrowser(this) }
                        .show()
                }
                2 -> {
                    val input = EditText(this).apply { hint = "URL API / Proxy"; setText(PrettaStore.getStr(this, "custom_api", "https://api.prettads.com")) }
                    AlertDialog.Builder(this).setTitle("API Personalizada").setView(input)
                        .setPositiveButton("Guardar") { _, _ -> PrettaStore.setStr(this, "custom_api", input.text.toString()) }
                        .show()
                }
            }
        }.show()
    }


    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (PrettaInputManager.handleKeyEvent(this, event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(event: android.view.MotionEvent): Boolean {
        if (PrettaInputManager.handleGenericMotion(event)) return true
        return super.onGenericMotionEvent(event)
    }
}
