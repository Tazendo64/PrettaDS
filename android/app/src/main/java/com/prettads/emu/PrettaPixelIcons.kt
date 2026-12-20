package com.prettads.emu

import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.content.res.Resources

object PrettaPixelIcons {
    // Matrices 8x8 de iconos pixel-art dibujados en blanco puro (#FFFFFF)
    private val MATRICES = mapOf(
        "NDS" to arrayOf(
            "01111110",
            "01000010",
            "01111110",
            "00011000",
            "01111110",
            "01000010",
            "01111110",
            "00000000"
        ),
        "DSi" to arrayOf(
            "01111110",
            "01011010",
            "01111110",
            "00011000",
            "01111110",
            "01000010",
            "01111110",
            "00000000"
        ),
        "3DS" to arrayOf(
            "11111111",
            "10000001",
            "11111111",
            "00011000",
            "01111110",
            "01000010",
            "01111110",
            "00000000"
        ),
        "GBA" to arrayOf(
            "00000000",
            "01111110",
            "11011011",
            "10111101",
            "11011011",
            "01111110",
            "00000000",
            "00000000"
        ),
        "STAR" to arrayOf(
            "00011000",
            "00011000",
            "11111111",
            "01111110",
            "00111100",
            "01100110",
            "11000011",
            "00000000"
        ),
        "HOST" to arrayOf(
            "00111100",
            "01000010",
            "10011001",
            "00100100",
            "00011000",
            "00011000",
            "00111100",
            "00000000"
        ),
        "TRASH" to arrayOf(
            "00111100",
            "11111111",
            "01011010",
            "01011010",
            "01011010",
            "01011010",
            "01111110",
            "00000000"
        ),
        "GEAR" to arrayOf(
            "00100100",
            "01111110",
            "11000011",
            "01011010",
            "11000011",
            "01111110",
            "00100100",
            "00000000"
        ),
        "SEARCH" to arrayOf(
            "01111000",
            "10000100",
            "10000100",
            "01111000",
            "00001100",
            "00000110",
            "00000011",
            "00000000"
        )
    )

    fun whiteIcon(res: Resources, key: String, pxSize: Int = 36): Drawable {
        val grid = MATRICES[key] ?: MATRICES["NDS"]!!
        val bmp = Bitmap.createBitmap(pxSize, pxSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL; isAntiAlias = false }
        val cell = pxSize / 8f
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                if (grid[r][c] == '1') {
                    canvas.drawRect(c * cell, r * cell, (c + 1) * cell, (r + 1) * cell, paint)
                }
            }
        }
        return BitmapDrawable(res, bmp).apply { setBounds(0, 0, pxSize, pxSize) }
    }
}
