package com.prettads.emu

import android.content.Context
import android.graphics.*
import android.graphics.drawable.BitmapDrawable

object PrettaIcons {
    private fun makeIcon(ctx: Context, sizePx: Int, drawFn: (Canvas, Paint, Float) -> Unit): BitmapDrawable {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        drawFn(c, p, sizePx / 24f)
        return BitmapDrawable(ctx.resources, bmp)
    }

    fun gamepad(ctx: Context, px: Int = 64) = makeIcon(ctx, px) { c, p, s ->
        c.drawRoundRect(RectF(2f*s, 7f*s, 22f*s, 18f*s), 5.5f*s, 5.5f*s, p)
        p.color = Color.parseColor("#1E2025")
        c.drawRect(6f*s, 11.5f*s, 10f*s, 13.5f*s, p)
        c.drawRect(7f*s, 10.5f*s, 9f*s, 14.5f*s, p)
        c.drawCircle(15.5f*s, 13.5f*s, 1.3f*s, p)
        c.drawCircle(18.2f*s, 11.2f*s, 1.3f*s, p)
    }

    fun folderPlus(ctx: Context, px: Int = 64) = makeIcon(ctx, px) { c, p, s ->
        val path = Path().apply {
            moveTo(2f*s, 5f*s); lineTo(10f*s, 5f*s); lineTo(12f*s, 7f*s); lineTo(22f*s, 7f*s)
            lineTo(22f*s, 19f*s); lineTo(2f*s, 19f*s); close()
        }
        c.drawPath(path, p)
        p.color = Color.parseColor("#1E2025")
        c.drawRect(11f*s, 10f*s, 13f*s, 16f*s, p)
        c.drawRect(9f*s, 12f*s, 15f*s, 14f*s, p)
    }

    fun trash(ctx: Context, px: Int = 64) = makeIcon(ctx, px) { c, p, s ->
        c.drawRoundRect(RectF(5f*s, 4f*s, 19f*s, 6.5f*s), 1.5f*s, 1.5f*s, p)
        c.drawRect(9f*s, 2.5f*s, 15f*s, 4.5f*s, p)
        c.drawRoundRect(RectF(6.5f*s, 7.5f*s, 17.5f*s, 21f*s), 2f*s, 2f*s, p)
        p.color = Color.parseColor("#1E2025")
        c.drawRect(9.5f*s, 10f*s, 11f*s, 18f*s, p)
        c.drawRect(13f*s, 10f*s, 14.5f*s, 18f*s, p)
    }

    fun cloudDrive(ctx: Context, px: Int = 56) = makeIcon(ctx, px) { c, p, s ->
        c.drawCircle(9f*s, 12f*s, 5f*s, p)
        c.drawCircle(14.5f*s, 11f*s, 5.5f*s, p)
        c.drawCircle(18f*s, 14.5f*s, 4f*s, p)
        c.drawRoundRect(RectF(4f*s, 12f*s, 21f*s, 18.5f*s), 3.5f*s, 3.5f*s, p)
    }

    fun trophy(ctx: Context, px: Int = 56) = makeIcon(ctx, px) { c, p, s ->
        c.drawRoundRect(RectF(7f*s, 4f*s, 17f*s, 13f*s), 3f*s, 3f*s, p)
        c.drawRect(10.8f*s, 13f*s, 13.2f*s, 18f*s, p)
        c.drawRoundRect(RectF(7.5f*s, 18f*s, 16.5f*s, 20.5f*s), 1.5f*s, 1.5f*s, p)
    }

    fun star(ctx: Context, px: Int = 56) = makeIcon(ctx, px) { c, p, s ->
        val path = Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) 9.5f * s else 4.2f * s
            val ang = Math.toRadians((i * 36.0) - 90.0)
            val x = 12f * s + (r * Math.cos(ang)).toFloat()
            val y = 12f * s + (r * Math.sin(ang)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        c.drawPath(path, p)
    }

    fun gear(ctx: Context, px: Int = 54) = makeIcon(ctx, px) { c, p, s ->
        c.drawCircle(12f*s, 12f*s, 7f*s, p)
        for (i in 0 until 8) {
            c.save()
            c.rotate(i * 45f, 12f*s, 12f*s)
            c.drawRoundRect(RectF(10.5f*s, 2.5f*s, 13.5f*s, 6.5f*s), 1f*s, 1f*s, p)
            c.restore()
        }
        p.color = Color.parseColor("#F28BB2")
        c.drawCircle(12f*s, 12f*s, 3.2f*s, p)
    }

    fun updateIcon(ctx: Context, px: Int = 64) = makeIcon(ctx, px) { c, p, s ->
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.6f * s
        c.drawArc(RectF(4.5f*s, 4.5f*s, 19.5f*s, 19.5f*s), -45f, 270f, false, p)
        p.style = Paint.Style.FILL
        val arrow = Path().apply {
            moveTo(18.5f*s, 3.5f*s); lineTo(21f*s, 9.5f*s); lineTo(14.8f*s, 8.8f*s); close()
        }
        c.drawPath(arrow, p)
    }
}
