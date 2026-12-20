package com.prettads.emu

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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class GamePlayActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra("rom_title") ?: "PrettaDS Game"
        val tag = intent.getStringExtra("rom_tag") ?: "NDS"

        showLoadingSplash(title, tag)
        Handler(Looper.getMainLooper()).postDelayed({
            showGameScreen(title, tag)
        }, 1100)
    }

    private fun showLoadingSplash(title: String, tag: String) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(96, 48, 96, 48); setBackgroundColor(Color.parseColor("#111619"))
        }
        val hex = when (tag) { "3DS" -> "#F27328"; "GBA" -> "#735AE1"; "DSi" -> "#35A7FF"; else -> "#2D9BEB" }
        val badge = TextView(this).apply {
            text = tag; textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { cornerRadius = 28f; setColor(Color.parseColor(hex)) }
            layoutParams = LinearLayout.LayoutParams(160, 160)
        }
        root.addView(badge)

        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(36, 0, 0, 0) }
        val fullName = when (tag) { "3DS" -> "NINTENDO 3DS"; "DSi" -> "NINTENDO DSi"; "GBA" -> "GAME BOY ADVANCE"; else -> "NINTENDO DS" }
        info.addView(TextView(this).apply {
            text = fullName; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#CBD2D9"))
            setPadding(18, 6, 18, 6); background = GradientDrawable().apply { cornerRadius = 12f; setColor(Color.parseColor("#2B3238")) }
        })
        info.addView(TextView(this).apply {
            text = title; textSize = 24f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(0, 10, 0, 8)
        })
        info.addView(TextView(this).apply {
            text = "LOADING • • •"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#6ED77D"))
        })
        root.addView(info); setContentView(root)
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
