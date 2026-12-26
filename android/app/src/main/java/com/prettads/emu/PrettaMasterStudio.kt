package com.prettads.emu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

object PrettaMasterStudio {

    // 1. INYECTOR DE CODIGOS QR Y TARJETAS RA (PNG/JPG -> CAMARA VIRTUAL 3DS / DSi)
    fun injectImageToVirtualCamera(context: Context, imageUri: Uri): Boolean {
        return try {
            val rawBmp = context.contentResolver.openInputStream(imageUri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: return false
            // Escalar a resolucion VGA exacta (640x480) de DSi y 3DS
            val vgaBmp = Bitmap.createScaledBitmap(rawBmp, 640, 480, true)
            val pixels = IntArray(640 * 480)
            vgaBmp.getPixels(pixels, 0, 640, 0, 0, 640, 480)
            PrettaCoreBridge.nativePushVirtualCameraFrame(pixels, 640, 480)
            if (vgaBmp != rawBmp) vgaBmp.recycle()
            rawBmp.recycle()
            true
        } catch (_: Exception) {
            false
        }
    }

    // 2. SISTEMA DE TURBO AUTO-FIRE Y MACROS DE BOTONES
    private val turboButtons = mutableSetOf<Int>()
    private var frameCounter = 0

    fun setButtonTurbo(buttonId: Int, enabled: Boolean) {
        if (enabled) turboButtons.add(buttonId) else turboButtons.remove(buttonId)
    }

    fun computeTurboMask(baseMask: Int): Int {
        frameCounter++
        var mask = baseMask
        val pulseOn = (frameCounter % 4) < 2 // 15 pulsaciones por segundo a 60 FPS
        for (btn in turboButtons) {
            mask = if (pulseOn) (mask or (1 shl btn)) else (mask and (1 shl btn).inv())
        }
        return mask
    }

    // 3. GRABADOR INTERNO DE VIDEO MP4 LIMPIO (SIN BOTONES TACTILES)
    private var muxer: MediaMuxer? = null
    private var encoder: MediaCodec? = null
    private var videoTrackIndex = -1
    private val isRecording = AtomicBoolean(false)
    private var recFrameIndex = 0L

    fun startCleanRecording(outputMp4: File, width: Int = 800, height: Int = 480): Boolean {
        if (isRecording.get()) return false
        return try {
            val fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 60)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            muxer = MediaMuxer(outputMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            videoTrackIndex = -1
            recFrameIndex = 0L
            isRecording.set(true)
            true
        } catch (_: Exception) {
            stopCleanRecording()
            false
        }
    }

    fun stopCleanRecording() {
        if (!isRecording.getAndSet(false)) return
        try {
            encoder?.stop()
            encoder?.release()
            if (videoTrackIndex >= 0) muxer?.stop()
            muxer?.release()
        } catch (_: Exception) {}
        encoder = null
        muxer = null
    }

    fun isRecordingActive(): Boolean = isRecording.get()
}
