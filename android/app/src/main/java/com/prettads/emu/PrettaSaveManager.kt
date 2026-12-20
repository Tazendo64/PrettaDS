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
package com.prettads.emu

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class GamePlayActivity : AppCompatActivity() {
    @Volatile private var running = false
    @Volatile private var paused = false
    private var emuThread: Thread? = null
    private var fastForward = false
    private var editLayoutMode = false
    private var currentRomTitle = "PrettaDS"
    private var padLayerRef: FrameLayout? = null
    private var touchVisible = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra("rom_title") ?: "PrettaDS Game"
        val tag = intent.getStringExtra("rom_tag") ?: "NDS"
        val uriStr = intent.getStringExtra("rom_uri") ?: ""
        val slot2Uri = intent.getStringExtra("slot2_uri") ?: ""
        currentRomTitle = title

        if (uriStr.isEmpty()) {
            Toast.makeText(this, "Error al cargar ROM, por favor seleccione un archivo válido", Toast.LENGTH_LONG).show()
            finish(); return
        }
        showAnimatedLoadingSplash(title, tag, uriStr, slot2Uri)
    }

    private fun showAnimatedLoadingSplash(title: String, tag: String, uriStr: String, slot2Uri: String) {
        val hex = when (tag) { "3DS" -> "#F27328"; "GBA" -> "#735AE1"; "DSi" -> "#35A7FF"; else -> "#2D9BEB" }
        val root = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0D0F14")) }
        val bannerBmp = PrettaRomBanner.getIcon(this, uriStr)

        val bgArtwork = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; alpha = 0.20f
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            addView(ImageView(this@GamePlayActivity).apply {
                if (bannerBmp != null) setImageBitmap(bannerBmp) else setImageResource(R.drawable.ic_launcher)
                layoutParams = LinearLayout.LayoutParams(420, 420)
            })
            addView(TextView(this@GamePlayActivity).apply { text = title.uppercase(); textSize = 38f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor(hex)); gravity = Gravity.CENTER })
        }
        root.addView(bgArtwork)

        val bannerBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(44, 34, 52, 34)
            background = GradientDrawable().apply { cornerRadius = 26f; setColor(Color.parseColor("#CC1A1D24")); setStroke(3, Color.parseColor("#E59A3C")) }
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            translationX = -140f; alpha = 0f
        }
        bannerBox.addView(TextView(this).apply {
            text = if (bannerBmp != null) "" else tag; textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = if (bannerBmp != null) BitmapDrawable(resources, bannerBmp) else GradientDrawable().apply { cornerRadius = 24f; setColor(Color.parseColor(hex)) }
            layoutParams = LinearLayout.LayoutParams(132, 132)
        })

        val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 0, 0, 0) }
        textCol.addView(TextView(this).apply { text = title; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#F28BB2")) })
        val loadingRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 4, 0, 6) }
        loadingRow.addView(TextView(this).apply { text = "LOADING "; textSize = 26f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE) })
        val dots = List(3) { idx -> TextView(this).apply { text = "● "; textSize = 16f; setTextColor(Color.parseColor(if (idx == 1) "#F28BB2" else "#E59A3C")) }.also { loadingRow.addView(it) } }
        textCol.addView(loadingRow)
        val statusDataTv = TextView(this).apply { text = "Iniciando GPU OpenGL ES 3.0 + Audio OpenSL ES..."; textSize = 13f; setTextColor(Color.parseColor("#9AA0AB")) }
        textCol.addView(statusDataTv); bannerBox.addView(textCol); root.addView(bannerBox); setContentView(root)

        bannerBox.animate().translationX(0f).alpha(1f).setDuration(420L).setInterpolator(DecelerateInterpolator()).start()
        dots.forEachIndexed { idx, dotView ->
            ObjectAnimator.ofFloat(dotView, "translationY", 0f, -12f, 0f).apply { duration = 600L; startDelay = (idx * 140).toLong(); repeatCount = ValueAnimator.INFINITE; start() }
        }

        Thread {
            val romFile = PrettaCoreBridge.prepareLocalRom(this, uriStr, tag)
            val s2File = if (slot2Uri.isNotEmpty()) PrettaCoreBridge.prepareLocalRom(this, slot2Uri, "GBA") else null
            val coreSo = PrettaCoreBridge.resolveCoreSo(this, tag)
            val sysDir = File(getExternalFilesDir(null), "system").apply { mkdirs() }.absolutePath
            val savDir = File(getExternalFilesDir(null), "saves").apply { mkdirs() }.absolutePath
            PrettaCoreBridge.nativeSetDualSlotGba(s2File?.absolutePath ?: "")
            PrettaCoreBridge.nativeSetScreenLayout("Left/Right")
            PrettaCoreBridge.nativeSetShaderMode(PrettaStore.getInt(this, "shader_idx", 0))
            PrettaCoreBridge.nativeSetMuted(!PrettaStore.getBool(this, "sound_en", true))
            val loaded = if (romFile != null) PrettaCoreBridge.nativeLoadGame(coreSo, romFile.absolutePath, sysDir, savDir) else false

            Handler(Looper.getMainLooper()).postDelayed({
                if (!loaded) {
                    Toast.makeText(this, "Error al cargar ROM, por favor seleccione un archivo válido", Toast.LENGTH_LONG).show()
                    finish()
                } else {
                    bannerBox.animate().translationX(120f).alpha(0f).setDuration(200L).withEndAction { showGameScreen(title, tag) }.start()
                }
            }, 450L)
        }.start()
    }
