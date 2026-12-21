package com.prettads.emu

import android.content.Context
import android.net.Uri
import android.view.Surface
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileOutputStream

object PrettaCoreBridge {
    init { System.loadLibrary("prettads_core") }

    external fun nativeGlInit()
    external fun nativeGlResize(w: Int, h: Int)
    external fun nativeGlDraw()
    external fun nativeSetShaderMode(mode: Int)
    external fun nativeSetRunAhead(frames: Int)
    external fun nativeSetSwapScreens(sw: Boolean)
    external fun nativeSetCustomTextures(en: Boolean)
    external fun nativeSetBezelTheme(b: Int)
    external fun nativeCaptureFrame(): IntArray?
    external fun nativeRewindStep(): Boolean

    external fun nativeSetSurface(surface: Surface?)
    external fun nativeLoadGame(corePath: String, romPath: String, sysDir: String, saveDir: String): Boolean
    external fun nativeStepFrame()
    external fun nativeSetButton(retroId: Int, pressed: Boolean)
    external fun nativeSetAnalog(x: Int, y: Int)
    external fun nativeSetTouch(x: Int, y: Int, pressed: Boolean)
    external fun nativeSaveState(path: String): Boolean
    external fun nativeLoadState(path: String): Boolean
    external fun nativeApplyCheat(code: String)
    external fun nativeDrainAudio(): ShortArray?
    external fun nativeGetSampleRate(): Int
    external fun nativeGetAudioFill(): Int
    external fun nativeUnload()
    external fun nativeGetLastError(): String
    external fun nativeConsumeRumble(): Int
    external fun nativeSetMuted(muted: Boolean)
    external fun nativeSetScreenLayout(layout: String)
    external fun nativeSetConsoleMode(mode: String)
    external fun nativeSetLidClosed(closed: Boolean)
    external fun nativeSetMicBlow(blowing: Boolean)
    external fun nativeSetMicLevel(amp: Int)
    external fun nativeSetSolarLevel(level: Int)
    external fun nativeSetDualSlotGba(gbaPath: String)
    external fun nativeSetNetworkConfig(dnsIp: String)

    fun resolveCoreSo(ctx: Context, consoleTag: String): String {
        val baseName = when (consoleTag.uppercase()) {
            "GBA" -> "mgba_libretro_android.so"
            "3DS" -> "citra_libretro_android.so"
            else -> "melonds_libretro_android.so"
        }
        val extCores = File(ctx.getExternalFilesDir(null), "cores")
        for (cand in listOf(File(extCores, baseName), File(extCores, "lib$baseName"), File(ctx.applicationInfo.nativeLibraryDir, "lib$baseName"))) {
            if (cand.exists() && cand.length() > 10000L) return cand.absolutePath
        }
        return ""
    }

    fun prepareLocalRom(ctx: Context, uriStr: String, consoleTag: String): File? {
        PrettaBiosManager.syncFromCommonFolders(ctx)
        if (uriStr.startsWith("BIOS_BOOT")) return File("BIOS_BOOT_MODE")
        if (uriStr.startsWith("file://")) { val f = File(android.net.Uri.parse(uriStr).path ?: ""); if (f.exists() && f.length() > 0L) return f }
        
        
        return try {
            val uri = Uri.parse(uriStr)
            val cacheRomDir = File(ctx.cacheDir, "active_rom").apply { mkdirs() }
            if (uri.scheme == "file") {
                val f = File(uri.path ?: return null)
                if (f.exists() && f.length() > 0L) return f
            }
            val doc = DocumentFile.fromSingleUri(ctx, uri)
            val ext = when (consoleTag.uppercase()) { "GBA" -> ".gba"; "3DS" -> ".3ds"; "DSI" -> ".dsi"; else -> ".nds" }
            val name = doc?.name ?: "game_run$ext"
            val out = File(cacheRomDir, name)
            val expectedLen = doc?.length() ?: -1L
            if (!out.exists() || out.length() == 0L || (expectedLen > 0L && out.length() != expectedLen)) {
                ctx.contentResolver.openInputStream(uri)?.use { inp -> FileOutputStream(out).use { fos -> inp.copyTo(fos, 262144) } }
            }
            if (name.lowercase().endsWith(".zip") && out.exists()) {
                java.util.zip.ZipInputStream(out.inputStream()).use { zis ->
                    var ze = zis.nextEntry
                    while (ze != null) {
                        val zn = ze.name.lowercase()
                        if (!ze.isDirectory && (zn.endsWith(".nds") || zn.endsWith(".dsi") || zn.endsWith(".gba") || zn.endsWith(".3ds") || zn.endsWith(".cci") || zn.endsWith(".cxi"))) {
                            val extracted = File(cacheRomDir, File(ze.name).name)
                            FileOutputStream(extracted).use { fos -> zis.copyTo(fos, 262144) }
                            if (extracted.exists() && extracted.length() > 0L) return extracted
                        }
                        zis.closeEntry(); ze = zis.nextEntry
                    }
                }
            }
            if (name.lowercase().endsWith(".7z") && out.exists()) {
                val ex7 = PrettaRomInspector.tryExtract7z(out, cacheRomDir)
                if (ex7 != null) return ex7
            }
            if (out.exists() && out.length() > 0L) out else null
        } catch (_: Exception) { null }
    }

    fun syncSavesToDrive(ctx: Context) {
        val driveUriStr = PrettaStore.getStr(ctx, "drive_saves_uri", "")
        if (driveUriStr.isEmpty() || !PrettaStore.getBool(ctx, "auto_cloud_sync", true)) return
        try {
            val tree = DocumentFile.fromTreeUri(ctx, Uri.parse(driveUriStr)) ?: return
            val savDir = File(ctx.getExternalFilesDir(null), "saves")
            savDir.listFiles()?.forEach { f ->
                if (f.isFile && (f.name.endsWith(".sav") || f.name.endsWith(".state"))) {
                    val target = tree.findFile(f.name) ?: tree.createFile("application/octet-stream", f.name)
                    if (target != null) {
                        ctx.contentResolver.openOutputStream(target.uri, "wt")?.use { out -> f.inputStream().use { inp -> inp.copyTo(out) } }
                    }
                }
            }
        } catch (_: Exception) {}
    }
}
