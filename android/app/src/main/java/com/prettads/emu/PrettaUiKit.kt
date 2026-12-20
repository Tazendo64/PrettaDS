package com.prettads.emu

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

object PrettaUiKit {
    const val BG_DEEP = "#0B0D11"       // Carbón profundo
    const val CARD_TOP = "#181B23"      // Grafito carbón superior
    const val CARD_BOT = "#12141B"      // Grafito carbón inferior
    const val HONEY = "#E59A3C"         // Miel principal
    const val HONEY_LIGHT = "#F5B95D"   // Miel dorado claro
    const val PINK = "#E59A3C"          // Unificado a Miel para coherencia total
    const val AMBER = "#F5B95D"
    const val TEXT_MUTED = "#9499A6"

    private val cachedCardBase = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(Color.parseColor(CARD_TOP), Color.parseColor(CARD_BOT))
    ).apply {
        cornerRadius = 22f
        setStroke(2, Color.parseColor("#382E22"))
    }

    private val cachedHoneyPill = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT,
        intArrayOf(Color.parseColor(HONEY), Color.parseColor(HONEY_LIGHT))
    ).apply { cornerRadius = 20f }

    fun proCardDrawable(radius: Float = 22f, strokeColor: String = "#382E22", strokeWidth: Int = 2): Drawable {
        if (radius == 22f && strokeColor == "#382E22" && strokeWidth == 2) {
            return cachedCardBase.constantState?.newDrawable()?.mutate() ?: cachedCardBase
        }
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor(CARD_TOP), Color.parseColor(CARD_BOT))
        ).apply {
            cornerRadius = radius
            setStroke(strokeWidth, Color.parseColor(strokeColor))
        }
    }

    fun accentPillDrawable(radius: Float = 20f): Drawable {
        if (radius == 20f) return cachedHoneyPill.constantState?.newDrawable()?.mutate() ?: cachedHoneyPill
        return GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor(HONEY), Color.parseColor(HONEY_LIGHT))
        ).apply { cornerRadius = radius }
    }

    fun glassHudDrawable(radius: Float = 20f, strokeHex: String = "#66E59A3C"): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = radius
            setColor(Color.parseColor("#CC0E1016"))
            setStroke(2, Color.parseColor(strokeHex))
        }
    }

    fun attachPressBounce(view: View) {
        view.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        view.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(75L).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(95L).start()
            }
            false
        }
    }

    fun sectionHeader(ctx: Context, title: String, subtitle: String): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 20, 8, 8)
            addView(TextView(ctx).apply {
                text = title.uppercase()
                textSize = 12f
                letterSpacing = 0.08f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(HONEY_LIGHT))
            })
            addView(TextView(ctx).apply {
                text = subtitle
                textSize = 11f
                setTextColor(Color.parseColor(TEXT_MUTED))
            })
        }
    }
}
