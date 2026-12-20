package com.prettads.emu

import android.app.Activity
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PrettaSaveManager {
    private fun safeKey(title: String) = title.replace(Regex("[^a-zA-Z0-9]"), "_")

    fun captureCurrentBitmap(): Bitmap? {
        val raw = PrettaCoreBridge.nativeCaptureFrame() ?: return null
        if (raw.size < 3) return null
        val w = raw[0]; val h = raw[1]
        if (w <= 0 || h <= 0 || raw.size < 2 + w * h) return null
        return Bitmap.createBitmap(raw, 2, w, w, h, Bitmap.Config.ARGB_8888)
    }

    fun saveSlot(ctx: Activity, gameTitle: String, slot: Int): Boolean {
        val dir = File(ctx.getExternalFilesDir(null), "saves").apply { mkdirs() }
        val base = "${safeKey(gameTitle)}_slot$slot"
        val stFile = File(dir, "$base.state")
        val ok = PrettaCoreBridge.nativeSaveState(stFile.absolutePath)
        if (ok) {
            captureCurrentBitmap()?.let { bmp ->
                try { FileOutputStream(File(dir, "$base.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) } } catch (_: Exception) {}
            }
            Thread { PrettaCoreBridge.syncSavesToDrive(ctx) }.start()
        }
        return ok
    }

    fun loadSlot(ctx: Activity, gameTitle: String, slot: Int): Boolean {
        val dir = File(ctx.getExternalFilesDir(null), "saves").apply { mkdirs() }
        val stFile = File(dir, "${safeKey(gameTitle)}_slot$slot.state")
        return stFile.exists() && PrettaCoreBridge.nativeLoadState(stFile.absolutePath)
    }

    fun saveScreenshotToGallery(ctx: Activity, gameTitle: String) {
        val bmp = captureCurrentBitmap()
        if (bmp == null) { Toast.makeText(ctx, "No hay fotograma disponible aún", Toast.LENGTH_SHORT).show(); return }
        try {
            val fileName = "PrettaDS_${safeKey(gameTitle)}_${System.currentTimeMillis()}.png"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PrettaDS")
                }
                val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
                if (uri != null) ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } else {
                val picDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "PrettaDS").apply { mkdirs() }
                FileOutputStream(File(picDir, fileName)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            Toast.makeText(ctx, "Captura HD guardada en Pictures/PrettaDS", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(ctx, "Error al guardar captura: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    fun showSlotsDialog(ctx: Activity, gameTitle: String, isSaving: Boolean, onDone: () -> Unit) {
        val dir = File(ctx.getExternalFilesDir(null), "saves").apply { mkdirs() }
        val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        val container = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(36, 20, 36, 12) }

        var dialogRef: AlertDialog? = null
        for (slot in 1..5) {
            val base = "${safeKey(gameTitle)}_slot$slot"
            val stFile = File(dir, "$base.state")
            val pngFile = File(dir, "$base.png")
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(20, 16, 20, 16)
                background = GradientDrawable().apply { cornerRadius = 18f; setColor(Color.parseColor("#252830")) }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 12 }
            }
            val thumb = ImageView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(128, 72)
                setBackgroundColor(Color.parseColor("#181A20"))
                if (pngFile.exists()) setImageBitmap(BitmapFactory.decodeFile(pngFile.absolutePath))
            }
            row.addView(thumb)
            val info = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 0, 0, 0) }
            info.addView(TextView(ctx).apply { text = "Ranura $slot"; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE) })
            info.addView(TextView(ctx).apply {
                text = if (stFile.exists()) sdf.format(Date(stFile.lastModified())) else "Vacía"
                textSize = 12f; setTextColor(Color.parseColor(if (stFile.exists()) "#F28BB2" else "#8A909B"))
            })
            row.addView(info)
            row.setOnClickListener {
cd ~/PrettaDS

cat << 'EOF' > android/app/src/main/java/com/prettads/emu/GamePlayActivity.kt
