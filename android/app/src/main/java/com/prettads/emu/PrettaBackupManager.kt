package com.prettads.emu

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object PrettaBackupManager {
    private val FOLDERS = listOf("saves", "cheats", "system", "cores")

    fun exportFullBackup(ctx: Context, targetUri: Uri): Int {
        var count = 0
        try {
            val baseDir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
            ctx.contentResolver.openOutputStream(targetUri)?.use { rawOut ->
                ZipOutputStream(rawOut).use { zos ->
                    for (sub in FOLDERS) {
                        val dir = File(baseDir, sub)
                        if (!dir.exists()) continue
                        dir.walkTopDown().filter { it.isFile }.forEach { f ->
                            val rel = "$sub/${f.relativeTo(dir).path}"
                            zos.putNextEntry(ZipEntry(rel))
                            FileInputStream(f).use { it.copyTo(zos) }
                            zos.closeEntry()
                            count++
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        return count
    }

    // Genera respaldo portable .pretta (partida .sav + trucos .cht + metadatos en un archivo)
    fun exportPortablePrettaFile(ctx: Context, gameBaseName: String): File? {
        return try {
            val baseDir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
            val outDir = File(baseDir, "backups").apply { mkdirs() }
            val outFile = File(outDir, "${gameBaseName}.pretta")
            ZipOutputStream(FileOutputStream(outFile)).use { zos ->
                val manifest = "format=PRETTA_PORTABLE_V1\ngame=$gameBaseName\ntimestamp=${System.currentTimeMillis()}\n".toByteArray()
                zos.putNextEntry(ZipEntry("manifest.ini"))
                zos.write(manifest)
                zos.closeEntry()

                listOf("saves", "cheats").forEach { sub ->
                    val dir = File(baseDir, sub)
                    if (dir.exists()) {
                        dir.listFiles()?.filter { it.isFile && it.nameWithoutExtension.equals(gameBaseName, ignoreCase = true) }?.forEach { f ->
                            zos.putNextEntry(ZipEntry("$sub/${f.name}"))
                            FileInputStream(f).use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                }
            }
            outFile
        } catch (_: Exception) { null }
    }

    fun restoreFullBackup(ctx: Context, sourceUri: Uri): Int {
        var count = 0
        try {
            val baseDir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
            ctx.contentResolver.openInputStream(sourceUri)?.use { rawIn ->
                ZipInputStream(rawIn).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && !entry.name.contains("..")) {
                            val outFile = File(baseDir, entry.name)
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { zis.copyTo(it) }
                            count++
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        } catch (_: Exception) {}
        return count
    }
}
