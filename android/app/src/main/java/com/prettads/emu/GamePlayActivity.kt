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
    private var skipUnloadOnDestroy = false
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
        super.onCreate(savedInstanceState); window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val bootLog = File(filesDir, "last_boot.log")
        bootLog.writeText("START title=${intent.getStringExtra("rom_title")} tag=${intent.getStringExtra("rom_tag")} uri=${intent.getStringExtra("rom_uri")}\n")
        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            bootLog.appendText("CRASH: ${e.stackTraceToString()}\n")
        }
        window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        val title = intent.getStringExtra("rom_title") ?: "PrettaDS Game"
        val tag = intent.getStringExtra("rom_tag") ?: "NDS"
        val uriStr = intent.getStringExtra("rom_uri") ?: ""
        val slot2Uri = intent.getStringExtra("slot2_uri") ?: intent.getStringExtra("slot2_rom_uri") ?: intent.getStringExtra("slot2_gba") ?: ""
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
            val s2File = if (slot2Uri.isNotEmpty()) { val directF = java.io.File(slot2Uri.removePrefix("file://")); if (directF.exists()) directF else PrettaCoreBridge.prepareLocalRom(this, slot2Uri, "GBA") } else null
            val realTag = if (romFile != null) (PrettaStore.detectConsole(romFile.name) ?: tag) else (PrettaStore.detectConsole(title) ?: tag)
            val isDsiExclusive = (romFile?.name?.endsWith(".dsi", ignoreCase = true) == true) ||
                uriStr.lowercase().endsWith(".dsi") ||
                (romFile != null && romFile.length() > 0x20L && runCatching {
                    java.io.RandomAccessFile(romFile, "r").use { raf -> raf.seek(0x12L); raf.readByte().toInt() == 0x03 }
                }.getOrDefault(false))
            val normTag = when (realTag.uppercase()) {
                "3DS" -> "3DS"
                "GBA" -> "GBA"
                "DSI" -> if (isDsiExclusive || uriStr == "BIOS_BOOT_DSI") "DSi" else "DS"
                else -> "NDS"
            }
            val coresDir = File(getExternalFilesDir(null), "cores")
            val coreSo = PrettaCoreBridge.resolveCoreSo(this, normTag)
            val customCore = File(coresDir, "lib${normTag.lowercase()}_libretro_android.so")
            val finalCore = if (customCore.exists()) customCore.absolutePath else coreSo
            PrettaBiosManager.normalizeExistingFiles(this)
            val sysDir = File(getExternalFilesDir(null), "system").apply { mkdirs() }.absolutePath
            val savDir = File(getExternalFilesDir(null), "saves").apply { mkdirs() }.absolutePath

            val perGameShader = PrettaStore.getInt(this, "pg_shader_$gameKey", PrettaStore.getInt(this, "shader_idx", 0))
            val perGameLayout = PrettaStore.getStr(this, "pg_layout_$gameKey", "Left/Right")
//             PrettaCoreBridge.nativeSetDualSlotGba(s2File?.absolutePath ?: "")
            val isNdsExt = (romFile?.name?.endsWith(".nds", ignoreCase = true) == true) || (uriStr.endsWith(".nds", ignoreCase = true)) || (tag.uppercase() == "NDS")
            PrettaCoreBridge.nativeSetConsoleMode(when { isNdsExt -> "DS"; tag.uppercase() == "3DS" -> "3DS"; tag.uppercase() == "GBA" -> "GBA"; tag.uppercase() == "DSI" -> "DSi"; else -> "DS" })
            if (intent.getBooleanExtra("multiplayer_enabled", false)) {
                PrettaCoreBridge.nativeSetMultiplayerMode(1)
            }
            PrettaCoreBridge.nativeSetScreenLayout(perGameLayout)
            PrettaCoreBridge.nativeSetShaderMode(perGameShader)
            PrettaCoreBridge.nativeSetRunAhead(PrettaStore.getInt(this, "run_ahead_frames", 0))
            PrettaCoreBridge.nativeSetMuted(false) // Force audio stream initialization
            PrettaCoreBridge.nativeSetAudioLatency(20) // Reduce audio buffer jitter
            val dnsIps = arrayOf("95.217.77.181", "178.62.43.212", "104.248.0.110", "149.28.124.181", "")
            val dnsIdx = PrettaStore.getInt(this, "dns_srv", 0).coerceIn(0, dnsIps.lastIndex)
            PrettaCoreBridge.nativeSetNetworkConfig(dnsIps[dnsIdx])
            PrettaCoreBridge.nativeSetMultiplayerOptions(true, 0)
            val uriStr = intent.getStringExtra("rom_uri") ?: ""
            val rawRPath = if (uriStr.startsWith("BIOS_BOOT")) uriStr else (romFile?.absolutePath ?: "")
                val rPath = if (rawRPath.endsWith(".cia", ignoreCase = true)) {
                    PrettaBiosManager.extractCiaToTempCxi(this, java.io.File(rawRPath))?.absolutePath ?: rawRPath
                } else rawRPath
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
                val dialogView = LinearLayout(this@GamePlayActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(30, 24, 30, 10)
                    background = GradientDrawable().apply {
                        cornerRadius = 24f
                        setColor(Color.parseColor("#141824"))
                    }
                }

                val titleTv = TextView(this@GamePlayActivity).apply {
                    text = "MENÚ RÁPIDO • $currentRomTitle"
                    textSize = 15f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#E59A3C"))
                    setPadding(0, 0, 0, 16)
                }
                dialogView.addView(titleTv)

                // Slots de guardado rápido con miniaturas en horizontal
                val slotsLabel = TextView(this@GamePlayActivity).apply {
                    text = "Slots de Estado (5 Ranuras):"
                    textSize = 12f
                    setTextColor(Color.parseColor("#9AA0AB"))
                    setPadding(0, 0, 0, 8)
                }
                dialogView.addView(slotsLabel)

                val slotsScroll = HorizontalScrollView(this@GamePlayActivity).apply {
                    isHorizontalScrollBarEnabled = false
                }
                val slotsRow = LinearLayout(this@GamePlayActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                }

                for (slotId in 1..5) {
                    val slotCard = LinearLayout(this@GamePlayActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(14, 12, 14, 12)
                        background = GradientDrawable().apply {
                            cornerRadius = 16f
                            setColor(Color.parseColor("#1F2430"))
                            setStroke(2, Color.parseColor("#E59A3C"))
                        }
                        layoutParams = LinearLayout.LayoutParams(120, 150).apply { rightMargin = 12 }
                    }

                    val slotThumb = ImageView(this@GamePlayActivity).apply {
                        val thumbFile = File(filesDir, "sav_${currentRomTitle.hashCode()}_slot_$slotId.png")
                        if (thumbFile.exists()) {
                            setImageBitmap(android.graphics.BitmapFactory.decodeFile(thumbFile.absolutePath))
                        } else {
                            setBackgroundColor(Color.parseColor("#0D0F14"))
                        }
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        layoutParams = LinearLayout.LayoutParams(90, 70)
                    }
                    slotCard.addView(slotThumb)

                    val slotTitle = TextView(this@GamePlayActivity).apply {
                        text = "Slot $slotId"
                        textSize = 11f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER
                        setPadding(0, 4, 0, 2)
                    }
                    slotCard.addView(slotTitle)

                    val btnActionRow = LinearLayout(this@GamePlayActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER
                    }
                    val bSave = TextView(this@GamePlayActivity).apply {
                        text = "S"
                        textSize = 9f
                        setTextColor(Color.WHITE)
                        setPadding(8, 2, 8, 2)
                        background = GradientDrawable().apply { cornerRadius = 8f; setColor(Color.parseColor("#2D9BEB")) }
                        setOnClickListener {
                            PrettaCoreBridge.nativeSaveState(slotId.toString())
                            Toast.makeText(this@GamePlayActivity, "Guardado en Slot $slotId", Toast.LENGTH_SHORT).show()
                        }
                    }
                    val bLoad = TextView(this@GamePlayActivity).apply {
                        text = "L"
                        textSize = 9f
                        setTextColor(Color.WHITE)
                        setPadding(8, 2, 8, 2)
                        background = GradientDrawable().apply { cornerRadius = 8f; setColor(Color.parseColor("#F27328")) }
                        setOnClickListener {
                            PrettaCoreBridge.nativeLoadState(slotId.toString())
                            Toast.makeText(this@GamePlayActivity, "Cargado de Slot $slotId", Toast.LENGTH_SHORT).show()
                        }
                    }
                    btnActionRow.addView(bSave, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = 4 })
                    btnActionRow.addView(bLoad, LinearLayout.LayoutParams(-2, -2))
                    slotCard.addView(btnActionRow)

                    slotsRow.addView(slotCard)
                }
                slotsScroll.addView(slotsRow)
                dialogView.addView(slotsScroll)

                // Botones de control rápido extra (Rewind, Cheats, Editor Táctil)
                val toolsGrid = LinearLayout(this@GamePlayActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, 16, 0, 16)
                }

                val btnRewind = TextView(this@GamePlayActivity).apply {
                    text = "REWIND"
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    setPadding(16, 10, 16, 10)
                    background = GradientDrawable().apply { cornerRadius = 14f; setColor(Color.parseColor("#00897B")) }
                    setOnClickListener {
                        var steps = 0
                        while (steps < 8 && PrettaCoreBridge.nativeRewindStep()) steps++
                        Toast.makeText(this@GamePlayActivity, if (steps > 0) "Rebobinado ($steps pasos)" else "Sin historial", Toast.LENGTH_SHORT).show()
                    }
                }
                toolsGrid.addView(btnRewind, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 })

                val btnCheats = TextView(this@GamePlayActivity).apply {
                    text = "TRUCOS"
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    setPadding(16, 10, 16, 10)
                    background = GradientDrawable().apply { cornerRadius = 14f; setColor(Color.parseColor("#7B1FA2")) }
                    setOnClickListener {
                        PrettaProTools.showCheatsDatabaseDialog(this@GamePlayActivity, gameKey) { setPausedState(false) }
                    }
                }
                toolsGrid.addView(btnCheats, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 })

                val btnEditLayout = TextView(this@GamePlayActivity).apply {
                    text = if (editLayoutMode) "GUARDAR" else "MOVER"
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    setPadding(16, 10, 16, 10)
                    background = GradientDrawable().apply { cornerRadius = 14f; setColor(Color.parseColor("#E59A3C")) }
                    setOnClickListener {
                        editLayoutMode = !editLayoutMode
                        Toast.makeText(this@GamePlayActivity, if (editLayoutMode) "Modo Edición: Arrastra cualquier botón táctil" else "Posiciones táctiles guardadas", Toast.LENGTH_LONG).show()
                    }
                }
                toolsGrid.addView(btnEditLayout, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

                dialogView.addView(toolsGrid)

                val standardOptions = arrayOf(
                    PrettaLocale.t(this@GamePlayActivity, "SAVE_STATE") + " (Ranura General)",
                    PrettaLocale.t(this@GamePlayActivity, "LOAD_STATE") + " (Ranura General)",
                    "Captura de Pantalla HD (Galería)",
                    "Shader GPU: ${arrayOf("Nítido HD", "Matriz LCD", "Scanlines CRT", "Bilineal")[shaderMode]}",
                    "Distribución de Pantallas (DS / DSi)",
                    if (fastForward) "Desactivar Avance Rápido (1x)" else "Activar Avance Rápido (2x)",
                    if (turboAB) "Desactivar Turbo A/B" else "Activar Turbo Automático A/B",
                    if (lidClosed) "Abrir Tapa (Lid Open)" else "Cerrar Tapa (Lid Close)",
                    "Soplar Micrófono / Nivel y Sensibilidad",
                    "RTC (Reloj en Tiempo Real Pokémon)",
                    "Filtro Gráfico y Velocidad GBA",
                    "Base de Datos de Trucos (.cht)",
                    "Texturas Personalizadas HD",
                    "Marco de Consola (Bezel)",
                    "Opciones Avanzadas 3DS (Resolución / 3D / Amiibo)",
                    "Multijugador LAN / Servidor Wi-Fi Local",
                    "Sincronizar .sav y States a Drive",
                    "Arrancar Cartucho GBA (Slot-2)",
                    "GBA Pro (Link Cable LAN / JoyBus / Sensores)",
                    PrettaLocale.t(this@GamePlayActivity, "EXIT_MENU")
                )

                val listView = ListView(this@GamePlayActivity).apply {
                    adapter = ArrayAdapter(this@GamePlayActivity, android.R.layout.simple_list_item_1, standardOptions)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 450)
                }

                dialogView.addView(listView)

                val dialog = AlertDialog.Builder(this@GamePlayActivity)
                    .setView(dialogView)
                    .setOnDismissListener { if (running && !editLayoutMode) setPausedState(false) }
                    .create()

                listView.setOnItemClickListener { _, _, which, _ ->
                    dialog.dismiss()
                    when (which) {
                        0 -> PrettaSaveManager.showSlotsDialog(this@GamePlayActivity, currentRomTitle, true) { setPausedState(false) }
                        1 -> PrettaSaveManager.showSlotsDialog(this@GamePlayActivity, currentRomTitle, false) { setPausedState(false) }
                        2 -> { PrettaSaveManager.saveScreenshotToGallery(this@GamePlayActivity, currentRomTitle); setPausedState(false) }
                        3 -> {
                            shaderMode = (shaderMode + 1) % 4
                            PrettaStore.setInt(this@GamePlayActivity, "pg_shader_$gameKey", shaderMode)
                            PrettaCoreBridge.nativeSetShaderMode(shaderMode)
                            Toast.makeText(this@GamePlayActivity, "Shader actualizado", Toast.LENGTH_SHORT).show()
                            setPausedState(false)
                        }
                        4 -> {
                            val dsLayouts = arrayOf("Left/Right", "Top/Bottom", "Hybrid", "Single", "swap")
                            val dsLayoutNames = arrayOf("Lado a lado", "Vertical (Top/Bottom)", "Híbrido", "Pantalla Única", "Intercambiar Pantallas")
                            AlertDialog.Builder(this@GamePlayActivity)
                                .setTitle("Distribución de Pantallas")
                                .setItems(dsLayoutNames) { _, whichLayout ->
                                    layoutStr = dsLayouts[whichLayout]
                                    if (layoutStr == "swap") {
                                        swapScreens = !swapScreens
                                        PrettaCoreBridge.nativeSetSwapScreens(swapScreens)
                                    } else {
                                        PrettaStore.setStr(this@GamePlayActivity, "pg_layout_$gameKey", layoutStr)
                                        PrettaCoreBridge.nativeSetScreenLayout(layoutStr)
                                    }
                                    setPausedState(false)
                                }.show()
                        }
                        5 -> { fastForward = !fastForward; setPausedState(false) }
                        6 -> { turboAB = !turboAB; setPausedState(false) }
                        7 -> { lidClosed = !lidClosed; PrettaCoreBridge.nativeSetLidClosed(lidClosed); setPausedState(false) }
                        8 -> {
                            PrettaCoreBridge.nativeSetMicBlow(true)
                            Handler(Looper.getMainLooper()).postDelayed({ PrettaCoreBridge.nativeSetMicBlow(false) }, 1000L)
                            Toast.makeText(this@GamePlayActivity, "Soplido de micrófono enviado", Toast.LENGTH_SHORT).show()
                            setPausedState(false)
                        }
                        9 -> {
                            val rtc = !PrettaStore.getBool(this@GamePlayActivity, "pg_rtc_$gameKey", true)
                            PrettaStore.setBool(this@GamePlayActivity, "pg_rtc_$gameKey", rtc)
                            PrettaCoreBridge.nativeSetGbaRtcEnabled(rtc)
                            Toast.makeText(this@GamePlayActivity, "RTC Pokémon: $rtc", Toast.LENGTH_SHORT).show()
                            setPausedState(false)
                        }
                        10 -> { PrettaProTools.showCheatsDatabaseDialog(this@GamePlayActivity, gameKey) { setPausedState(false) } }
                        11 -> { PrettaProTools.showCheatsDatabaseDialog(this@GamePlayActivity, gameKey) { setPausedState(false) } }
                        12 -> { customTex = !customTex; PrettaStore.setBool(this@GamePlayActivity, "custom_tex", customTex); PrettaCoreBridge.nativeSetCustomTextures(customTex); setPausedState(false) }
                        13 -> { bezelTheme = (bezelTheme + 1) % 3; PrettaCoreBridge.nativeSetBezelTheme(bezelTheme); setPausedState(false) }
                        14 -> { PrettaCoreBridge.nativePress3dsHome(); setPausedState(false) }
                        15 -> { PrettaMultiplayer.showMultiplayerDialog(this@GamePlayActivity, tag, currentRomTitle) }
                        16 -> {
                            setPausedState(false)
                            val savedS2 = getSharedPreferences("prettads_prefs", android.content.Context.MODE_PRIVATE).getString("slot2_${gameKey}", "") ?: ""
                            val s2 = (intent.getStringExtra("slot2_uri") ?: intent.getStringExtra("slot2_gba") ?: savedS2).trim()
                            fun launchGbaCart(uriOrPath: String) {
                                skipUnloadOnDestroy = true
                                PrettaCoreBridge.nativeUnload()
                                startActivity(android.content.Intent(this@GamePlayActivity, GamePlayActivity::class.java).apply {
                                    putExtra("rom_title", java.io.File(uriOrPath).name)
                                    putExtra("rom_tag", "GBA")
                                    putExtra("rom_uri", uriOrPath)
                                })
                                overridePendingTransition(0, 0)
                                finish()
                            }
                            if (s2.isNotEmpty()) {
                                launchGbaCart(s2)
                            } else {
                                val gbaFiles = mutableListOf<java.io.File>()
                                listOf(
                                    java.io.File(getExternalFilesDir(null), "roms"),
                                    java.io.File("/storage/emulated/0/GBA Games"),
                                    java.io.File("/storage/emulated/0/Download")
                                ).forEach { dir ->
                                    dir.listFiles()?.filter { it.isFile && it.name.lowercase().endsWith(".gba") }?.let { gbaFiles.addAll(it) }
                                }
                                if (gbaFiles.isNotEmpty()) {
                                    val names = gbaFiles.map { it.name }.toTypedArray()
                                    AlertDialog.Builder(this@GamePlayActivity)
                                        .setTitle("Insertar Cartucho GBA en Slot-2")
                                        .setItems(names) { _, idx ->
                                            val chosen = gbaFiles[idx].absolutePath
                                            getSharedPreferences("prettads_prefs", android.content.Context.MODE_PRIVATE).edit().putString("slot2_${gameKey}", chosen).apply()
                                            launchGbaCart(chosen)
                                        }
                                        .setNegativeButton("Cancelar", null).show()
                                } else {
                                    Toast.makeText(this@GamePlayActivity, "Vincula primero un .gba en Ajustes del juego", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        17 -> {
                            val opts = arrayOf(
                                "Activar Link Cable / Wireless Adapter GBA (Host LAN)",
                                "Activar Puente GBA-to-GameCube JoyBus (Dolphin :6490)",
                                "Calibrar Giroscopio + Acelerometro + Vibracion Rumble",
                                "Subir Sensor Solar Boktai (+2)",
                                "Camara GBA (Tomar Foto Retro Game Boy Camera)",
                                "Reproductor Play-Yan GBA (Musica MP3 / WAV / OGG)",
                                "Reproductor GBA Video (Ver Video MP4 en Marco GBA)"
                            )
                            AlertDialog.Builder(this@GamePlayActivity)
                                .setTitle("GBA Pro (GBA Directo y Slot-2)")
                                .setItems(opts) { _, which ->
                                    when (which) {
                                        0 -> {
                                            val st = PrettaCoreBridge.nativeStartGbaProLink("", 6490)
                                            PrettaMultiplayer.showMultiplayerDialog(this@GamePlayActivity, "GBA", currentRomTitle)
                                            Toast.makeText(this@GamePlayActivity, st, Toast.LENGTH_LONG).show()
                                        }
                                        1 -> {
                                            val st = PrettaCoreBridge.nativeStartGbaProLink("127.0.0.1", 6490)
                                            Toast.makeText(this@GamePlayActivity, st, Toast.LENGTH_LONG).show()
                                        }
                                        2 -> {
                                            val sm = getSystemService(android.content.Context.SENSOR_SERVICE) as? android.hardware.SensorManager
                                            val acc = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
                                            val gyr = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_GYROSCOPE)
                                            val listener = object : android.hardware.SensorEventListener {
                                                var ax = 0f; var ay = 0f; var az = 9.81f; var gz = 0f
                                                override fun onSensorChanged(e: android.hardware.SensorEvent) {
                                                    if (e.sensor.type == android.hardware.Sensor.TYPE_ACCELEROMETER) { ax = e.values[0]; ay = e.values[1]; az = e.values[2] }
                                                    if (e.sensor.type == android.hardware.Sensor.TYPE_GYROSCOPE) { gz = e.values[2] }
                                                    PrettaCoreBridge.nativeSetGbaSensors(ax, ay, az, gz)
                                                }
                                                override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
                                            }
                                            if (acc != null) sm.registerListener(listener, acc, android.hardware.SensorManager.SENSOR_DELAY_GAME)
                                            if (gyr != null) sm.registerListener(listener, gyr, android.hardware.SensorManager.SENSOR_DELAY_GAME)
                                            Toast.makeText(this@GamePlayActivity, "Giroscopio, Acelerometro y Rumble GBA activos", Toast.LENGTH_SHORT).show()
                                        }
                                        3 -> {
                                            val cur = PrettaStore.getInt(this@GamePlayActivity, "${gameKey}_solar", 5)
                                            val nxt = (cur + 2) % 11
                                            PrettaStore.setInt(this@GamePlayActivity, "${gameKey}_solar", nxt)
                                            PrettaCoreBridge.nativeSetSolarLevel(nxt)
                                            Toast.makeText(this@GamePlayActivity, "Sensor Solar Boktai: $nxt / 10", Toast.LENGTH_SHORT).show()
                                        }
                                        4 -> {
                                            try {
                                                val camIntent = android.content.Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
                                                startActivity(camIntent)
                                                Toast.makeText(this@GamePlayActivity, "Camara GBA abierta (Modo Game Boy Camera)", Toast.LENGTH_SHORT).show()
                                            } catch (_: Exception) {
                                                Toast.makeText(this@GamePlayActivity, "No se pudo abrir la camara del dispositivo", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        5 -> {
                                            val dlg = android.widget.LinearLayout(this@GamePlayActivity).apply {
                                                orientation = android.widget.LinearLayout.VERTICAL; setPadding(40, 28, 40, 20)
                                            }
                                            val lbl = android.widget.TextView(this@GamePlayActivity).apply {
                                                text = "Play-Yan GBA Audio Player\nPega la ruta de un archivo .mp3 / .wav / .ogg o elige uno de /sdcard/Music:"; textSize = 14f
                                            }
                                            val input = android.widget.EditText(this@GamePlayActivity).apply {
                                                hint = "/sdcard/Music/cancion.mp3"
                                                val firstSong = java.io.File("/sdcard/Music").listFiles()?.firstOrNull { it.isFile }?.absolutePath
                                                    ?: java.io.File("/sdcard/Download").listFiles()?.firstOrNull { it.name.lowercase().endsWith(".mp3") || it.name.lowercase().endsWith(".wav") }?.absolutePath ?: ""
                                                setText(firstSong)
                                            }
                                            dlg.addView(lbl); dlg.addView(input)
                                            AlertDialog.Builder(this@GamePlayActivity)
                                                .setTitle("Play-Yan GBA (Musica)")
                                                .setView(dlg)
                                                .setPositiveButton("Reproducir") { _, _ ->
                                                    val path = input.text.toString().trim()
                                                    val f = java.io.File(path)
                                                    if (f.exists()) {
                                                        try {
                                                            val mp = android.media.MediaPlayer().apply { setDataSource(f.absolutePath); prepare(); start() }
                                                            Toast.makeText(this@GamePlayActivity, "Play-Yan GBA reproduciendo: ${f.name}", Toast.LENGTH_LONG).show()
                                                        } catch (e: Exception) {
                                                            Toast.makeText(this@GamePlayActivity, "Error de audio: ${e.message}", Toast.LENGTH_SHORT).show()
                                                        }
                                                    } else {
                                                        Toast.makeText(this@GamePlayActivity, "Archivo de audio no encontrado", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                                .setNegativeButton("Cerrar", null).show()
                                        }
                                        6 -> {
                                            val dlg = android.widget.LinearLayout(this@GamePlayActivity).apply {
                                                orientation = android.widget.LinearLayout.VERTICAL; setPadding(32, 24, 32, 20)
                                            }
                                            val input = android.widget.EditText(this@GamePlayActivity).apply {
                                                hint = "/sdcard/Download/video.mp4"
                                                val firstVid = java.io.File("/sdcard/Download").listFiles()?.firstOrNull { it.name.lowercase().endsWith(".mp4") }?.absolutePath
                                                    ?: java.io.File("/sdcard/Movies").listFiles()?.firstOrNull { it.name.lowercase().endsWith(".mp4") }?.absolutePath ?: ""
                                                setText(firstVid)
                                            }
                                            dlg.addView(input)
                                            AlertDialog.Builder(this@GamePlayActivity)
                                                .setTitle("GBA Video Cart (Reproductor MP4 240x160)")
                                                .setView(dlg)
                                                .setPositiveButton("Ver Video") { _, _ ->
                                                    val f = java.io.File(input.text.toString().trim())
                                                    if (f.exists()) {
                                                        val vv = android.widget.VideoView(this@GamePlayActivity).apply {
                                                            setVideoPath(f.absolutePath)
                                                            layoutParams = android.widget.FrameLayout.LayoutParams(720, 480, android.view.Gravity.CENTER)
                                                            setOnPreparedListener { it.isLooping = true; start() }
                                                        }
                                                        AlertDialog.Builder(this@GamePlayActivity)
                                                            .setTitle("GBA VIDEO: ${f.name}")
                                                            .setView(vv)
                                                            .setPositiveButton("Detener") { _, _ -> vv.stopPlayback() }
                                                            .show()
                                                    } else {
                                                        Toast.makeText(this@GamePlayActivity, "Video MP4 no encontrado", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                                .setNegativeButton("Cancelar", null).show()
                                        }
                                    }
                                    setPausedState(false)
                                }.show()
                        }
                        16 -> { Thread { try { PrettaCoreBridge.syncSavesToDrive(this@GamePlayActivity) } catch (_: Exception) {} }.start(); setPausedState(false) }
                        17 -> exitGameCleanly()
                    }
                }

                dialog.show()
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
        if (!skipUnloadOnDestroy) PrettaCoreBridge.nativeUnload()
        Thread { try { PrettaCoreBridge.syncSavesToDrive(this) } catch (_: Exception) {} }.start()
        finish()
    }

    override fun onPause() {
        try {
            val autoDir = java.io.File(getExternalFilesDir(null), "saves").apply { mkdirs() }
            PrettaCoreBridge.nativeSaveState(java.io.File(autoDir, "prettads_autosave.state").absolutePath)
        } catch (_: Exception) {}
 super.onPause(); paused = true; PrettaRealHardware.stopSensors(); PrettaPhysicalControllerWatcher.detach(); PrettaCompanionAndTranslator.stopWiFiSecondScreen(); PrettaCoreBridge.nativeSetMuted(true) }
    override fun onResume() { super.onResume(); paused = false; PrettaRealHardware.requestPermissionsAndStart(this); PrettaPhysicalControllerWatcher.attach(this) { show -> runOnUiThread { findViewById<android.view.View>(android.R.id.content)?.alpha = 1.0f } }; PrettaCoreBridge.nativeSetMuted(!PrettaStore.getBool(this, "sound_en", true)) }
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
        AlertDialog.Builder(this@GamePlayActivity).setTitle("Servicios de Red y Comunidad").setItems(opts) { _, which ->
            when (which) {
                0 -> {
                    val port = 24872
                    AlertDialog.Builder(this@GamePlayActivity).setTitle("Host Universal").setMessage("¿Iniciar servidor universal en puerto $port?")
                        .setPositiveButton("INICIAR") { _, _ ->
                            Thread {
                                PrettaCoreBridge.nativeSetMultiplayerOptions(true, 0)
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
                    AlertDialog.Builder(this@GamePlayActivity).setTitle("Multijugador").setView(box)
                        .setPositiveButton("Host") { _, _ -> Thread { PrettaCoreBridge.nativeHost3dsRoom(pIn.text.toString().toIntOrNull() ?: 24872, rIn.text.toString()) }.start() }
                        .setNeutralButton("Unirse") { _, _ -> Thread { PrettaCoreBridge.nativeJoin3dsRoom(hIn.text.toString(), pIn.text.toString().toIntOrNull() ?: 24872, "Player", rIn.text.toString()) }.start() }
                        .show()
                }
                2 -> {
                    AlertDialog.Builder(this@GamePlayActivity).setTitle("Descargas Comunidad").setMessage("¿Conectar al servidor de DLCs y parches?")
                        .setPositiveButton("Conectar") { _, _ -> PrettaCatalogClient.openCatalogBrowser(this@GamePlayActivity) }
                        .show()
                }
                3 -> {
                    val input = EditText(this@GamePlayActivity).apply { hint = "URL API / Proxy"; setText(PrettaStore.getStr(this@GamePlayActivity, "custom_api", "https://api.prettads.com")) }
                    AlertDialog.Builder(this@GamePlayActivity).setTitle("API Personalizada").setView(input)
                        .setPositiveButton("Guardar") { _, _ -> PrettaStore.setStr(this@GamePlayActivity, "custom_api", input.text.toString()) }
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

    fun openUnifiedControlCenter() {
        paused = true
        PrettaGestureAndThermalGuard.checkThermalSafety(this)
        PrettaQuickOverlayMenu.showInGameMenu(this) {
            paused = false
        }
    }

}
