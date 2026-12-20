package com.prettads.emu

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.io.File

class GamePlayActivity : AppCompatActivity() {
    @Volatile private var running = false
    private var emuThread: Thread? = null
    private var fastForward = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra("rom_title") ?: "PrettaDS Game"
        val tag = intent.getStringExtra("rom_tag") ?: "NDS"
        val uriStr = intent.getStringExtra("rom_uri") ?: ""

        if (uriStr.isEmpty()) {
            Toast.makeText(this, "Error al cargar ROM, por favor seleccione un archivo válido", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        showAnimatedLoadingSplash(title, tag, uriStr)
    }

    private fun showAnimatedLoadingSplash(title: String, tag: String, uriStr: String) {
        val hex = when (tag) { "3DS" -> "#F27328"; "GBA" -> "#735AE1"; "DSi" -> "#35A7FF"; else -> "#2D9BEB" }
        val root = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0D0F14")) }

        val bgArtwork = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; alpha = 0.16f
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            addView(ImageView(this@GamePlayActivity).apply { setImageResource(R.drawable.ic_launcher); layoutParams = LinearLayout.LayoutParams(420, 420) })
            addView(TextView(this@GamePlayActivity).apply { text = title.uppercase(); textSize = 42f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor(hex)); gravity = Gravity.CENTER })
        }
        root.addView(bgArtwork)

        val vignette = View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.parseColor("#E60D0F14"), Color.parseColor("#99141820"), Color.parseColor("#E60D0F14")))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        root.addView(vignette)

        val bannerBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(44, 34, 52, 34)
            background = GradientDrawable().apply { cornerRadius = 26f; setColor(Color.parseColor("#CC1A1D24")); setStroke(3, Color.parseColor("#E59A3C")) }
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            translationX = -140f; alpha = 0f
        }

        val badge = TextView(this).apply {
            text = tag; textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { cornerRadius = 24f; setColor(Color.parseColor(hex)) }
            layoutParams = LinearLayout.LayoutParams(132, 132)
        }
        bannerBox.addView(badge)

        val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 0, 0, 0) }
        textCol.addView(TextView(this).apply { text = title; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#F28BB2")) })

        val loadingRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 4, 0, 6) }
        loadingRow.addView(TextView(this).apply { text = "LOADING "; textSize = 26f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE) })

        val dots = List(3) { idx ->
            TextView(this).apply { text = "● "; textSize = 16f; setTextColor(Color.parseColor(if (idx == 1) "#F28BB2" else "#E59A3C")) }.also { loadingRow.addView(it) }
        }
        textCol.addView(loadingRow)

        val statusDataTv = TextView(this).apply { text = "Preparando ROM ($tag) y núcleo nativo..."; textSize = 13f; setTextColor(Color.parseColor("#9AA0AB")) }
        textCol.addView(statusDataTv)
        bannerBox.addView(textCol); root.addView(bannerBox); setContentView(root)

        bannerBox.animate().translationX(0f).alpha(1f).setDuration(480L).setInterpolator(DecelerateInterpolator()).start()
        dots.forEachIndexed { idx, dotView ->
            ObjectAnimator.ofFloat(dotView, "translationY", 0f, -12f, 0f).apply { duration = 600L; startDelay = (idx * 140).toLong(); repeatCount = ValueAnimator.INFINITE; start() }
        }

        // Cargar ROM y nucleo real en hilo secundario
        Thread {
            val romFile = PrettaCoreBridge.prepareLocalRom(this, uriStr, tag)
            val coreSo = PrettaCoreBridge.resolveCoreSo(this, tag)
            val sysDir = File(getExternalFilesDir(null), "system").apply { mkdirs() }.absolutePath
            val savDir = File(getExternalFilesDir(null), "saves").apply { mkdirs() }.absolutePath

            runOnUiThread { statusDataTv.text = "Iniciando motor $tag (${File(coreSo).name})..." }
            val loaded = if (romFile != null && File(coreSo).exists()) {
                PrettaCoreBridge.nativeLoadGame(coreSo, romFile.absolutePath, sysDir, savDir)
            } else {
                false
            }

            Handler(Looper.getMainLooper()).postDelayed({
                if (!loaded) {
                    val msg = if (romFile == null) "Error al cargar ROM, por favor seleccione un archivo válido"
                              else "No se pudo iniciar $tag (verifica BIOS/Firmware en Ajustes o núcleo)"
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    finish()
                } else {
                    bannerBox.animate().translationX(120f).alpha(0f).setDuration(240L).withEndAction {
                        showGameScreen(title, tag)
                    }.start()
                }
            }, 650L)
        }.start()
    }

    private fun showGameScreen(title: String, tag: String) {
        val frame = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0D0F14")) }

        // 1. SurfaceView en vivo conectado al motor C++ / Libretro
        val surfaceView = SurfaceView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(h: SurfaceHolder) {
                    PrettaCoreBridge.nativeSetSurface(h.surface)
                    startEmuLoop()
                }
                override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, hgt: Int) {
                    PrettaCoreBridge.nativeSetSurface(h.surface)
                }
                override fun surfaceDestroyed(h: SurfaceHolder) {
                    running = false
                    PrettaCoreBridge.nativeSetSurface(null)
                }
            })
            setOnTouchListener { v, ev ->
                val nx = (((ev.x / v.width.coerceAtLeast(1)) * 2f - 1f) * 32767f).toInt().coerceIn(-32767, 32767)
                val ny = (((ev.y / v.height.coerceAtLeast(1)) * 2f - 1f) * 32767f).toInt().coerceIn(-32767, 32767)
                val down = (ev.action == MotionEvent.ACTION_DOWN || ev.action == MotionEvent.ACTION_MOVE)
                PrettaCoreBridge.nativeSetTouch(nx, ny, down)
                true
            }
        }
        frame.addView(surfaceView)

        var touchVisible = PrettaStore.getBool(this, "touch_vis", true)
        val padLayer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            visibility = if (touchVisible) View.VISIBLE else View.GONE
        }

        // Barra rapida superior
        val topHud = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = 14 }
        }
        fun hudBtn(txt: String, onClick: () -> Unit) = TextView(this).apply {
            text = txt; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(24, 12, 24, 12)
            background = GradientDrawable().apply { cornerRadius = 20f; setColor(Color.parseColor("#AA252830")) }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = 10 }
            setOnClickListener { onClick() }
        }
        topHud.addView(hudBtn("Touch") { touchVisible = !touchVisible; padLayer.visibility = if (touchVisible) View.VISIBLE else View.GONE })
        topHud.addView(hudBtn("FF 2x") { fastForward = !fastForward })
        topHud.addView(hudBtn("Salir") { running = false; PrettaCoreBridge.nativeUnload(); finish() })
        frame.addView(topHud)

        // IDs estandar Libretro Joypad: B=0, Y=1, SELECT=2, START=3, UP=4, DOWN=5, LEFT=6, RIGHT=7, A=8, X=9, L=10, R=11
        val styleIdx = PrettaStore.getInt(this, "pad_style", 0)
        val btnFill = when (styleIdx) { 1 -> "#422A2C30"; 2 -> "#66F27328"; else -> "#55F28BB2" }
        val btnStroke = when (styleIdx) { 1 -> "#66FFFFFF"; 2 -> "#E59A3C"; else -> "#E59A3C" }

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
                }
                true
            }
        }

        padLayer.addView(realPadBtn("L", 10, false, 100).apply { layoutParams = FrameLayout.LayoutParams(110, 76, Gravity.TOP or Gravity.START).apply { leftMargin = 28; topMargin = 24 } })
        padLayer.addView(realPadBtn("R", 11, false, 100).apply { layoutParams = FrameLayout.LayoutParams(110, 76, Gravity.TOP or Gravity.END).apply { rightMargin = 28; topMargin = 24 } })

        val dpadBox = FrameLayout(this).apply { layoutParams = FrameLayout.LayoutParams(280, 280, Gravity.BOTTOM or Gravity.START).apply { leftMargin = 32; bottomMargin = 32 } }
        dpadBox.addView(realPadBtn("▲", 4, false, 86).apply { layoutParams = FrameLayout.LayoutParams(86, 86, Gravity.TOP or Gravity.CENTER_HORIZONTAL) })
        dpadBox.addView(realPadBtn("▼", 5, false, 86).apply { layoutParams = FrameLayout.LayoutParams(86, 86, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) })
        dpadBox.addView(realPadBtn("◀", 6, false, 86).apply { layoutParams = FrameLayout.LayoutParams(86, 86, Gravity.CENTER_VERTICAL or Gravity.START) })
        dpadBox.addView(realPadBtn("▶", 7, false, 86).apply { layoutParams = FrameLayout.LayoutParams(86, 86, Gravity.CENTER_VERTICAL or Gravity.END) })
        padLayer.addView(dpadBox)

        val abxyBox = FrameLayout(this).apply { layoutParams = FrameLayout.LayoutParams(290, 290, Gravity.BOTTOM or Gravity.END).apply { rightMargin = 32; bottomMargin = 32 } }
        abxyBox.addView(realPadBtn("X", 9, true, 92).apply { layoutParams = FrameLayout.LayoutParams(92, 92, Gravity.TOP or Gravity.CENTER_HORIZONTAL) })
        abxyBox.addView(realPadBtn("B", 0, true, 92).apply { layoutParams = FrameLayout.LayoutParams(92, 92, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) })
        abxyBox.addView(realPadBtn("Y", 1, true, 92).apply { layoutParams = FrameLayout.LayoutParams(92, 92, Gravity.CENTER_VERTICAL or Gravity.START) })
        abxyBox.addView(realPadBtn("A", 8, true, 92).apply { layoutParams = FrameLayout.LayoutParams(92, 92, Gravity.CENTER_VERTICAL or Gravity.END) })
        padLayer.addView(abxyBox)

        val midBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = 22 }
        }
        midBtns.addView(realPadBtn("SELECT", 2, false, 110).apply { layoutParams = LinearLayout.LayoutParams(126, 56).apply { marginEnd = 16 } })
        midBtns.addView(realPadBtn("START", 3, false, 110).apply { layoutParams = LinearLayout.LayoutParams(126, 56) })
        padLayer.addView(midBtns)

        frame.addView(padLayer); setContentView(frame)
    }

    private fun startEmuLoop() {
        if (running) return
        running = true
        emuThread = Thread {
            while (running) {
                val t0 = System.nanoTime()
                PrettaCoreBridge.nativeStepFrame()
                if (fastForward) PrettaCoreBridge.nativeStepFrame()
                val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
                val sleepMs = (16L - elapsedMs).coerceAtLeast(1L)
                try { Thread.sleep(sleepMs) } catch (_: Exception) {}
            }
        }.apply { start() }
    }

    override fun onDestroy() {
        running = false
        PrettaCoreBridge.nativeUnload()
        super.onDestroy()
    }
}
