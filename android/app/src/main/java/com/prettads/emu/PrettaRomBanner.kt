package com.prettads.emu

import android.content.Context
import android.graphics.*
import android.net.Uri
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

object PrettaRomBanner {
    private val cache = HashMap<String, Bitmap>()

    fun getIcon(ctx: Context, uriStr: String, consoleTag: String = ""): Bitmap? {
        cache[uriStr]?.let { return it }
        val bmp = try {
            val lower = uriStr.lowercase()
            when {
                consoleTag.equals("NDS", true) || consoleTag.equals("DSi", true) || lower.endsWith(".nds") || lower.endsWith(".dsi") ->
                    decodeNdsIcon(ctx, uriStr)
                consoleTag.equals("3DS", true) || lower.endsWith(".3ds") || lower.endsWith(".cci") || lower.endsWith(".cxi") ->
                    makeConsoleEmblem("3DS", "#D9383A", "#F5EFE6")
                consoleTag.equals("GBA", true) || lower.endsWith(".gba") || lower.endsWith(".agb") ->
                    makeConsoleEmblem("GBA", "#5B4B8A", "#E3A83B")
                else -> decodeNdsIcon(ctx, uriStr) ?: makeConsoleEmblem("ROM", "#E3A83B", "#161412")
            }
        } catch (_: Exception) {
            null
        }
        if (bmp != null) cache[uriStr] = bmp
        return bmp
    }

    private fun openStream(ctx: Context, uriStr: String): InputStream? {
        return if (uriStr.startsWith("file://")) {
            java.io.File(Uri.parse(uriStr).path ?: "").inputStream()
        } else if (uriStr.startsWith("/")) {
            java.io.File(uriStr).inputStream()
        } else {
            ctx.contentResolver.openInputStream(Uri.parse(uriStr))
        }
    }

    private fun decodeNdsIcon(ctx: Context, uriStr: String): Bitmap? {
        openStream(ctx, uriStr)?.use { inp ->
            val hdr = ByteArray(0x80)
            var read = 0
            while (read < hdr.size) {
                val r = inp.read(hdr, read, hdr.size - read)
                if (r <= 0) break
                read += r
            }
            if (read < 0x6C) return null
            val bannerOff = ByteBuffer.wrap(hdr, 0x68, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong()
            if (bannerOff <= 0x80 || bannerOff > 512L * 1024L * 1024L) return null
            var toSkip = bannerOff - read
            while (toSkip > 0) {
                val s = inp.skip(toSkip)
                if (s <= 0) break
                toSkip -= s
            }
            val banner = ByteArray(0x240)
            var bRead = 0
            while (bRead < banner.size) {
                val r = inp.read(banner, bRead, banner.size - bRead)
                if (r <= 0) break
                bRead += r
            }
            if (bRead < 0x240) return null

            val pal = IntArray(16)
            val bb = ByteBuffer.wrap(banner, 0x220, 32).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until 16) {
                val rgb555 = bb.short.toInt() and 0xFFFF
                if (i == 0) {
                    pal[i] = Color.TRANSPARENT
                } else {
                    val r = ((rgb555 and 0x1F) * 255) / 31
                    val g = (((rgb555 shr 5) and 0x1F) * 255) / 31
                    val b = (((rgb555 shr 10) and 0x1F) * 255) / 31
                    pal[i] = Color.rgb(r, g, b)
                }
            }

            val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            var srcIdx = 0x20
            for (ty in 0 until 4) {
                for (tx in 0 until 4) {
                    for (py in 0 until 8) {
                        for (px in 0 until 8 step 2) {
                            val bVal = banner[srcIdx++].toInt() and 0xFF
                            bmp.setPixel(tx * 8 + px, ty * 8 + py, pal[bVal and 0x0F])
                            bmp.setPixel(tx * 8 + px + 1, ty * 8 + py, pal[(bVal shr 4) and 0x0F])
                        }
                    }
                }
            }
            return Bitmap.createScaledBitmap(bmp, 96, 96, false)
        }
        return null
    }

    private fun makeConsoleEmblem(label: String, bgHex: String, fgHex: String): Bitmap {
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.parseColor(bgHex)
        c.drawRoundRect(RectF(4f, 4f, 92f, 92f), 18f, 18f, p)
        p.color = Color.parseColor(fgHex)
        p.textSize = 26f
        p.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        p.textAlign = Paint.Align.CENTER
        c.drawText(label, 48f, 57f, p)
        return bmp
    }
}
