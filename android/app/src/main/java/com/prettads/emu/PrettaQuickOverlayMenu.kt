package com.prettads.emu

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.*
import java.io.File
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import kotlin.math.abs

object PrettaQuickOverlayMenu {

    // 1. MOTOR AUDIO-TO-HAPTICS (VIBRACION DINAMICA POR GRAVES EN JUEGOS SIN RUMBLE PAK)
    var audioHapticsEnabled = true
    private var lastHapticMs = 0L

    fun processAudioHaptics(context: Context, pcmSamples: ShortArray) {
        if (!audioHapticsEnabled || pcmSamples.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - lastHapticMs < 110) return

        var peak = 0
        for (i in pcmSamples.indices step 8) {
            val v = abs(pcmSamples[i].toInt())
            if (v > peak) peak = v
        }
        if (peak > 26500) {
            lastHapticMs = now
            @Suppress("DEPRECATION")
            val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(28, 140))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(28)
            }
        }
    }

    // 2. RESPALDO TOTAL EN UN SOLO ARCHIVO PORTABLE (.PRETTA)
    fun exportFullBackupArchive(context: Context): File {
        val root = context.getExternalFilesDir(null) ?: context.filesDir
        val outFile = File(root, "PrettaDS_Backup_${System.currentTimeMillis()}.pretta")
        ZipOutputStream(outFile.outputStream()).use { zos ->
            listOf("saves", "system", "boxart").forEach { folderName ->
                val dir = File(root, folderName)
                if (dir.exists()) {
                    dir.walkTopDown().filter { it.isFile }.forEach { file ->
                        val relPath = file.relativeTo(root).path
                        zos.putNextEntry(ZipEntry(relPath))
                        file.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
        }
        return outFile
    }

    // 3. PANEL FLOTANTE UNIFICADO EN PARTIDA (ACCESO A TODAS LAS FUNCIONES)
    fun showInGameMenu(context: Context, onResumeGame: () -> Unit) {
        val scroll = ScrollView(context)
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 28, 36, 28)
            setBackgroundColor(Color.parseColor("#12161F"))
        }
        scroll.addView(layout)

        fun addSection(title: String) {
            layout.addView(TextView(context).apply {
                text = title
                setTextColor(Color.parseColor("#58A6FF"))
                textSize = 15f
                setPadding(0, 22, 0, 8)
            })
        }

        fun addActionButton(label: String, onClick: () -> Unit) {
            val btn = Button(context).apply {
                text = label
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1F2937"))
                    cornerRadius = 18f
                    setStroke(2, Color.parseColor("#374151"))
                }
                setOnClickListener { onClick() }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 6, 0, 6) }
            layout.addView(btn, lp)
        }

        addSection("VELOCIDAD Y TIEMPO")
        addActionButton("Velocidad Normal (1x)") { PrettaCoreBridge.nativeSetFastForward(1) }
        addActionButton("Avance Rápido (2x)") { PrettaCoreBridge.nativeSetFastForward(2) }
        addActionButton("Turbo Máximo (4x)") { PrettaCoreBridge.nativeSetFastForward(4) }
        addActionButton("Activar Run-Ahead (Cero Input Lag)") { PrettaCoreBridge.nativeSetRunAheadFrames(1) }

        addSection("PANTALLA Y SHADERS HD")
        addActionButton("Alternar Modo Libro 90° (DS)") {
            val next = !PrettaCoreBridge.nativeIsBookMode90()
            PrettaCoreBridge.nativeSetBookMode90(next)
        }
        addActionButton("Resolución 3DS 2x HD") { PrettaCoreBridge.nativeSet3dsResolutionScale(2) }
        addActionButton("Resolución 3DS 3x Full HD") { PrettaCoreBridge.nativeSet3dsResolutionScale(3) }

        addSection("HARDWARE FÍSICO Y CONECTIVIDAD")
        addActionButton("Soplar Micrófono (DS / 3DS)") {
            PrettaCoreBridge.nativeSetMicBlow(true)
            layout.postDelayed({ PrettaCoreBridge.nativeSetMicBlow(false) }, 1200)
        }
        addActionButton("Cerrar / Abrir Tapa (Modo Espera DS)") {
            PrettaCoreBridge.nativeSetLidClosed(true)
            layout.postDelayed({ PrettaCoreBridge.nativeSetLidClosed(false) }, 2500)
        }
        addActionButton("Activar Pantalla Táctil Remota Wi-Fi (:8899)") {
            PrettaCompanionAndTranslator.startWiFiSecondScreen(8899)
            Toast.makeText(context, "Abre http://<IP-Tablet>:8899 en otro móvil", Toast.LENGTH_LONG).show()
        }
        addActionButton("Vibración Dinámica por Audio: ${if (audioHapticsEnabled) "ON" else "OFF"}") {
            audioHapticsEnabled = !audioHapticsEnabled
        }

        addSection("SISTEMA Y RESPALDO")
        addActionButton("Exportar Respaldo Completo (.pretta)") {
            val f = exportFullBackupArchive(context)
            Toast.makeText(context, "Respaldo guardado: ${f.name}", Toast.LENGTH_LONG).show()
        }

        AlertDialog.Builder(context)
            .setTitle("PrettaDS — Centro de Control")
            .setView(scroll)
            .setPositiveButton("Volver al Juego") { d, _ ->
                d.dismiss()
                onResumeGame()
            }
            .setOnCancelListener { onResumeGame() }
            .show()
    }
}
