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
    external fun nativeSet3dScale(scale: Int)
    external fun nativeSetMiiProfile(nick: String, region: Int)
    external fun nativeSetSolarLevel(level: Int)
    external fun nativeSetMicBlow(active: Boolean)
    external fun nativeSetSdCardEnabled(enabled: Boolean)
    external fun nativePushRewindSnapshot()
    external fun nativePopRewindSnapshot(): Boolean
    external fun nativeSetCpuClockPercent(percent: Int)
    external fun nativeSetSlot2Gba(gbaPath: String? = null)
    external fun nativeHotSwapSlot2(gbaPath: String? = null): Boolean
    external fun nativeGetSlot2GbaPath(): String
    external fun nativeGetDetectedHdProfile(): String
    external fun nativeInstall3dsCia(corePath: String, ciaPath: String, sysDir: String, saveDir: String): Boolean
    external fun nativeSetMiiNickname(nick: String)
    external fun nativeSetCameraMode(mode: Int)
    external fun nativeLoadAmiibo(binPath: String): Boolean
    external fun nativeSetWfcDns(dns: String)
    external fun nativeSetPadMask(mask: Int)
    external fun nativeTouch(pressed: Boolean, x: Float, y: Float)
    external fun nativeLoadGame(corePath: String, romPath: String, sysDir: String, saveDir: String): Boolean
    external fun nativeStepFrame()
    external fun nativeSetButton(retroId: Int, pressed: Boolean)
    external fun nativeSetAnalog(x: Int, y: Int)
    external fun nativeSetCStick(x: Int, y: Int)
    external fun nativeUpdateSensors(ax: Float, ay: Float, az: Float, gx: Float, gy: Float, gz: Float)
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
    external fun nativeSetMicLevel(amp: Int)
    external fun nativeSetDualSlotGba(gbaPath: String)
    external fun nativeJoin3dsRoom(host: String, port: Int, nick: String, roomId: String): String
    external fun nativeLeave3dsRoom()
    external fun nativeDiscoverLan3ds(): String
    external fun nativeSetNetworkConfig(dnsIp: String)
    external fun nativeSetGbaSolarLevel(level: Int)
    external fun nativeSetGbaRtcEnabled(enabled: Boolean)
    external fun nativeSetGbaLcdFilter(filterId: Int)
    external fun nativeSetFastForwardSpeed(speed: Int)
    external fun nativeSet3dsResolutionScale(scale: Int)
    external fun nativeSet3dsStereoDepth(depth: Int)
    external fun nativePress3dsHome()

    fun resolveCoreSo(ctx: Context, consoleTag: String): String {
        val baseNames = when (consoleTag.uppercase()) {
            "GBA" -> listOf("mgba_libretro_android.so")
            "3DS" -> listOf("citra_libretro_android.so")
            else -> listOf("melondsds_libretro_android.so", "melonds_libretro_android.so")
        }
        val nativeDir = File(ctx.applicationInfo.nativeLibraryDir)
        val extCores = File(ctx.getExternalFilesDir(null), "cores")
        for (baseName in baseNames) {
            for (c in listOf(File(nativeDir, "lib$baseName"), File(nativeDir, baseName))) { if (c.exists() && c.length() > 10000L) return c.absolutePath }
            for (cand in listOf(File(extCores, baseName), File(extCores, "lib$baseName"))) {
                if (cand.exists() && cand.length() > 10000L) return cand.absolutePath
            }
        }
        return ""
    }

        fun prepareLocalRom(ctx: Context, uriStr: String, consoleTag: String): File? {
        if (uriStr.startsWith("BIOS_BOOT")) return File(uriStr)
        if (uriStr.startsWith("file://")) {
            val f = File(android.net.Uri.parse(uriStr).path ?: "")
            if (f.exists() && f.length() > 0L) return f
        }
        val directFile = File(uriStr)
        if (directFile.exists() && directFile.length() > 0L) return directFile
        return try {
            val uri = android.net.Uri.parse(uriStr)
            val doc = DocumentFile.fromSingleUri(ctx, uri)
            val rawName = doc?.name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "game_run.bin"
            val ext = rawName.substringAfterLast('.', "").lowercase().let {
                if (it.isNotEmpty()) it else when (consoleTag.uppercase()) {
                    "GBA" -> "gba"; "3DS" -> "3ds"; "DSI" -> "dsi"; else -> "nds"
                }
            }
            val safeName = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_").let {
                if (it.contains('.')) it else "$it.$ext"
            }
            val outDir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "roms").apply { mkdirs() }
            val sysRoot = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "system").apply { mkdirs() }
            listOf("Citra/nand", "Citra/sdmc", "Citra/sysdata", "Citra/config", "melonDS", "mGBA").forEach { File(sysRoot, it).mkdirs() }
            val outFile = File(outDir, safeName)
            if (outFile.exists() && outFile.length() > 0L) return outFile
            ctx.contentResolver.openInputStream(uri)?.use { inp ->
                outFile.outputStream().use { out -> inp.copyTo(out) }
            }
            if (outFile.exists() && outFile.length() > 0L && safeName.endsWith(".zip", ignoreCase = true)) {
                java.util.zip.ZipInputStream(outFile.inputStream()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val en = entry.name.substringAfterLast('/')
                        val el = en.lowercase()
                        if (!entry.isDirectory && (el.endsWith(".gba") || el.endsWith(".3ds") || el.endsWith(".cci") || el.endsWith(".cxi") || el.endsWith(".3dsx") || el.endsWith(".nds") || el.endsWith(".dsi"))) {
                            val extFile = File(outDir, en.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
                            if (!extFile.exists() || extFile.length() == 0L) extFile.outputStream().use { out -> zis.copyTo(out) }
                            if (extFile.exists() && extFile.length() > 0L) return extFile
                        }
                        entry = zis.nextEntry
                    }
                }
            }
            if (outFile.exists() && outFile.length() > 0L) outFile else null
        } catch (_: Exception) {
            null
        }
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
    external fun nativeStartUniversalHost(port: Int): String
    external fun nativeHost3dsRoom(port: Int, roomName: String): String
    external fun nativeSetMultiplayerMode(mode: Int)
    external fun nativeSetAudioLatency(ms: Int)
    external fun nativeSetMultiplayerOptions(autoPort: Boolean, delayFrames: Int)
    external fun nativeSetConsoleProfile(nickname: String, region: Int)
    external fun nativeSetVerifiedOnline(enabled: Boolean)
    external fun nativeSetFastForward(mult: Int)
    external fun nativeSetBookMode90(enabled: Boolean)
    external fun nativeIsBookMode90(): Boolean
    external fun nativeSetRunAheadFrames(frames: Int)
    external fun nativePushVirtualCameraFrame(rgba: IntArray, w: Int, h: Int)
    external fun nativeSetCheat(index: Int, enabled: Boolean, code: String)
    external fun nativeClearAllCheats()
}
