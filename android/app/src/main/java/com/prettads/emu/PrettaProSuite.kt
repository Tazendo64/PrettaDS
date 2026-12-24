package com.prettads.emu

import android.app.AlertDialog
import android.content.Context
import android.widget.EditText
import android.widget.Toast
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object PrettaProSuite {
    data class VerifiedPolicy(
        var verifiedMode: Boolean = false,
        var antiCheat: Boolean = true,
        var qosEnabled: Boolean = true,
        var maxPacketsPerSec: Int = 60,
        var autoRehost: Boolean = true,
        var crossPlay: Boolean = true,
        var alertsBlocked: Int = 0
    )

    val policy = VerifiedPolicy()

    fun generateVirtualAmiibo(ctx: Context, characterName: String): File {
        val dir = File(PrettaBiosManager.getSystemDir(ctx), "Citra/amiibo").apply { mkdirs() }
        val safeName = characterName.lowercase().replace(" ", "_")
        val out = File(dir, "amiibo_${safeName}.bin")
        val dump = ByteArray(540)
        dump[0] = 0x04
        val hash = characterName.hashCode()
        dump[1] = (hash and 0xFF).toByte()
        dump[2] = ((hash shr 8) and 0xFF).toByte()
        dump[3] = 0xEA.toByte()
        dump[4] = ((hash shr 16) and 0xFF).toByte()
        dump[5] = ((hash shr 24) and 0xFF).toByte()
        dump[6] = 0x48
        dump[12] = 0xE1.toByte(); dump[13] = 0x10; dump[14] = 0x3E; dump[15] = 0x00
        val charId = when (characterName.lowercase()) {
            "mario" -> 0x0000
            "link" -> 0x0100
            "kirby" -> 0x1F00
            "pikachu" -> 0x1900
            "samus" -> 0x0300
            "canela" -> 0x0181
            else -> 0x0000
        }
        dump[0x54] = ((charId shr 8) and 0xFF).toByte()
        dump[0x55] = (charId and 0xFF).toByte()
        out.writeBytes(dump)
        val active = File(PrettaBiosManager.getSystemDir(ctx), "Citra/amiibo_active.bin")
        out.copyTo(active, overwrite = true)
        PrettaCoreBridge.nativeLoadAmiibo(active.absolutePath)
        return out
    }

    fun saveMiiAndRegion(ctx: Context, nickname: String, region: String) {
        val prefs = ctx.getSharedPreferences("pretta_pro_suite", Context.MODE_PRIVATE)
        prefs.edit().putString("mii_nick", nickname).putString("console_region", region).apply()
        PrettaCoreBridge.nativeSetMiiNickname(nickname)
        val miiDir = File(PrettaBiosManager.getSystemDir(ctx), "Citra/nand/data/00000000000000000000000000000000/extdata/00048000/f000000b/user").apply { mkdirs() }
        File(miiDir, "profile_nick.txt").writeText("$nickname|$region")
    }

    fun exportSavesBundle(ctx: Context): File {
        val savesDir = File(ctx.getExternalFilesDir(null), "saves").apply { mkdirs() }
        val dlDir = File(ctx.getExternalFilesDir(null), "exports").apply { mkdirs() }
        val outZip = File(dlDir, "PrettaDS_Saves_Bundle_${System.currentTimeMillis()}.zip")
        ZipOutputStream(outZip.outputStream()).use { zos ->
            savesDir.walkTopDown().filter { it.isFile }.forEach { f ->
                val rel = f.relativeTo(savesDir).path
                zos.putNextEntry(ZipEntry(rel))
                f.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        return outZip
    }

    fun showSuiteDialog(ctx: Context) {
        val items = arrayOf(
            "Comunidades Online (Wiimmfi / Kaeru / Sudomemo / Pretendo)",
            "eShop, SpotPass y StreetPass DLC (DSi / 3DS)",
            "Host Universal AP + Cross-Play DS/DSi/3DS (Failover)",
            "Puente Slot-2 GBA + Exportar Paquete (.sav + .state)",
            "Generar Amiibo Virtual NFC (.bin 540B)",
            "Editor de Perfil Mii y Region",
            "Leyes de Trafico (QoS) y Anti-Cheat (Modo Verificado)",
            "Mandos Bluetooth/USB, Teclado y Consola Real (3DS/DS/DSi)"
        )
        AlertDialog.Builder(ctx)
            .setTitle("PrettaDS Pro Suite")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        val srv = arrayOf(
                            "DS / DSi: Wiimmfi WFC (95.217.77.181)",
                            "DS / DSi: Kaeru WFC (178.62.43.212)",
                            "DSi: Sudomemo Flipnote (104.236.106.125)",
                            "3DS: Pretendo & NetPass (88.198.140.154)",
                            "GBA: Sala Wireless / Netplay (LAN)"
                        )
                        val dns = listOf("95.217.77.181", "178.62.43.212", "104.236.106.125", "88.198.140.154", "127.0.0.1")
                        AlertDialog.Builder(ctx).setTitle("Conectar Comunidad").setItems(srv) { _, i ->
                            PrettaCoreBridge.nativeSetWfcDns(dns[i])
                            Toast.makeText(ctx, "DNS activo: ${srv[i]}", Toast.LENGTH_LONG).show()
                        }.show()
                    }
                    1 -> {
                        val sdmc = File(PrettaBiosManager.getSystemDir(ctx), "Citra/sdmc/SpotPass").apply { mkdirs() }
                        File(sdmc, "spotpass_enabled.flag").writeText("ACTIVE")
                        Toast.makeText(ctx, "eShop / SpotPass / StreetPass listos", Toast.LENGTH_LONG).show()
                    }
                    2 -> {
                        PrettaNetManager.startSession(
                            ctx,
                            PrettaNetManager.RoomConfig(
                                role = PrettaNetManager.NetRole.HOST,
                                verifiedMode = policy.verifiedMode,
                                antiCheat = policy.antiCheat,
                                qosMaxPacketsPerSec = policy.maxPacketsPerSec,
                                autoRehost = policy.autoRehost,
                                crossPlayBridge = policy.crossPlay
                            ),
                            "UNIVERSAL_AP"
                        ) { }
                        Toast.makeText(ctx, "Host Universal AP + Cross-Play activo", Toast.LENGTH_LONG).show()
                    }
                    3 -> {
                        val romsDir = File(ctx.getExternalFilesDir(null), "roms")
                        val gbaList = romsDir.listFiles()?.filter { it.extension.equals("gba", true) } ?: emptyList()
                        if (gbaList.isNotEmpty()) PrettaCoreBridge.nativeSetSlot2Gba(gbaList.first().absolutePath)
                        val zip = exportSavesBundle(ctx)
                        Toast.makeText(ctx, "Slot-2 vinculado y paquete: ${zip.name}", Toast.LENGTH_LONG).show()
                    }
                    4 -> {
                        val chars = arrayOf("Mario", "Link", "Kirby", "Pikachu", "Samus", "Canela")
                        AlertDialog.Builder(ctx).setTitle("Amiibo Virtual NFC (.bin)").setItems(chars) { _, i ->
                            val f = generateVirtualAmiibo(ctx, chars[i])
                            Toast.makeText(ctx, "Amiibo activo: ${f.name}", Toast.LENGTH_SHORT).show()
                        }.show()
                    }
                    5 -> {
                        val et = EditText(ctx).apply { setText("Pretta") }
                        AlertDialog.Builder(ctx).setTitle("Apodo Mii y Perfil").setView(et)
                            .setPositiveButton("Guardar") { _, _ ->
                                saveMiiAndRegion(ctx, et.text.toString().ifBlank { "Pretta" }, "America (USA)")
                                Toast.makeText(ctx, "Perfil Mii guardado", Toast.LENGTH_SHORT).show()
                            }.show()
                    }
                    7 -> PrettaInputManager.showInputConfigDialog(ctx)
                    6 -> {
                        policy.verifiedMode = !policy.verifiedMode
                        Toast.makeText(ctx, "Modo Verificado: ${if (policy.verifiedMode) "ON" else "OFF"}", Toast.LENGTH_LONG).show()
                    }
                }
            }.show()
    }
}
