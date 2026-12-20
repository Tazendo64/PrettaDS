package com.prettads.emu

import android.app.Activity
import android.graphics.Color
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.Socket

object PrettaSaveTransfer {
    fun showTransferDialog(activity: Activity, romTitle: String, fileName: String, consoleTag: String) {
        val savDir = File(activity.getExternalFilesDir(null), "saves").apply { mkdirs() }
        val baseName = fileName.substringBeforeLast(".")
        val savFile = File(savDir, "$baseName.sav")

        val opts = arrayOf(
            "SINCRONIZAR CON SD VIRTUAL DSi / 3DS (SERVICIO CONSOLA)",
            "ENVIAR PARTIDA (.SAV) A OTRO DISPOSITIVO POR IP / LAN",
            "IMPORTAR PARTIDA RECIBIDA DESDE CARPETA DE TRANSFERENCIA",
            "ACTIVAR ENLACE INALAMBRICO / DNS PARA TRANSFERENCIA IN-GAME"
        )

        AlertDialog.Builder(activity)
            .setTitle("TRANSFERIR PARTIDA // $romTitle")
            .setItems(opts) { _, which ->
                when (which) {
                    0 -> {
                        if (!savFile.exists()) {
                            Toast.makeText(activity, "NO SE ENCONTRO ARCHIVO .SAV PARA ESTE JUEGO", Toast.LENGTH_LONG).show()
                            return@setItems
                        }
                        val sysDir = PrettaBiosManager.getSystemDir(activity)
                        val dsiSdDir = File(sysDir, "dsi_sd_saves").apply { mkdirs() }
                        val citraSdDir = File(sysDir, "Citra/sdmc/Nintendo 3DS/PrettaTransfer").apply { mkdirs() }
                        savFile.copyTo(File(dsiSdDir, savFile.name), overwrite = true)
                        savFile.copyTo(File(citraSdDir, savFile.name), overwrite = true)
                        Toast.makeText(activity, "PARTIDA SINCRONIZADA CON SD VIRTUAL DE DSi Y 3DS", Toast.LENGTH_LONG).show()
                    }
                    1 -> {
                        if (!savFile.exists()) {
                            Toast.makeText(activity, "GUARDA PRIMERO EN EL JUEGO PARA GENERAR EL .SAV", Toast.LENGTH_LONG).show()
                            return@setItems
                        }
                        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 20, 44, 8) }
                        box.addView(TextView(activity).apply {
                            text = "INTRODUCE LA IP DEL DISPOSITIVO RECEPTOR PRETTADS (PUERTO 8080):"
                            setTextColor(Color.LTGRAY); textSize = 11.5f; PrettaUiKit.applyPixelStyle(this, false)
                        })
                        val ipEt = EditText(activity).apply {
                            hint = "192.168.1.50"
                            setTextColor(Color.WHITE); PrettaUiKit.applyPixelStyle(this, false)
                        }
                        box.addView(ipEt)
                        AlertDialog.Builder(activity)
                            .setTitle("ENVIAR PARTIDA POR RED LOCAL")
                            .setView(box)
                            .setPositiveButton("ENVIAR AHORA") { _, _ ->
                                val targetIp = ipEt.text.toString().trim()
                                if (targetIp.isNotEmpty()) {
                                    Thread {
                                        try {
                                            Socket(targetIp, 8080).use { sock ->
                                                val bytes = savFile.readBytes()
                                                val hdr = "POST /upload/${savFile.name} HTTP/1.1\r\nHost: $targetIp\r\nContent-Length: ${bytes.size}\r\n\r\n".toByteArray()
                                                sock.getOutputStream().write(hdr)
                                                sock.getOutputStream().write(bytes)
                                                sock.getOutputStream().flush()
                                            }
                                            activity.runOnUiThread {
                                                Toast.makeText(activity, "PARTIDA ENVIADA A $targetIp", Toast.LENGTH_LONG).show()
                                            }
                                        } catch (e: Exception) {
                                            activity.runOnUiThread {
                                                Toast.makeText(activity, "ERROR DE CONEXION CON $targetIp (ACTIVA SERVIDOR HOST EN EL DESTINO)", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }.start()
                                }
                            }
                            .setNegativeButton("CANCELAR", null)
                            .show()
                    }
                    2 -> {
                        val sysDir = PrettaBiosManager.getSystemDir(activity)
                        val candidates = listOf(
                            File(sysDir, "dsi_sd_saves/$baseName.sav"),
                            File(sysDir, "Citra/sdmc/Nintendo 3DS/PrettaTransfer/$baseName.sav")
                        )
                        val found = candidates.firstOrNull { it.exists() && it.length() > 0L }
                        if (found != null) {
                            found.copyTo(savFile, overwrite = true)
                            Toast.makeText(activity, "PARTIDA IMPORTADA DESDE SD VIRTUAL DE CONSOLA", Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(activity, "NO HAY PARTIDA PENDIENTE EN LA SD VIRTUAL", Toast.LENGTH_LONG).show()
                        }
                    }
                    3 -> PrettaMultiplayer.showMultiplayerDialog(activity, consoleTag, romTitle)
                }
            }
            .setNegativeButton("CERRAR", null)
            .show()
    }
}
