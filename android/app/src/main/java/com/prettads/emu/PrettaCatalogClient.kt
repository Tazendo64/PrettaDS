package com.prettads.emu

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.net.Uri
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object PrettaCatalogClient {
    const val DEFAULT_PORTAL_URL = "https://prettads.is-a.dev"

    fun configureCatalogUrl(activity: Activity, onSaved: () -> Unit = {}) {
        val cur = PrettaStore.getStr(activity, "custom_catalog_url", DEFAULT_PORTAL_URL)
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 20, 44, 8) }
        box.addView(TextView(activity).apply {
            text = "URL DEL PORTAL WEB PRETTADS (EJ. HTTP://192.168.100.8:8090 O HTTPS://...):"
            textSize = 11f; setTextColor(Color.LTGRAY); PrettaUiKit.applyPixelStyle(this, false)
        })
        val et = EditText(activity).apply {
            hint = DEFAULT_PORTAL_URL
            setText(cur); setTextColor(Color.WHITE); PrettaUiKit.applyPixelStyle(this, false)
        }
        box.addView(et)
        AlertDialog.Builder(activity)
            .setTitle("SERVIDOR PORTAL WEB")
            .setView(box)
            .setPositiveButton("GUARDAR Y ABRIR") { _, _ ->
                val u = et.text.toString().trim().removeSuffix("/catalog.json")
                PrettaStore.setStr(activity, "custom_catalog_url", if (u.isEmpty()) DEFAULT_PORTAL_URL else u)
                onSaved()
                openCatalogBrowser(activity)
            }
            .setNegativeButton("CANCELAR", null)
            .show()
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun openCatalogBrowser(activity: Activity) {
        val portalUrl = PrettaStore.getStr(activity, "custom_catalog_url", DEFAULT_PORTAL_URL).removeSuffix("/catalog.json")

        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(PrettaUiKit.BG_DEEP))
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (activity.resources.displayMetrics.heightPixels * 0.82f).toInt())
        }

        val topRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(18, 12, 18, 12)
        }
        topRow.addView(TextView(activity).apply {
            text = "PORTAL WEB // $portalUrl"
            textSize = 11f; PrettaUiKit.applyPixelStyle(this, true); setTextColor(Color.parseColor(PrettaUiKit.HONEY_LIGHT))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val cfgBtn = TextView(activity).apply {
            text = "CAMBIAR URL"; textSize = 10.5f; PrettaUiKit.applyPixelStyle(this, true)
            setTextColor(Color.parseColor("#12100C")); setPadding(18, 10, 18, 10)
            background = PrettaUiKit.accentPillDrawable(12f)
        }
        topRow.addView(cfgBtn)
        container.addView(topRow)

        val webView = WebView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (activity.resources.displayMetrics.heightPixels * 0.72f).toInt())
            setBackgroundColor(Color.parseColor(PrettaUiKit.BG_DEEP))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webChromeClient = WebChromeClient()
            webViewClient = WebViewClient()
            setDownloadListener { url, _, contentDisposition, _, _ ->
                val rawName = contentDisposition?.substringAfter("filename=", "")?.trim('"')
                    ?.ifEmpty { Uri.parse(url).lastPathSegment } ?: "juego_descargado.zip"
                downloadToLibrary(activity, url, Uri.decode(rawName))
            }
            loadUrl(portalUrl)
        }
        container.addView(webView)

        val dlg = AlertDialog.Builder(activity)
            .setView(container)
            .setNegativeButton("CERRAR PORTAL", null)
            .create()

        cfgBtn.setOnClickListener {
            dlg.dismiss()
            configureCatalogUrl(activity)
        }
        dlg.show()
    }

    private fun downloadToLibrary(activity: Activity, fileUrl: String, fileName: String) {
        Toast.makeText(activity, "DESCARGANDO $fileName...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val romsDir = File(activity.getExternalFilesDir(null), "roms").apply { mkdirs() }
                val dest = File(romsDir, fileName)
                val conn = (URL(fileUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000; readTimeout = 30000
                }
                conn.inputStream.use { inp -> FileOutputStream(dest).use { out -> inp.copyTo(out, 262144) } }
                val fUri = Uri.fromFile(dest).toString()
                val cTag = PrettaStore.normalizeConsole("", fileName); val added = PrettaStore.importAndExtractUri(activity, fUri, cTag)
                activity.runOnUiThread {
                    Toast.makeText(activity, if (added > 0) "LISTO EN BIBLIOTECA: $fileName" else "DESCARGADO: $fileName", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                activity.runOnUiThread {
                    Toast.makeText(activity, "ERROR DE DESCARGA: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
}
