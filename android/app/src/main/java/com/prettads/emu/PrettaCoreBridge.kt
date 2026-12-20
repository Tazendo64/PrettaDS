package com.prettads.emu

import android.content.Context
import android.net.Uri
import android.view.Surface
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileOutputStream

object PrettaCoreBridge {
    init {
        System.loadLibrary("prettads_core")
    }

    external fun nativeSetSurface(surface: Surface?)
    external fun nativeLoadGame(corePath: String, romPath: String, sysDir: String, saveDir: String): Boolean
    external fun nativeStepFrame()
    external fun nativeSetButton(retroId: Int, pressed: Boolean)
    external fun nativeSetTouch(x: Int, y: Int, pressed: Boolean)
    external fun nativeUnload()
    external fun nativeGetLastError(): String

    fun resolveCoreSo(ctx: Context, consoleTag: String): String {
        val libDir = ctx.applicationInfo.nativeLibraryDir
        val soName = when (consoleTag.uppercase()) {
            "GBA" -> "libmgba_libretro_android.so"
            "3DS" -> "libcitra_libretro_android.so"
            else -> "libmelonds_libretro_android.so" // DS y DSi
        }
        return "$libDir/$soName"
    }

    fun prepareLocalRom(ctx: Context, uriStr: String, consoleTag: String): File? {
        PrettaBiosManager.syncFromCommonFolders(ctx)
        if (uriStr == "BIOS_BOOT") return File(PrettaBiosManager.getSystemDir(ctx), "firmware.bin")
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
            ctx.contentResolver.openInputStream(uri)?.use { inp ->
                FileOutputStream(out).use { fos -> inp.copyTo(fos) }
            }
            if (out.exists() && out.length() > 0L) out else null
        } catch (_: Exception) {
            null
        }
    }
}
