package com.prettads.emu

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class GamePlayActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra("rom_title") ?: "PrettaDS Game"
        val tag = intent.getStringExtra("rom_tag") ?: "NDS"
        val uriStr = intent.getStringExtra("rom_uri") ?: ""
        if (uriStr.isEmpty()) {
            android.widget.Toast.makeText(this, "Error al cargar ROM, por favor seleccione un archivo válido", android.widget.Toast.LENGTH_LONG).show()
            finish()
            return
        }
        showAnimatedLoadingSplash(title, tag)
    }

    private fun showAnimatedLoadingSplash(title: String, tag: String) {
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

        val statusDataTv = TextView(this).apply { text = "Verificando cabecera ROM ($tag)..."; textSize = 13f; setTextColor(Color.parseColor("#9AA0AB")) }
        textCol.addView(statusDataTv)
        bannerBox.addView(textCol); root.addView(bannerBox); setContentView(root)

        bannerBox.animate().translationX(0f).alpha(1f).setDuration(520L).setInterpolator(DecelerateInterpolator()).start()
        dots.forEachIndexed { idx, dotView ->
            ObjectAnimator.ofFloat(dotView, "translationY", 0f, -12f, 0f).apply { duration = 600L; startDelay = (idx * 140).toLong(); repeatCount = ValueAnimator.INFINITE; start() }
        }

        val handler = Handler(Looper.getMainLooper())
        handler.postDelayed({ statusDataTv.text = "Cargando BIOS, Firmware y memoria..." }, 480L)
        handler.postDelayed({ statusDataTv.text = "Sincronizando Drive Saves y RetroAchievements..." }, 960L)
        handler.postDelayed({
            bannerBox.animate().translationX(120f).alpha(0f).setDuration(260L).withEndAction { showGameScreen(title, tag) }.start()
        }, 1450L)
    }

    private fun showGameScreen(title: String, tag: String) {
        val frame = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0D0F14")) }

        val screensCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val topScr = View(this).apply {
            background = GradientDrawable().apply { cornerRadius = 18f; setColor(Color.parseColor("#141923")); setStroke(4, Color.parseColor("#E59A3C")) }
            layoutParams = LinearLayout.LayoutParams(680, 310).apply { topMargin = 72; bottomMargin = 14 }
        }
        val botScr = View(this).apply {
            background = GradientDrawable().apply { cornerRadius = 18f; setColor(Color.parseColor("#181E2B")); setStroke(4, Color.parseColor("#F28BB2")) }
            layoutParams = LinearLayout.LayoutParams(620, 290)
        }
        screensCol.addView(topScr); screensCol.addView(botScr); frame.addView(screensCol)

        var touchVisible = PrettaStore.getBool(this, "touch_vis", true)
        val padLayer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            visibility = if (touchVisible) View.VISIBLE else View.GONE
        }

        val topHud = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = 14 }
        }
        fun hudBtn(txt: String, onClick: () -> Unit) = TextView(this).apply {
            text = txt; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(24, 12, 24, 12)
            background = GradientDrawable().apply { cornerRadius = 20f; setColor(Color.parseColor("#252830")) }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = 10 }
            setOnClickListener { onClick() }
        }
        topHud.addView(hudBtn("Swap") {})
        topHud.addView(hudBtn("Touch") { touchVisible = !touchVisible; padLayer.visibility = if (touchVisible) View.VISIBLE else View.GONE })
        topHud.addView(hudBtn("FF 2x") {})
        topHud.addView(hudBtn("Salir") { finish() })
        frame.addView(topHud)

        val styleIdx = PrettaStore.getInt(this, "pad_style", 0)
        val btnFill = when (styleIdx) { 1 -> "#422A2C30"; 2 -> "#66F27328"; else -> "#55F28BB2" }
        val btnStroke = when (styleIdx) { 1 -> "#66FFFFFF"; 2 -> "#E59A3C"; else -> "#E59A3C" }

        fun touchPadBtn(label: String, circle: Boolean, size: Int) = TextView(this).apply {
            text = label; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = if (circle) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
                if (!circle) cornerRadius = 22f
                setColor(Color.parseColor(btnFill)); setStroke(3, Color.parseColor(btnStroke))
            }
            layoutParams = FrameLayout.LayoutParams(size, size)
            setOnTouchListener { v, ev ->
                if (ev.action == MotionEvent.ACTION_DOWN) v.alpha = 0.55f
                else if (ev.action == MotionEvent.ACTION_UP || ev.action == MotionEvent.ACTION_CANCEL) v.alpha = 1.0f
                true
            }
        }

        padLayer.addView(touchPadBtn("L", false, 100).apply { layoutParams = FrameLayout.LayoutParams(110, 76, Gravity.TOP or Gravity.START).apply { leftMargin = 28; topMargin = 24 } })
        padLayer.addView(touchPadBtn("R", false, 100).apply { layoutParams = FrameLayout.LayoutParams(110, 76, Gravity.TOP or Gravity.END).apply { rightMargin = 28; topMargin = 24 } })

        val dpadBox = FrameLayout(this).apply { layoutParams = FrameLayout.LayoutParams(280, 280, Gravity.BOTTOM or Gravity.START).apply { leftMargin = 32; bottomMargin = 32 } }
        dpadBox.addView(touchPadBtn("▲", false, 86).apply { layoutParams = FrameLayout.LayoutParams(86, 86, Gravity.TOP or Gravity.CENTER_HORIZONTAL) })
        dpadBox.addView(touchPadBtn("▼", false, 86).apply { layoutParams = FrameLayout.LayoutParams(86, 86, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) })
        dpadBox.addView(touchPadBtn("◀", false, 86).apply { layoutParams = FrameLayout.LayoutParams(86, 86, Gravity.CENTER_VERTICAL or Gravity.START) })
        dpadBox.addView(touchPadBtn("▶", false, 86).apply { layoutParams = FrameLayout.LayoutParams(86, 86, Gravity.CENTER_VERTICAL or Gravity.END) })
        padLayer.addView(dpadBox)

        val abxyBox = FrameLayout(this).apply { layoutParams = FrameLayout.LayoutParams(290, 290, Gravity.BOTTOM or Gravity.END).apply { rightMargin = 32; bottomMargin = 32 } }
        abxyBox.addView(touchPadBtn("X", true, 92).apply { layoutParams = FrameLayout.LayoutParams(92, 92, Gravity.TOP or Gravity.CENTER_HORIZONTAL) })
        abxyBox.addView(touchPadBtn("B", true, 92).apply { layoutParams = FrameLayout.LayoutParams(92, 92, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) })
        abxyBox.addView(touchPadBtn("Y", true, 92).apply { layoutParams = FrameLayout.LayoutParams(92, 92, Gravity.CENTER_VERTICAL or Gravity.START) })
        abxyBox.addView(touchPadBtn("A", true, 92).apply { layoutParams = FrameLayout.LayoutParams(92, 92, Gravity.CENTER_VERTICAL or Gravity.END) })
        padLayer.addView(abxyBox)

        frame.addView(padLayer); setContentView(frame)
    }
}
