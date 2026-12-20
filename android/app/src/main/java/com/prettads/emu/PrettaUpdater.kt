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
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object PrettaUpdater {
    private const val API_URL = "https://github.com"

    fun checkForUpdates(activity: Activity, silent: Boolean = false) {
        Thread {
            try {
                val conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "PrettaDS-Updater")
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                if (conn.responseCode != 200) {
                    if (!silent) activity.runOnUiThread {
                        Toast.makeText(activity, "No se pudo conectar con GitHub Releases", Toast.LENGTH_SHORT).show()
                    }
                    return@Thread
                }
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val latestTag = json.optString("tag_name", "").removePrefix("v")
                val bodyNotes = json.optString("body", "Mejoras de rendimiento y estabilidad.")
                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val name = a.optString("name", "")
                        if (name.endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", "")
                            break
                        }
                    }
                }

                val currentVer = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: "3.5.0"
                val hasNew = latestTag.isNotEmpty() && latestTag != currentVer && apkUrl.isNotEmpty()

                activity.runOnUiThread {
                    if (hasNew) {
                        AlertDialog.Builder(activity)
                            .setTitle("Nueva actualización disponible: v$latestTag")
                            .setMessage("Versión instalada: v$currentVer\nNueva versión: v$latestTag\n\n$bodyNotes")
                            .setPositiveButton("Descargar e Instalar") { _, _ ->
                                downloadAndInstall(activity, apkUrl, latestTag)
                            }
                            .setNegativeButton("Más tarde", null)
                            .show()
                    } else if (!silent) {
                        Toast.makeText(activity, "Ya tienes la última versión (v$currentVer)", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (_: Exception) {
                if (!silent) activity.runOnUiThread {
                    Toast.makeText(activity, "Error al buscar actualizaciones", Toast.LENGTH_SHORT).show()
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
            setTitle("Actualizando PrettaDS a v$version")
            setMessage("Descargando paquete desde GitHub...")
            setCancelable(false)
            show()
        }

        Thread {
            try {
                val outFile = File(activity.cacheDir, "PrettaDS-v$version.apk")
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "PrettaDS-Updater")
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
            } catch (_: Exception) {
                activity.runOnUiThread {
                    dlg.dismiss()
                    Toast.makeText(activity, "Error durante la descarga", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }
}
