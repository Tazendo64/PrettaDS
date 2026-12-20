package com.prettads.emu

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.net.wifi.WifiManager
import android.text.format.Formatter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.ServerSocket

object PrettaProTools {
    private var wifiServerRunning = false
    private var serverSock: ServerSocket? = null

    fun showCheatsDatabaseDialog(activity: Activity, gameKey: String, onDone: () -> Unit) {
        val dir = File(activity.getExternalFilesDir(null), "cheats").apply { mkdirs() }
        val chtFile = File(dir, "$gameKey.cht")
        val items = mutableListOf<Pair<String, String>>()
        if (chtFile.exists()) {
            chtFile.readLines().forEach { line ->
                val parts = line.split("|", limit = 2)
                if (parts.size == 2) items.add(parts[0].trim() to parts[1].trim())
            }
        }
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 20, 44, 12) }
        val checks = mutableListOf<Pair<CheckBox, String>>()

        if (items.isEmpty()) {
            box.addView(TextView(activity).apply {
                text = "Aún no hay trucos guardados para este juego.\nPulsa '+ Nuevo Truco' para añadir códigos Action Replay / GameShark."
                setTextColor(Color.LTGRAY); textSize = 13f
            })
        } else {
            for ((name, code) in items) {
                val cb = CheckBox(activity).apply {
                    text = name
                    setTextColor(Color.WHITE)
                    isChecked = PrettaStore.getBool(activity, "cht_on_${gameKey}_$name", false)
                }
                checks.add(cb to code)
                box.addView(cb)
            }
        }

        AlertDialog.Builder(activity)
            .setTitle("Base de Datos de Trucos (.cht)")
            .setView(box)
            .setPositiveButton("Aplicar Seleccionados") { _, _ ->
                val activeCodes = mutableListOf<String>()
                for ((cb, code) in checks) {
                    PrettaStore.setBool(activity, "cht_on_${gameKey}_${cb.text}", cb.isChecked)
                    if (cb.isChecked) activeCodes.add(code)
                }
                if (activeCodes.isNotEmpty()) {
                    PrettaCoreBridge.nativeApplyCheat(activeCodes.joinToString("+"))
                    Toast.makeText(activity, "${activeCodes.size} truco(s) activados", Toast.LENGTH_SHORT).show()
                }
                onDone()
            }
            .setNeutralButton("+ Nuevo Truco") { _, _ ->
                val addBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 20, 44, 8) }
                val nameEt = EditText(activity).apply { hint = "Nombre (ej. Dinero Infinito / Master Ball)" }
                val codeEt = EditText(activity).apply { hint = "Código hexadecimal (ej. 94000130 FFFB0000)" }
                addBox.addView(nameEt); addBox.addView(codeEt)
                AlertDialog.Builder(activity).setTitle("Guardar Truco en .cht").setView(addBox).setPositiveButton("Guardar") { _, _ ->
                    val n = nameEt.text.toString().trim().ifEmpty { "Truco ${items.size + 1}" }
                    val c = codeEt.text.toString().trim()
                    if (c.isNotEmpty()) {
                        chtFile.appendText("$n|$c\n")
                        Toast.makeText(activity, "Truco guardado en $gameKey.cht", Toast.LENGTH_SHORT).show()
                    }
                    onDone()
                }.setNegativeButton("Cancelar") { _, _ -> onDone() }.show()
            }
            .setNegativeButton("Cerrar") { _, _ -> onDone() }
            .show()
    }

    fun startWifiTransferServer(activity: Activity) {
        val wm = activity.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        @Suppress("DEPRECATION")
        val ip = wm?.connectionInfo?.ipAddress?.let { Formatter.formatIpAddress(it) } ?: "192.168.1.X"
        try { androidx.core.content.ContextCompat.startForegroundService(activity, android.content.Intent(activity, PrettaHostService::class.java)) } catch (_: Exception) {}
        if (!wifiServerRunning) {
            wifiServerRunning = true
            Thread {
                try {
                    serverSock = ServerSocket(8080)
                    while (wifiServerRunning) {
                        val client = serverSock?.accept() ?: break
                        Thread {
                            try {
                                val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                                val reqLine = reader.readLine() ?: ""
                                val out = client.getOutputStream()
                                val savDir = File(activity.getExternalFilesDir(null), "saves").apply { mkdirs() }
                                if (reqLine.startsWith("POST /upload/")) {
                                    val fname = reqLine.removePrefix("POST /upload/").substringBefore(" ")
                                    var contentLen = 0
                                    var hLine = reader.readLine()
                                    while (!hLine.isNullOrEmpty()) {
                                        if (hLine.lowercase().startsWith("content-length:")) {
                                            contentLen = hLine.substringAfter(":").trim().toIntOrNull() ?: 0
                                        }
                                        hLine = reader.readLine()
                                    }
                                    if (contentLen > 0 && fname.isNotEmpty()) {
                                        val charBuf = CharArray(contentLen)
                                        var readTotal = 0
                                        while (readTotal < contentLen) {
                                            val r = reader.read(charBuf, readTotal, contentLen - readTotal)
                                            if (r <= 0) break
                                            readTotal += r
                                        }
                                        File(savDir, fname).writeBytes(String(charBuf, 0, readTotal).toByteArray(Charsets.ISO_8859_1))
                                    }
                                    out.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nOK".toByteArray())
                                } else if (reqLine.startsWith("GET /sav/")) {
                                    val fname = reqLine.removePrefix("GET /sav/").substringBefore(" ")
                                    val target = File(savDir, fname)
                                    if (target.exists()) {
                                        val bytes = target.readBytes()
                                        out.write("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: ${bytes.size}\r\n\r\n".toByteArray())
                                        out.write(bytes)
                                    }
                                } else {
                                    val links = savDir.listFiles()?.joinToString("<br>") {
                                        "<a href='/sav/${it.name}' style='color:#F28BB2'>Descargar ${it.name} (${it.length() / 1024} KB)</a>"
                                    } ?: "Sin partidas aún"
                                    val html = "<html><body style='background:#181A20;color:#fff;font-family:sans-serif;padding:24px'><h2>PrettaDS Wi-Fi Transfer</h2><p>Partidas disponibles en tu tablet:</p>$links</body></html>"
                                    val hb = html.toByteArray()
                                    out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${hb.size}\r\n\r\n".toByteArray())
                                    out.write(hb)
                                }
                                out.flush(); client.close()
                            } catch (_: Exception) {}
                        }.start()
                    }
                } catch (_: Exception) { wifiServerRunning = false }
            }.start()
        }

        AlertDialog.Builder(activity)
            .setTitle("Transferencia Wi-Fi Local (Tablet ↔ PC)")
            .setMessage("Servidor activo en tu red Wi-Fi.\n\nAbre en el navegador de tu PC:\nhttp://$ip:8080\n\nDesde ahí puedes descargar directamente tus archivos .sav y estados guardados sin cables.")
            .setPositiveButton("Mantener Activo", null)
            .setNegativeButton("Detener Servidor") { _, _ ->
                wifiServerRunning = false
                try { activity.stopService(android.content.Intent(activity, PrettaHostService::class.java)); serverSock?.close() } catch (_: Exception) {}
                Toast.makeText(activity, "Servidor Wi-Fi detenido", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    fun showAchievementPopup(activity: Activity, title: String, points: Int) {
        val user = PrettaStore.getStr(activity, "ra_user", "")
        if (user.isEmpty()) return
        activity.runOnUiThread {
            Toast.makeText(activity, " RetroAchievements ($user): $title (+$points pts)", Toast.LENGTH_LONG).show()
        }
    }
}
