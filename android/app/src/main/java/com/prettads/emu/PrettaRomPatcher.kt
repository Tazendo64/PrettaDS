package com.prettads.emu

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.ByteArrayOutputStream
import java.io.File

object PrettaRomPatcher {
    fun applyPatch(ctx: Context, romUri: Uri, patchUri: Uri): File? {
        return try {
            val romDoc = DocumentFile.fromSingleUri(ctx, romUri) ?: return null
            val patchDoc = DocumentFile.fromSingleUri(ctx, patchUri) ?: return null
            val romName = romDoc.name ?: "game.gba"
            val patchName = patchDoc.name?.lowercase() ?: return null

            val romBytes = ctx.contentResolver.openInputStream(romUri)?.use { it.readBytes() } ?: return null
            val patchBytes = ctx.contentResolver.openInputStream(patchUri)?.use { it.readBytes() } ?: return null

            val patched = when {
                patchName.endsWith(".ips") -> applyIps(romBytes, patchBytes)
                patchName.endsWith(".ups") -> applyUps(romBytes, patchBytes)
                patchName.endsWith(".bps") -> applyBps(romBytes, patchBytes)
                else -> null
            } ?: return null

            val base = romName.substringBeforeLast(".")
            val ext = romName.substringAfterLast(".", "gba")
            val pTag = patchDoc.name?.substringBeforeLast(".")?.take(18) ?: "Hack"
            val outDir = File(ctx.getExternalFilesDir(null), "patched_roms").apply { mkdirs() }
            val outFile = File(outDir, "${base}_[$pTag].$ext")
            outFile.writeBytes(patched)
            if (outFile.exists() && outFile.length() > 0L) outFile else null
        } catch (_: Exception) { null }
    }

    private fun applyIps(rom: ByteArray, patch: ByteArray): ByteArray? {
        if (patch.size < 8 || String(patch, 0, 5) != "PATCH") return null
        val out = ByteArrayOutputStream()
        out.write(rom)
        var buf = out.toByteArray()
        var pos = 5
        while (pos + 3 <= patch.size) {
            if (patch[pos] == 'E'.code.toByte() && patch[pos + 1] == 'O'.code.toByte() && patch[pos + 2] == 'F'.code.toByte()) break
            val offset = ((patch[pos].toInt() and 0xFF) shl 16) or ((patch[pos + 1].toInt() and 0xFF) shl 8) or (patch[pos + 2].toInt() and 0xFF)
            pos += 3
            if (pos + 2 > patch.size) return null
            val len = ((patch[pos].toInt() and 0xFF) shl 8) or (patch[pos + 1].toInt() and 0xFF)
            pos += 2
            if (len == 0) {
                if (pos + 3 > patch.size) return null
                val rleLen = ((patch[pos].toInt() and 0xFF) shl 8) or (patch[pos + 1].toInt() and 0xFF)
                val valByte = patch[pos + 2]
                pos += 3
                if (offset + rleLen > buf.size) buf = buf.copyOf(offset + rleLen)
                for (i in 0 until rleLen) buf[offset + i] = valByte
            } else {
                if (pos + len > patch.size) return null
                if (offset + len > buf.size) buf = buf.copyOf(offset + len)
                System.arraycopy(patch, pos, buf, offset, len)
                pos += len
            }
        }
        return buf
    }

    private fun readVarInt(data: ByteArray, idxRef: IntArray): Long {
        var res = 0L
        var shift = 1L
        while (idxRef[0] < data.size) {
            val x = data[idxRef[0]++].toLong() and 0xFFL
            res += (x and 0x7FL) * shift
            if ((x and 0x80L) != 0L) break
            shift = shift shl 7
            res += shift
        }
        return res
    }

    private fun applyUps(rom: ByteArray, patch: ByteArray): ByteArray? {
        if (patch.size < 18 || String(patch, 0, 4) != "UPS1") return null
        val idx = intArrayOf(4)
        readVarInt(patch, idx) // src size
        val dstSize = readVarInt(patch, idx).toInt()
        val out = rom.copyOf(dstSize)
        var pos = 0
        val limit = patch.size - 12
        while (idx[0] < limit) {
            val skip = readVarInt(patch, idx).toInt()
            pos += skip
            while (idx[0] < limit) {
                val b = patch[idx[0]++]
                if (b == 0.toByte()) break
                if (pos < out.size) out[pos] = (out[pos].toInt() xor (b.toInt() and 0xFF)).toByte()
                pos++
            }
            pos++
        }
        return out
    }

    private fun applyBps(rom: ByteArray, patch: ByteArray): ByteArray? {
        if (patch.size < 19 || String(patch, 0, 4) != "BPS1") return null
        val idx = intArrayOf(4)
        readVarInt(patch, idx) // src size
        val dstSize = readVarInt(patch, idx).toInt()
        val metaSize = readVarInt(patch, idx).toInt()
        idx[0] += metaSize
        val out = ByteArray(dstSize)
        var outOffset = 0; var srcRel = 0; var dstRel = 0
        val limit = patch.size - 12
        while (idx[0] < limit && outOffset < dstSize) {
            val data = readVarInt(patch, idx)
            val cmd = (data and 3L).toInt()
            val len = ((data shr 2) + 1L).toInt()
            when (cmd) {
                0 -> { for (i in 0 until len) if (outOffset < dstSize) { out[outOffset] = if (outOffset < rom.size) rom[outOffset] else 0; outOffset++ } }
                1 -> { for (i in 0 until len) if (idx[0] < limit && outOffset < dstSize) out[outOffset++] = patch[idx[0]++] }
                2 -> {
                    val d = readVarInt(patch, idx)
                    srcRel += if ((d and 1L) != 0L) -(d shr 1).toInt() else (d shr 1).toInt()
                    for (i in 0 until len) if (outOffset < dstSize) { out[outOffset++] = if (srcRel in rom.indices) rom[srcRel] else 0; srcRel++ }
                }
                3 -> {
                    val d = readVarInt(patch, idx)
                    dstRel += if ((d and 1L) != 0L) -(d shr 1).toInt() else (d shr 1).toInt()
                    for (i in 0 until len) if (outOffset < dstSize) { out[outOffset++] = if (dstRel in out.indices) out[dstRel] else 0; dstRel++ }
                }
            }
        }
        return out
    }
}
