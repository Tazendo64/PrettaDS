package com.prettads.emu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.ImageView
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

object PrettaBoxartFetcher {
    private val pool = Executors.newFixedThreadPool(3)
    private val memCache = mutableMapOf<String, Bitmap>()

    private fun systemFolder(tag: String): String = when (tag.uppercase()) {
        "GBA" -> "Nintendo - Game Boy Advance"
        "3DS" -> "Nintendo - Nintendo 3DS"
        "DSI" -> "Nintendo - Nintendo DSi"
        else -> "Nintendo - Nintendo DS"
    }

    private fun cleanRomTitle(raw: String): String {
        return raw.replace(Regex("\\s*\\([^)]*\\)"), "")
            .replace(Regex("\\s*\\[[^\\]]*\\]"), "")
            .trim()
    }

    fun getCachedBoxart(ctx: Context, title: String, tag: String): Bitmap? {
        val key = "${tag}_$title"
        memCache[key]?.let { return it }
        val dir = File(ctx.cacheDir, "boxarts").apply { mkdirs() }
        val f = File(dir, "${key.replace(Regex("[^a-zA-Z0-9]"), "_")}.png")
        if (f.exists() && f.length() > 500L) {
            BitmapFactory.decodeFile(f.absolutePath)?.let {
                memCache[key] = it
                return it
            }
        }
        return null
    }

    fun fetchAsync(ctx: Context, title: String, tag: String, onLoaded: (Bitmap) -> Unit) {
        getCachedBoxart(ctx, title, tag)?.let { onLoaded(it); return }
        pool.execute {
            try {
                val sys = URLEncoder.encode(systemFolder(tag), "UTF-8").replace("+", "%20")
                val clean = cleanRomTitle(title)
                val candidates = listOf(
                    URLEncoder.encode("$clean (USA)", "UTF-8").replace("+", "%20"),
                    URLEncoder.encode("$clean (Europe)", "UTF-8").replace("+", "%20"),
                    URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
                )
                for (nameEnc in candidates) {
                    val urlStr = "https://thumbnails.libretro.com/$sys/Named_Boxarts/$nameEnc.png"
                    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5000; readTimeout = 5000
                        setRequestProperty("User-Agent", "PrettaDS/5.1")
                    }
                    if (conn.responseCode == 200) {
                        val bytes = conn.inputStream.readBytes()
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bmp != null) {
                            val dir = File(ctx.cacheDir, "boxarts").apply { mkdirs() }
                            val key = "${tag}_$title"
                            val f = File(dir, "${key.replace(Regex("[^a-zA-Z0-9]"), "_")}.png")
                            FileOutputStream(f).use { it.write(bytes) }
                            memCache[key] = bmp
                            onLoaded(bmp)
                            break
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }
}
