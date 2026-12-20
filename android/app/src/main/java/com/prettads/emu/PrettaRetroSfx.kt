package com.prettads.emu

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import kotlin.math.sin

object PrettaRetroSfx {
    fun playClick(ctx: Context, highPitch: Boolean = false) {
        if (!PrettaStore.getBool(ctx, "ui_sfx_en", true)) return
        Thread {
            try {
                val rate = 22050
                val samples = rate / 28 // ~35ms blip chiptune
                val buf = ShortArray(samples)
                val freq = if (highPitch) 880.0 else 587.33
                for (i in 0 until samples) {
                    val env = 1.0 - (i.toDouble() / samples)
                    val sq = if (sin(2.0 * Math.PI * freq * i / rate) >= 0) 1.0 else -1.0
                    buf[i] = (sq * env * 3200.0).toInt().toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(buf.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(buf, 0, buf.size)
                track.play()
                Thread.sleep(45L)
                track.release()
            } catch (_: Exception) {}
        }.start()
    }

    fun showGamerCard(activity: Activity) {
        playClick(activity, true)
        val totalGames = PrettaStore.games.size
        val ndsCount = PrettaStore.games.count { it.consoleTag == "NDS" }
        val dsiCount = PrettaStore.games.count { it.consoleTag == "DSi" }
        val n3dsCount = PrettaStore.games.count { it.consoleTag == "3DS" }
        val gbaCount = PrettaStore.games.count { it.consoleTag == "GBA" }
        val favCount = PrettaStore.games.count { it.isFavorite }

        var totalMins = 0
        for (g in PrettaStore.games) {
            totalMins += PrettaStore.getInt(activity, "playtime_${g.fileName}", 0)
        }
        val hrsStr = String.format("%.1f HORAS (%d MIN)", totalMins / 60f, totalMins)

        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(PrettaUiKit.BG_DEEP))
            setPadding(44, 28, 44, 24)
        }
        fun statLine(k: String, v: String) {
            box.addView(TextView(activity).apply {
                text = "$k: $v"
                textSize = 12f
                PrettaUiKit.applyPixelStyle(this, true)
                setTextColor(Color.WHITE)
                setPadding(0, 6, 0, 6)
            })
        }
        statLine("TIEMPO TOTAL JUGADO", hrsStr)
        statLine("BIBLIOTECA TOTAL", "$totalGames ROM(S)")
        statLine("DESGLOSE", "DS:$ndsCount // DSi:$dsiCount // 3DS:$n3dsCount // GBA:$gbaCount")
        statLine("FAVORITOS MARCADOS", "$favCount JUEGO(S)")
        statLine("MOTOR GRAFICO", "OPENGL ES 3.0 + RUN-AHEAD")

        AlertDialog.Builder(activity)
            .setTitle("PRETTADS // GAMER CARD")
            .setView(box)
            .setPositiveButton("CERRAR", null)
            .show()
    }
}
