package com.prettads.emu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object PrettaRomBanner {
    private val cache = mutableMapOf<String, Bitmap?>()

    fun getIcon(ctx: Context, uriStr: String): Bitmap? {
        if (cache.containsKey(uriStr)) return cache[uriStr]
        val bmp = extractNdsIcon(ctx, uriStr)
        cache[uriStr] = bmp
        return bmp
    }

    private fun extractNdsIcon(ctx: Context, uriStr: String): Bitmap? {
        return try {
            val uri = Uri.parse(uriStr)
            val bytes = if (uri.scheme == "file") {
                val f = java.io.File(uri.path ?: return null)
                if (!f.exists() || f.length() < 0x240) return null
                RandomAccessFile(f, "r").use { raf ->
                    val hdr = ByteArray(0x70)
                    raf.readFully(hdr)
                    val off = ByteBuffer.wrap(hdr, 0x68, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    if (off <= 0 || off + 0x240 > f.length()) return null
                    raf.seek(off.toLong())
                    ByteArray(0x240).also { raf.readFully(it) }
                }
            } else {
                ctx.contentResolver.openInputStream(uri)?.use { inp ->
                    val all = inp.readBytes()
                    if (all.size < 0x240) return null
                    val off = ByteBuffer.wrap(all, 0x68, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    if (off <= 0 || off + 0x240 > all.size) return null
                    all.copyOfRange(off, off + 0x240)
                } ?: return null
            }

            val pal = IntArray(16)
            val bb = ByteBuffer.wrap(bytes, 0x220, 32).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until 16) {
                val c = bb.short.toInt() and 0xFFFF
                val r = (c and 0x1F) * 255 / 31
                val g = ((c shr 5) and 0x1F) * 255 / 31
                val b = ((c shr 10) and 0x1F) * 255 / 31
                pal[i] = if (i == 0) Color.TRANSPARENT else Color.rgb(r, g, b)
            }

            val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            var idx = 0x20
            for (ty in 0 until 4) {
                for (tx in 0 until 4) {
                    for (py in 0 until 8) {
                        for (px in 0 until 4) {
                            val b = bytes[idx++].toInt() and 0xFF
                            bmp.setPixel(tx * 8 + px * 2, ty * 8 + py, pal[b and 0x0F])
                            bmp.setPixel(tx * 8 + px * 2 + 1, ty * 8 + py, pal[(b shr 4) and 0x0F])
                        }
                    }
                }
            }
            Bitmap.createScaledBitmap(bmp, 128, 128, false)
        } catch (_: Exception) { null }
    }
}
