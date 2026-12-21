package com.prettads.emu

import android.app.Activity
import android.app.ProgressDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object PrettaUpdater {
    private const val API_URL = "https://api.github.com/repos/Tazendo64/PrettaDS/releases"

    fun checkForUpdates(activity: Activity, silent: Boolean = false) {
        Thread {
            try {
                val conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "PrettaDS-Android/3.8")
                    connectTimeout = 10000
                    readTimeout = 10000
                }
                val code = conn.responseCode
                if (code != 200) {
                    if (!silent) activity.runOnUiThread {
                        Toast.makeText(activity, "GitHub respondió código $code. Verifica tu conexión.", Toast.LENGTH_LONG).show()
                    }
                    return@Thread
                }
                val arr = JSONArray(conn.inputStream.bufferedReader().readText())
                if (arr.length() == 0) {
                    if (!silent) activity.runOnUiThread {
                        Toast.makeText(activity, "Aún no hay releases publicadas.", Toast.LENGTH_SHORT).show()
                    }
                    return@Thread
                }
                val latest = arr.getJSONObject(0)
                val latestTag = latest.optString("tag_name", "").removePrefix("v").trim()
                val bodyNotes = latest.optString("body", "Mejoras en PrettaDS.")
                val assets = latest.optJSONArray("assets")
                var apkUrl = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        if (a.optString("name", "").endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url", "")
                            break
                        }
                    }
                }

                val currentVer = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: "3.6.2"
                val hasNew = latestTag.isNotEmpty() && latestTag != currentVer && apkUrl.isNotEmpty()

                activity.runOnUiThread {
                    if (hasNew) {
                        AlertDialog.Builder(activity)
                            .setTitle("Actualización disponible: v$latestTag")
                            .setMessage("Instalada: v$currentVer\nDisponible: v$latestTag\n\n$bodyNotes")
                            .setPositiveButton("Descargar e Instalar") { _, _ ->
                                downloadAndInstall(activity, apkUrl, latestTag)
                            }
                            .setNegativeButton("Después", null)
                            .show()
                    } else if (!silent) {
                        Toast.makeText(activity, "Ya tienes la última versión (v$currentVer)", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                if (!silent) activity.runOnUiThread {
                    Toast.makeText(activity, "Error de red: ${e.localizedMessage ?: "sin internet"}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun downloadAndInstall(activity: Activity, urlStr: String, version: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(activity, "Activa 'Instalar apps desconocidas' para PrettaDS y vuelve a pulsar", Toast.LENGTH_LONG).show()
            activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}")))
            return
        }

        val dlg = ProgressDialog(activity).apply {
            setTitle("Descargando PrettaDS v$version")
            setMessage("Conectando con GitHub Releases...")
            setCancelable(false)
            show()
        }

        Thread {
            try {
                val outFile = File(activity.cacheDir, "PrettaDS-v$version.apk")
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "PrettaDS-Android/3.8")
                }
                conn.inputStream.use { inp ->
                    FileOutputStream(outFile).use { fos -> inp.copyTo(fos) }
                }
                val apkUri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", outFile)
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                activity.runOnUiThread {
                    dlg.dismiss()
                    activity.startActivity(installIntent)
                }
            } catch (e: Exception) {
                activity.runOnUiThread {
                    dlg.dismiss()
                    Toast.makeText(activity, "Fallo al descargar: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
}
