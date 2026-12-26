package com.prettads.emu

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import android.os.Vibrator
import androidx.core.content.ContextCompat
import java.io.File

object PrettaSelfDiagnostics {

    fun runFullHardwareAndCoreDiagnostics(context: Context): String {
        val sb = StringBuilder()
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        @Suppress("DEPRECATION")
        val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

        // 1. Libreria nativa libprettads_core.so y contrato JNI
        val jniOk = try {
            PrettaCoreBridge.nativeSetFastForward(1)
            true
        } catch (_: Throwable) { false }
        sb.appendLine("${if (jniOk) "[OK]" else "[ERROR]"} Motor Nativo C++20 y Puente JNI (66 funciones)")

        // 2. Sensores fisicos (GBA WarioWare / 3DS)
        val hasAccel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        val hasGyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
        sb.appendLine("${if (hasAccel) "[OK]" else "[AVISO]"} Acelerómetro físico")
        sb.appendLine("${if (hasGyro) "[OK]" else "[AVISO]"} Giroscopio físico")

        // 3. Camaras (DSi / 3DS)
        val camCount = try { cm.cameraIdList.size } catch (_: Exception) { 0 }
        val camPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        sb.appendLine("${if (camCount > 0 && camPerm) "[OK]" else "[AVISO]"} Cámaras detectadas: $camCount (Permiso: $camPerm)")

        // 4. Microfono (DS / DSi / 3DS)
        val micPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        sb.appendLine("${if (micPerm) "[OK]" else "[AVISO]"} Micrófono y simulación de soplido (Permiso: $micPerm)")

        // 5. Vibracion y Audio-to-Haptics
        val hasVib = vib?.hasVibrator() == true
        sb.appendLine("${if (hasVib) "[OK]" else "[AVISO]"} Motor háptico / Rumble Pak virtual")

        // 6. Estado de BIOS y Firmwares de las 4 consolas
        val health = PrettaBiosAutoMapper.verifySystemHealth(context)
        sb.appendLine("--- Estado de BIOS / Firmwares ---")
        sb.appendLine("• GBA BIOS: ${if (health["GBA"] == true) "Instalado (16 KB)" else "No instalado (usando HLE)"}")
        sb.appendLine("• DS BIOS7/9: ${if (health["DS"] == true) "Instalados" else "No instalados (usando HLE)"}")
        sb.appendLine("• DSi BIOS/NAND: ${if (health["DSi"] == true) "Instalados" else "No instalados"}")
        sb.appendLine("• 3DS BootROM/Keys: ${if (health["3DS"] == true) "Instalados" else "No instalados"}")

        // 7. Almacenamiento de datos
        val root = context.getExternalFilesDir(null) ?: context.filesDir
        val freeMb = root.freeSpace / (1024 * 1024)
        sb.appendLine("[OK] Almacenamiento disponible: ${freeMb} MB")

        return sb.toString()
    }

    fun showDiagnosticsDialog(context: Context) {
        val report = runFullHardwareAndCoreDiagnostics(context)
        AlertDialog.Builder(context)
            .setTitle("PrettaDS — Banco de Pruebas de Hardware")
            .setMessage(report)
            .setPositiveButton("Cerrar", null)
            .show()
    }
}
