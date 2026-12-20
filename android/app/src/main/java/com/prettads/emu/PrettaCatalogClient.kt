package com.prettads.emu

import android.app.Activity
import android.graphics.Color
import android.net.Uri
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object PrettaCatalogClient {
    data class RemoteRom(val title: String, val file: String, val console: String, val url: String)

    fun configureCatalogUrl(activity: Activity, onSaved: () -> Unit = {}) {
        val cur = PrettaStore.getStr(activity, "custom_catalog_url", "")
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 20, 44, 8) }
        box.addView(TextView(activity).apply {
            text = "URL DEL ARCHIVO CATALOG.JSON (SERVIDOR HOMEBREW / PRIVADO):"
            textSize = 11f; setTextColor(Color.LTGRAY); PrettaUiKit.applyPixelStyle(this, false)
        })
        val et = EditText(activity).apply {
            hint = "https://tu-servidor.com"
            setText(cur); setTextColor(Color.WHITE); PrettaUiKit.applyPixelStyle(this, false)
        }
        box.addView(et)
        AlertDialog.Builder(activity)
            .setTitle("CONFIGURAR SERVIDOR DE CATALOGO")
            .setView(box)
            .setPositiveButton("GUARDAR Y ABRIR") { _, _ ->
                val u = et.text.toString().trim()
                PrettaStore.setStr(activity, "custom_catalog_url", u)
                onSaved()
                if (u.isNotEmpty()) openCatalogBrowser(activity)
            }
            .setNegativeButton("CANCELAR", null)
            .show()
    }

    fun openCatalogBrowser(activity: Activity) {
        val catUrl = PrettaStore.getStr(activity, "custom_catalog_url", "")
        if (catUrl.isEmpty()) {
            configureCatalogUrl(activity)
            return
        }
        Toast.makeText(activity, "CONECTANDO CON EL SERVIDOR...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val conn = (URL(catUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000; readTimeout = 8000
                }
                val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(jsonText)
                val items = mutableListOf<RemoteRom>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    items.add(RemoteRom(
                        o.optString("title", "ROM ${i + 1}"),
                        o.optString("file", "game_${i + 1}.nds"),
                        o.optString("console", "NDS").uppercase(),
                        o.optString("url", "")
                    ))
                }
                activity.runOnUiThread {
                    if (items.isEmpty()) {
                        Toast.makeText(activity, "EL CATALOGO ESTA VACIO", Toast.LENGTH_SHORT).show()
                        return@runOnUiThread
                    }
                    val labels = items.map { "[${it.console}] ${it.title}" }.toTypedArray()
                    AlertDialog.Builder(activity)
                        .setTitle("CATALOGO REMOTO (${items.size})")
                        .setItems(labels) { _, idx -> downloadRemoteRom(activity, items[idx]) }
                        .setNeutralButton("CAMBIAR URL") { _, _ -> configureCatalogUrl(activity) }
                        .setNegativeButton("CERRAR", null)
                        .show()
                }
            } catch (e: Exception) {
                activity.runOnUiThread {
                    Toast.makeText(activity, "ERROR AL LEER CATALOG.JSON: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun downloadRemoteRom(activity: Activity, item: RemoteRom) {
        if (item.url.isEmpty()) return
        Toast.makeText(activity, "DESCARGANDO ${item.title}...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val romsDir = File(activity.getExternalFilesDir(null), "roms").apply { mkdirs() }
                val dest = File(romsDir, item.file)
                val conn = (URL(item.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12000; readTimeout = 20000
                }
                conn.inputStream.use { inp -> FileOutputStream(dest).use { out -> inp.copyTo(out, 262144) } }
                val fUri = Uri.fromFile(dest).toString()
                val added = PrettaStore.importAndExtractUri(activity, fUri, item.console)
                activity.runOnUiThread {
                    Toast.makeText(activity, if (added > 0) "LISTO EN BIBLIOTECA: ${item.title}" else "DESCARGA COMPLETADA", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                activity.runOnUiThread {
                    Toast.makeText(activity, "FALLO LA DESCARGA: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
}
