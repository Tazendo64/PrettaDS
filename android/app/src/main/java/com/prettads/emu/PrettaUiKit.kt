package com.prettads.emu

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

object PrettaUiKit {
    const val BG_DEEP = "#0D0F14"
    const val CARD_TOP = "#1E222D"
    const val CARD_BOT = "#151821"
    const val PINK = "#F28BB2"
    const val AMBER = "#E59A3C"
    const val TEXT_MUTED = "#8E96A4"

    fun proCardDrawable(radius: Float = 24f, strokeColor: String = "#2E3444", strokeWidth: Int = 2): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor(CARD_TOP), Color.parseColor(CARD_BOT))
        ).apply {
            cornerRadius = radius
            setStroke(strokeWidth, Color.parseColor(strokeColor))
        }
    }

    fun accentPillDrawable(radius: Float = 22f): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor("#F28BB2"), Color.parseColor("#E59A3C"))
        ).apply { cornerRadius = radius }
    }

    fun glassHudDrawable(radius: Float = 22f, strokeHex: String = "#44F28BB2"): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = radius
            setColor(Color.parseColor("#B814171F"))
            setStroke(2, Color.parseColor(strokeHex))
        }
    }

    fun attachPressBounce(view: View) {
        view.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90L).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(110L).start()
            }
            false
        }
    }

    fun sectionHeader(ctx: Context, title: String, subtitle: String): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 22, 8, 10)
            addView(TextView(ctx).apply {
                text = title.uppercase()
                textSize = 12f
                letterSpacing = 0.08f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(PINK))
            })
            addView(TextView(ctx).apply {
                text = subtitle
                textSize = 11f
                setTextColor(Color.parseColor(TEXT_MUTED))
            })
        }
    }
}
