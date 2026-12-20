package com.prettads.emu

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.File

class GamePlayActivity : AppCompatActivity() {
    @Volatile private var running = false
    @Volatile private var paused = false
    private var emuThread: Thread? = null
    private var fastForward = false
    private var currentRomTitle = "PrettaDS"
    private var padLayerRef: FrameLayout? = null
    private var touchVisible = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra("rom_title") ?: "PrettaDS Game"
        val tag = intent.getStringExtra("rom_tag") ?: "NDS"
        val uriStr = intent.getStringExtra("rom_uri") ?: ""
        val slot2Uri = intent.getStringExtra("slot2_uri") ?: ""
        currentRomTitle = title

        if (uriStr.isEmpty()) {
            Toast.makeText(this, "Error al cargar ROM, por favor seleccione un archivo válido", Toast.LENGTH_LONG).show()
            finish(); return
        }
        showAnimatedLoadingSplash(title, tag, uriStr)
    }

    private fun showAnimatedLoadingSplash(title: String, tag: String, uriStr: String) {
        val hex = when (tag) { "3DS" -> "#F27328"; "GBA" -> "#735AE1"; "DSi" -> "#35A7FF"; else -> "#2D9BEB" }
        val root = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0D0F14")) }
        val bannerBmp = PrettaRomBanner.getIcon(this, uriStr)

        val bgArtwork = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; alpha = 0.20f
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
        textCol.addView(TextView(this).apply { text = title; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#F28BB2")) })
        val loadingRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 4, 0, 6) }
        loadingRow.addView(TextView(this).apply { text = "LOADING "; textSize = 26f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE) })
        val dots = List(3) { idx -> TextView(this).apply { text = "● "; textSize = 16f; setTextColor(Color.parseColor(if (idx == 1) "#F28BB2" else "#E59A3C")) }.also { loadingRow.addView(it) } }
        textCol.addView(loadingRow)
        val statusDataTv = TextView(this).apply { text = "Iniciando OpenSL ES Audio y Motor $tag..."; textSize = 13f; setTextColor(Color.parseColor("#9AA0AB")) }
        textCol.addView(statusDataTv); bannerBox.addView(textCol); root.addView(bannerBox); setContentView(root)

        bannerBox.animate().translationX(0f).alpha(1f).setDuration(450L).setInterpolator(DecelerateInterpolator()).start()
        dots.forEachIndexed { idx, dotView ->
            ObjectAnimator.ofFloat(dotView, "translationY", 0f, -12f, 0f).apply { duration = 600L; startDelay = (idx * 140).toLong(); repeatCount = ValueAnimator.INFINITE; start() }
        }

        Thread {
            val romFile = PrettaCoreBridge.prepareLocalRom(this, uriStr, tag)
            val coreSo = PrettaCoreBridge.resolveCoreSo(this, tag)
            val sysDir = File(getExternalFilesDir(null), "system").apply { mkdirs() }.absolutePath
            val savDir = File(getExternalFilesDir(null), "saves").apply { mkdirs() }.absolutePath
            val s2File = if (slot2Uri.isNotEmpty()) PrettaCoreBridge.prepareLocalRom(this, slot2Uri, "GBA") else null
            PrettaCoreBridge.nativeSetDualSlotGba(s2File?.absolutePath ?: "")
            PrettaCoreBridge.nativeSetScreenLayout("Left/Right")
            PrettaCoreBridge.nativeSetMuted(!PrettaStore.getBool(this, "sound_en", true))
            val loaded = if (romFile != null) PrettaCoreBridge.nativeLoadGame(coreSo, romFile.absolutePath, sysDir, savDir) else false

            Handler(Looper.getMainLooper()).postDelayed({
                if (!loaded) {
                    Toast.makeText(this, "Error al cargar ROM, por favor seleccione un archivo válido", Toast.LENGTH_LONG).show()
                    finish()
                } else {
                    bannerBox.animate().translationX(120f).alpha(0f).setDuration(220L).withEndAction { showGameScreen(title, tag) }.start()
                }
            }, 500L)
        }.start()
    }

    private fun showGameScreen(title: String, tag: String) {
        val frame = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0D0F14")) }
        val dm = resources.displayMetrics
        var screenMode = 0
        var lidClosed = false
        var solarLevel = 5
        val fpsBadge = TextView(this).apply {
            text = "60 FPS"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#E59A3C"))
            setPadding(18, 8, 18, 8)
            background = GradientDrawable().apply { cornerRadius = 14f; setColor(Color.parseColor("#991E2025")) }
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { rightMargin = 160; topMargin = 18 }
            visibility = if (PrettaStore.getBool(this@GamePlayActivity, "fps_hud", true)) View.VISIBLE else View.GONE
        }

        val surfaceView = SurfaceView(this).apply {
            layoutParams = FrameLayout.LayoutParams(dm.widthPixels, (dm.heightPixels * 0.72f).toInt(), Gravity.CENTER)
            holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(h: SurfaceHolder) { PrettaCoreBridge.nativeSetSurface(h.surface); startEmuLoop() }
                override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, hgt: Int) { PrettaCoreBridge.nativeSetSurface(h.surface) }
                override fun surfaceDestroyed(h: SurfaceHolder) { running = false; PrettaCoreBridge.nativeSetSurface(null) }
            })
            setOnTouchListener { v, ev ->
                val nx = (((ev.x / v.width.coerceAtLeast(1)) * 2f - 1f) * 32767f).toInt().coerceIn(-32767, 32767)
                val ny = (((ev.y / v.height.coerceAtLeast(1)) * 2f - 1f) * 32767f).toInt().coerceIn(-32767, 32767)
                PrettaCoreBridge.nativeSetTouch(nx, ny, ev.action == MotionEvent.ACTION_DOWN || ev.action == MotionEvent.ACTION_MOVE); true
            }
        }
        frame.addView(surfaceView)

        touchVisible = PrettaStore.getBool(this, "touch_vis", true)
        val padLayer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            visibility = if (touchVisible) View.VISIBLE else View.GONE
        }
        padLayerRef = padLayer

        fun setPausedState(p: Boolean) {
            paused = p
            val soundOn = PrettaStore.getBool(this, "sound_en", true)
            PrettaCoreBridge.nativeSetMuted(p || !soundOn)
        }

        val menuPill = TextView(this).apply {
            text = "II  PAUSA • MENÚ"; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(30, 12, 30, 12)
            background = GradientDrawable().apply { cornerRadius = 22f; setColor(Color.parseColor("#CC1E2025")); setStroke(2, Color.parseColor("#F28BB2")) }
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = 14 }
            setOnClickListener {
                setPausedState(true)
                val savDir = File(getExternalFilesDir(null), "saves").apply { mkdirs() }
                val statePath = File(savDir, "${currentRomTitle.replace(Regex("[^a-zA-Z0-9]"), "_")}.state").absolutePath
                val opts = arrayOf(
                    "▶ Reanudar Partida",
                    "Guardar Estado Rápido (Save State)",
                    "Cargar Estado Rápido (Load State)",
                    "Cambiar Disposición de Pantalla",
                    if (fastForward) "Desactivar Avance Rápido (1x)" else "Activar Avance Rápido (2x)",
                    if (touchVisible) "Ocultar Controles Táctiles" else "Mostrar Controles Táctiles",
                    "Aplicar Código de Truco (Cheat)",
                    "Multijugador LAN / Salas Online / Wi-Fi",
                    if (lidClosed) "Abrir Tapa de la Consola (Lid Open)" else "Cerrar Tapa de la Consola (Lid Close)",
                    "Soplar Micrófono (2 segundos)",
                    "Sensor Solar GBA (Nivel: $solarLevel / 10)",
                    "Guardar y Salir al Menú"
                )
                AlertDialog.Builder(this@GamePlayActivity)
                    .setTitle("JUEGO PAUSADO • $currentRomTitle")
                    .setOnDismissListener { if (running) setPausedState(false) }
                    .setItems(opts) { _, which ->
                        when (which) {
                            0 -> setPausedState(false)
                            1 -> {
                                val ok = PrettaCoreBridge.nativeSaveState(statePath)
                                if (ok) Thread { PrettaCoreBridge.syncSavesToDrive(this@GamePlayActivity) }.start()
                                Toast.makeText(this@GamePlayActivity, if (ok) "Estado guardado" else "No soportado por este núcleo", Toast.LENGTH_SHORT).show()
                            }
                            2 -> {
                                val ok = PrettaCoreBridge.nativeLoadState(statePath)
                                Toast.makeText(this@GamePlayActivity, if (ok) "Estado cargado" else "No hay estado guardado aún", Toast.LENGTH_SHORT).show()
                            }
                            3 -> {
                                screenMode = (screenMode + 1) % 3
                                when (screenMode) {
                                    0 -> { val s2File = if (slot2Uri.isNotEmpty()) PrettaCoreBridge.prepareLocalRom(this, slot2Uri, "GBA") else null
            PrettaCoreBridge.nativeSetDualSlotGba(s2File?.absolutePath ?: "")
            PrettaCoreBridge.nativeSetScreenLayout("Left/Right"); surfaceView.layoutParams = FrameLayout.LayoutParams(dm.widthPixels, (dm.heightPixels * 0.72f).toInt(), Gravity.CENTER) }
                                    1 -> { PrettaCoreBridge.nativeSetScreenLayout("Top/Bottom"); surfaceView.layoutParams = FrameLayout.LayoutParams((dm.heightPixels * 0.66f).toInt(), dm.heightPixels, Gravity.CENTER) }
                                    2 -> { val s2File = if (slot2Uri.isNotEmpty()) PrettaCoreBridge.prepareLocalRom(this, slot2Uri, "GBA") else null
            PrettaCoreBridge.nativeSetDualSlotGba(s2File?.absolutePath ?: "")
            PrettaCoreBridge.nativeSetScreenLayout("Left/Right"); surfaceView.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }
                                }
                            }
                            4 -> fastForward = !fastForward
                            5 -> { touchVisible = !touchVisible; padLayer.visibility = if (touchVisible) View.VISIBLE else View.GONE }
                            6 -> {
                                val et = EditText(this@GamePlayActivity).apply { hint = "Código Action Replay / GameShark" }
                                AlertDialog.Builder(this@GamePlayActivity).setTitle("Activar Cheat").setView(et).setPositiveButton("Aplicar") { _, _ ->
                                    PrettaCoreBridge.nativeApplyCheat(et.text.toString().trim())
                                }.setNegativeButton("Cancelar", null).show()
                            }
                            7 -> PrettaMultiplayer.showMultiplayerDialog(this@GamePlayActivity, tag, currentRomTitle)
                            8 -> { lidClosed = !lidClosed; PrettaCoreBridge.nativeSetLidClosed(lidClosed); Toast.makeText(this@GamePlayActivity, if (lidClosed) "Tapa cerrada" else "Tapa abierta", Toast.LENGTH_SHORT).show() }
                            9 -> {
                                PrettaCoreBridge.nativeSetMicBlow(true)
                                Toast.makeText(this@GamePlayActivity, "Soplando micrófono...", Toast.LENGTH_SHORT).show()
                                Handler(Looper.getMainLooper()).postDelayed({ PrettaCoreBridge.nativeSetMicBlow(false) }, 2000L)
                            }
                            10 -> {
                                solarLevel = (solarLevel + 2) % 12
                                if (solarLevel > 10) solarLevel = 0
                                PrettaCoreBridge.nativeSetSolarLevel(solarLevel)
                                Toast.makeText(this@GamePlayActivity, "Luz Solar GBA: $solarLevel / 10", Toast.LENGTH_SHORT).show()
                            }
                            11 -> exitGameCleanly()
                        }
                    }.show()
            }
        }
        frame.addView(menuPill)
        frame.addView(fpsBadge)

        val styleIdx = PrettaStore.getInt(this, "pad_style", 0)
        val btnFill = when (styleIdx) { 1 -> "#422A2C30"; 2 -> "#66F27328"; else -> "#55F28BB2" }
        val btnStroke = "#E59A3C"

        fun realPadBtn(label: String, retroId: Int, circle: Boolean, size: Int) = TextView(this).apply {
            text = label; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = if (circle) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
                if (!circle) cornerRadius = 22f
                setColor(Color.parseColor(btnFill)); setStroke(3, Color.parseColor(btnStroke))
            }
            layoutParams = FrameLayout.LayoutParams(size, size)
            setOnTouchListener { v, ev ->
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { v.alpha = 0.55f; PrettaCoreBridge.nativeSetButton(retroId, true) }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.alpha = 1.0f; PrettaCoreBridge.nativeSetButton(retroId, false) }
                }; true
            }
        }

        padLayer.addView(realPadBtn("L", 10, false, 100).apply { layoutParams = FrameLayout.LayoutParams(110, 76, Gravity.TOP or Gravity.START).apply { leftMargin = 28; topMargin = 24 } })
        padLayer.addView(realPadBtn("R", 11, false, 100).apply { layoutParams = FrameLayout.LayoutParams(110, 76, Gravity.TOP or Gravity.END).apply { rightMargin = 28; topMargin = 24 } })

        if (tag.equals("3DS", ignoreCase = true)) {
            val stickBase = FrameLayout(this).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#33FFFFFF")); setStroke(3, Color.parseColor("#E59A3C")) }
                layoutParams = FrameLayout.LayoutParams(210, 210, Gravity.CENTER_VERTICAL or Gravity.START).apply { leftMargin = 36 }
            }
            val knob = View(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#CCF28BB2")) }; layoutParams = FrameLayout.LayoutParams(84, 84, Gravity.CENTER) }
            stickBase.addView(knob)
            stickBase.setOnTouchListener { v, ev ->
                val cx = v.width / 2f; val cy = v.height / 2f; val maxR = (v.width / 2f) - 24f
                if (ev.action == MotionEvent.ACTION_UP || ev.action == MotionEvent.ACTION_CANCEL) { knob.translationX = 0f; knob.translationY = 0f; PrettaCoreBridge.nativeSetAnalog(0, 0) }
                else {
                    val dx = (ev.x - cx).coerceIn(-maxR, maxR); val dy = (ev.y - cy).coerceIn(-maxR, maxR)
                    knob.translationX = dx; knob.translationY = dy
                    PrettaCoreBridge.nativeSetAnalog(((dx / maxR) * 32767f).toInt(), ((dy / maxR) * 32767f).toInt())
                }; true
            }
            padLayer.addView(stickBase)
        }

        val dpadBox = FrameLayout(this).apply { layoutParams = FrameLayout.LayoutParams(270, 270, Gravity.BOTTOM or Gravity.START).apply { leftMargin = 28; bottomMargin = 26 } }
        dpadBox.addView(realPadBtn("▲", 4, false, 84).apply { layoutParams = FrameLayout.LayoutParams(84, 84, Gravity.TOP or Gravity.CENTER_HORIZONTAL) })
        dpadBox.addView(realPadBtn("▼", 5, false, 84).apply { layoutParams = FrameLayout.LayoutParams(84, 84, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) })
        dpadBox.addView(realPadBtn("◀", 6, false, 84).apply { layoutParams = FrameLayout.LayoutParams(84, 84, Gravity.CENTER_VERTICAL or Gravity.START) })
        dpadBox.addView(realPadBtn("▶", 7, false, 84).apply { layoutParams = FrameLayout.LayoutParams(84, 84, Gravity.CENTER_VERTICAL or Gravity.END) })
        padLayer.addView(dpadBox)

        val abxyBox = FrameLayout(this).apply { layoutParams = FrameLayout.LayoutParams(280, 280, Gravity.BOTTOM or Gravity.END).apply { rightMargin = 28; bottomMargin = 26 } }
        abxyBox.addView(realPadBtn("X", 9, true, 90).apply { layoutParams = FrameLayout.LayoutParams(90, 90, Gravity.TOP or Gravity.CENTER_HORIZONTAL) })
        abxyBox.addView(realPadBtn("B", 0, true, 90).apply { layoutParams = FrameLayout.LayoutParams(90, 90, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) })
        abxyBox.addView(realPadBtn("Y", 1, true, 90).apply { layoutParams = FrameLayout.LayoutParams(90, 90, Gravity.CENTER_VERTICAL or Gravity.START) })
        abxyBox.addView(realPadBtn("A", 8, true, 90).apply { layoutParams = FrameLayout.LayoutParams(90, 90, Gravity.CENTER_VERTICAL or Gravity.END) })
        padLayer.addView(abxyBox)

        val midBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = 20 }
        }
        midBtns.addView(realPadBtn("SELECT", 2, false, 110).apply { layoutParams = LinearLayout.LayoutParams(124, 54).apply { marginEnd = 14 } })
        midBtns.addView(realPadBtn("START", 3, false, 110).apply { layoutParams = LinearLayout.LayoutParams(124, 54) })
        padLayer.addView(midBtns)

        frame.addView(padLayer); setContentView(frame)
    }

    private fun mapKeyCodeToRetro(keyCode: Int): Int = when (keyCode) {
        KeyEvent.KEYCODE_BUTTON_B -> 0
        KeyEvent.KEYCODE_BUTTON_Y -> 1
        KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BACK -> 2
        KeyEvent.KEYCODE_BUTTON_START -> 3
        KeyEvent.KEYCODE_DPAD_UP -> 4
        KeyEvent.KEYCODE_DPAD_DOWN -> 5
        KeyEvent.KEYCODE_DPAD_LEFT -> 6
        KeyEvent.KEYCODE_DPAD_RIGHT -> 7
        KeyEvent.KEYCODE_BUTTON_A -> 8
        KeyEvent.KEYCODE_BUTTON_X -> 9
        KeyEvent.KEYCODE_BUTTON_L1 -> 10
        KeyEvent.KEYCODE_BUTTON_R1 -> 11
        else -> -1
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val id = mapKeyCodeToRetro(keyCode)
        if (id >= 0) {
            if (PrettaStore.getBool(this, "auto_hide_pad", true) && touchVisible) {
                touchVisible = false; padLayerRef?.visibility = View.GONE
            }
            PrettaCoreBridge.nativeSetButton(id, true); return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        val id = mapKeyCodeToRetro(keyCode)
        if (id >= 0) { PrettaCoreBridge.nativeSetButton(id, false); return true }
        return super.onKeyUp(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if ((event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK && event.action == MotionEvent.ACTION_MOVE) {
            val ax = event.getAxisValue(MotionEvent.AXIS_X); val ay = event.getAxisValue(MotionEvent.AXIS_Y)
            PrettaCoreBridge.nativeSetAnalog((ax * 32767f).toInt(), (ay * 32767f).toInt())
            val hx = event.getAxisValue(MotionEvent.AXIS_HAT_X); val hy = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            PrettaCoreBridge.nativeSetButton(6, hx < -0.5f || ax < -0.5f); PrettaCoreBridge.nativeSetButton(7, hx > 0.5f || ax > 0.5f)
            PrettaCoreBridge.nativeSetButton(4, hy < -0.5f || ay < -0.5f); PrettaCoreBridge.nativeSetButton(5, hy > 0.5f || ay > 0.5f)
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun startEmuLoop() {
        if (running) return
        running = true
        var fpsFrames = 0
        var fpsLastMs = System.currentTimeMillis()
        val fpsHud = findViewById<TextView>(android.R.id.text1)
        emuThread = Thread {
            while (running) {
                if (paused) { try { Thread.sleep(40L) } catch (_: Exception) {}; continue }
                val t0 = System.nanoTime()
                PrettaCoreBridge.nativeStepFrame()
                fpsFrames++
                val nowMs = System.currentTimeMillis()
                if (nowMs - fpsLastMs >= 1000L) {
                    val curFps = fpsFrames
                    fpsFrames = 0; fpsLastMs = nowMs
                    runOnUiThread {
                        val rootV = window.decorView.findViewById<ViewGroup>(android.R.id.content)
                        (rootV.getChildAt(0) as? FrameLayout)?.let { fl ->
                            for (i in 0 until fl.childCount) {
                                val tv = fl.getChildAt(i) as? TextView
                                if (tv != null && tv.text.contains("FPS")) tv.text = "$curFps FPS"
                            }
                        }
                    }
                }
                if (fastForward) PrettaCoreBridge.nativeStepFrame()
                fpsFrames++
                val nowMs = System.currentTimeMillis()
                if (nowMs - fpsLastMs >= 1000L) {
                    val curFps = fpsFrames
                    fpsFrames = 0; fpsLastMs = nowMs
                    runOnUiThread {
                        val rootV = window.decorView.findViewById<ViewGroup>(android.R.id.content)
                        (rootV.getChildAt(0) as? FrameLayout)?.let { fl ->
                            for (i in 0 until fl.childCount) {
                                val tv = fl.getChildAt(i) as? TextView
                                if (tv != null && tv.text.contains("FPS")) tv.text = "$curFps FPS"
                            }
                        }
                    }
                }
                val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
                val sleepMs = (16L - elapsedMs)
                if (sleepMs > 0L) { try { Thread.sleep(sleepMs) } catch (_: Exception) {} }
            }
        }.apply { start() }
    }

    private fun exitGameCleanly() {
        running = false; PrettaCoreBridge.nativeUnload()
        Thread { PrettaCoreBridge.syncSavesToDrive(this) }.start(); finish()
    }

    override fun onPause() { super.onPause(); paused = true; PrettaCoreBridge.nativeSetMuted(true) }
    override fun onResume() { super.onResume(); paused = false; PrettaCoreBridge.nativeSetMuted(!PrettaStore.getBool(this, "sound_en", true)) }
    override fun onDestroy() { running = false; PrettaCoreBridge.nativeUnload(); super.onDestroy() }
}

    private fun showGameScreen(title: String, tag: String) {
        val frame = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0D0F14")) }
        var screenMode = 0
        var shaderMode = PrettaStore.getInt(this, "shader_idx", 0)
        var lidClosed = false
        var solarLevel = 5

        val glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(3)
            setRenderer(object : GLSurfaceView.Renderer {
                override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) { PrettaCoreBridge.nativeGlInit(); startEmuLoop() }
                override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { PrettaCoreBridge.nativeGlResize(w, h) }
                override fun onDrawFrame(gl: GL10?) { PrettaCoreBridge.nativeGlDraw() }
            })
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setOnTouchListener { v, ev ->
                val nx = (((ev.x / v.width.coerceAtLeast(1)) * 2f - 1f) * 32767f).toInt().coerceIn(-32767, 32767)
                val ny = (((ev.y / v.height.coerceAtLeast(1)) * 2f - 1f) * 32767f).toInt().coerceIn(-32767, 32767)
                PrettaCoreBridge.nativeSetTouch(nx, ny, ev.action == MotionEvent.ACTION_DOWN || ev.action == MotionEvent.ACTION_MOVE); true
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
            background = GradientDrawable().apply { cornerRadius = 14f; setColor(Color.parseColor("#991E2025")) }
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { rightMargin = 160; topMargin = 18 }
        }

        val menuPill = TextView(this).apply {
            text = "II  PAUSA • MENÚ"; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(30, 12, 30, 12)
            background = GradientDrawable().apply { cornerRadius = 22f; setColor(Color.parseColor("#CC1E2025")); setStroke(2, Color.parseColor("#F28BB2")) }
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = 14 }
            setOnClickListener {
                setPausedState(true)
                val shaders = arrayOf("Nítido HD", "Matriz LCD", "Scanlines CRT", "Bilineal")
                val opts = arrayOf(
                    "▶ Reanudar Partida",
                    "Guardar Estado (5 Ranuras + Miniatura)",
                    "Cargar Estado (5 Ranuras + Miniatura)",
                    "⏪ Rebobinar Últimos Segundos (Rewind)",
                    "📸 Captura de Pantalla HD (Galería)",
                    "Shader GPU: ${shaders[shaderMode]}",
                    "Cambiar Disposición de Pantalla",
                    if (editLayoutMode) "Terminar Edición de Botones" else "Mover / Editar Posición de Controles",
                    if (fastForward) "Desactivar Avance Rápido (1x)" else "Activar Avance Rápido (2x)",
                    if (lidClosed) "Abrir Tapa (Lid Open)" else "Cerrar Tapa (Lid Close)",
                    "Soplar Micrófono • Solar GBA ($solarLevel/10)",
                    "Multijugador LAN / Salas Online / Wi-Fi",
                    "Guardar y Salir al Menú"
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
                                PrettaStore.setInt(this@GamePlayActivity, "shader_idx", shaderMode)
                                PrettaCoreBridge.nativeSetShaderMode(shaderMode)
                                Toast.makeText(this@GamePlayActivity, "Shader GPU: ${shaders[shaderMode]}", Toast.LENGTH_SHORT).show()
                                setPausedState(false)
                            }
                            6 -> {
                                screenMode = (screenMode + 1) % 2
                                PrettaCoreBridge.nativeSetScreenLayout(if (screenMode == 0) "Left/Right" else "Top/Bottom")
                                setPausedState(false)
                            }
                            7 -> {
                                editLayoutMode = !editLayoutMode
                                Toast.makeText(this@GamePlayActivity, if (editLayoutMode) "Arrastra cualquier grupo de botones con tu dedo" else "Posiciones guardadas", Toast.LENGTH_LONG).show()
                                setPausedState(false)
                            }
                            8 -> { fastForward = !fastForward; setPausedState(false) }
                            9 -> { lidClosed = !lidClosed; PrettaCoreBridge.nativeSetLidClosed(lidClosed); setPausedState(false) }
                            10 -> {
                                PrettaCoreBridge.nativeSetMicBlow(true)
                                solarLevel = (solarLevel + 3) % 11
                                PrettaCoreBridge.nativeSetSolarLevel(solarLevel)
                                Handler(Looper.getMainLooper()).postDelayed({ PrettaCoreBridge.nativeSetMicBlow(false) }, 1500L)
                                Toast.makeText(this@GamePlayActivity, "Micrófono soplado • Luz Solar: $solarLevel/10", Toast.LENGTH_SHORT).show()
                                setPausedState(false)
                            }
                            11 -> PrettaMultiplayer.showMultiplayerDialog(this@GamePlayActivity, tag, currentRomTitle)
                            12 -> exitGameCleanly()
                        }
                    }.show()
            }
        }
        frame.addView(menuPill); frame.addView(fpsBadge)

        val btnFill = "#55F28BB2"; val btnStroke = "#E59A3C"
        fun makeDraggable(v: View) {
            var dX = 0f; var dY = 0f
            v.setOnTouchListener { view, ev ->
                if (!editLayoutMode) return@setOnTouchListener false
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { dX = view.x - ev.rawX; dY = view.y - ev.rawY }
                    MotionEvent.ACTION_MOVE -> { view.x = ev.rawX + dX; view.y = ev.rawY + dY }
                }; true
            }
        }

        fun realPadBtn(label: String, retroId: Int, circle: Boolean, size: Int) = TextView(this).apply {
            text = label; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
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

        val dpadBox = FrameLayout(this).apply { layoutParams = FrameLayout.LayoutParams(270, 270, Gravity.BOTTOM or Gravity.START).apply { leftMargin = 28; bottomMargin = 26 }; makeDraggable(this) }
        dpadBox.addView(realPadBtn("▲", 4, false, 84).apply { layoutParams = FrameLayout.LayoutParams(84, 84, Gravity.TOP or Gravity.CENTER_HORIZONTAL) })
        dpadBox.addView(realPadBtn("▼", 5, false, 84).apply { layoutParams = FrameLayout.LayoutParams(84, 84, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) })
        dpadBox.addView(realPadBtn("◀", 6, false, 84).apply { layoutParams = FrameLayout.LayoutParams(84, 84, Gravity.CENTER_VERTICAL or Gravity.START) })
        dpadBox.addView(realPadBtn("▶", 7, false, 84).apply { layoutParams = FrameLayout.LayoutParams(84, 84, Gravity.CENTER_VERTICAL or Gravity.END) })
        padLayer.addView(dpadBox)

        val abxyBox = FrameLayout(this).apply { layoutParams = FrameLayout.LayoutParams(280, 280, Gravity.BOTTOM or Gravity.END).apply { rightMargin = 28; bottomMargin = 26 }; makeDraggable(this) }
        abxyBox.addView(realPadBtn("X", 9, true, 90).apply { layoutParams = FrameLayout.LayoutParams(90, 90, Gravity.TOP or Gravity.CENTER_HORIZONTAL) })
        abxyBox.addView(realPadBtn("B", 0, true, 90).apply { layoutParams = FrameLayout.LayoutParams(90, 90, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) })
        abxyBox.addView(realPadBtn("Y", 1, true, 90).apply { layoutParams = FrameLayout.LayoutParams(90, 90, Gravity.CENTER_VERTICAL or Gravity.START) })
        abxyBox.addView(realPadBtn("A", 8, true, 90).apply { layoutParams = FrameLayout.LayoutParams(90, 90, Gravity.CENTER_VERTICAL or Gravity.END) })
        padLayer.addView(abxyBox)

        val midBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = 20 }; makeDraggable(this) }
        midBtns.addView(realPadBtn("SELECT", 2, false, 110).apply { layoutParams = LinearLayout.LayoutParams(124, 54).apply { marginEnd = 14 } })
        midBtns.addView(realPadBtn("START", 3, false, 110).apply { layoutParams = LinearLayout.LayoutParams(124, 54) })
        padLayer.addView(midBtns)

        frame.addView(padLayer); setContentView(frame)
    }

    private fun startEmuLoop() {
        if (running) return
        running = true
        var fpsFrames = 0; var fpsLastMs = System.currentTimeMillis()
        emuThread = Thread {
            while (running) {
                if (paused) { try { Thread.sleep(40L) } catch (_: Exception) {}; continue }
                val t0 = System.nanoTime()
                PrettaCoreBridge.nativeStepFrame()
                if (fastForward) PrettaCoreBridge.nativeStepFrame()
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
                val sleepMs = 16L - ((System.nanoTime() - t0) / 1_000_000L)
                if (sleepMs > 0L) { try { Thread.sleep(sleepMs) } catch (_: Exception) {} }
            }
        }.apply { start() }
    }

    private fun exitGameCleanly() {
        running = false
        PrettaSaveManager.saveSlot(this, currentRomTitle, 5)
        PrettaCoreBridge.nativeUnload()
        Thread { PrettaCoreBridge.syncSavesToDrive(this) }.start()
        finish()
    }

    override fun onPause() { super.onPause(); paused = true; PrettaCoreBridge.nativeSetMuted(true) }
    override fun onResume() { super.onResume(); paused = false; PrettaCoreBridge.nativeSetMuted(!PrettaStore.getBool(this, "sound_en", true)) }
    override fun onDestroy() { running = false; PrettaCoreBridge.nativeUnload(); super.onDestroy() }
}
