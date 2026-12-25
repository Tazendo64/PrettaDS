package com.prettads.emu

import android.app.AlertDialog
import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.Toast
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.NetworkInterface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

object PrettaInputManager {
    const val BIT_B = 1 shl 0; const val BIT_Y = 1 shl 1; const val BIT_SELECT = 1 shl 2; const val BIT_START = 1 shl 3
    const val BIT_UP = 1 shl 4; const val BIT_DOWN = 1 shl 5; const val BIT_LEFT = 1 shl 6; const val BIT_RIGHT = 1 shl 7
    const val BIT_A = 1 shl 8; const val BIT_X = 1 shl 9; const val BIT_L = 1 shl 10; const val BIT_R = 1 shl 11
    private val buttonNames = listOf("A", "B", "X", "Y", "L", "R", "START", "SELECT", "ARRIBA", "ABAJO", "IZQUIERDA", "DERECHA")
    private val buttonBits = listOf(BIT_A, BIT_B, BIT_X, BIT_Y, BIT_L, BIT_R, BIT_START, BIT_SELECT, BIT_UP, BIT_DOWN, BIT_LEFT, BIT_RIGHT)
    private val defaultKeys = mapOf("A" to KeyEvent.KEYCODE_BUTTON_A, "B" to KeyEvent.KEYCODE_BUTTON_B, "X" to KeyEvent.KEYCODE_BUTTON_X, "Y" to KeyEvent.KEYCODE_BUTTON_Y, "L" to KeyEvent.KEYCODE_BUTTON_L1, "R" to KeyEvent.KEYCODE_BUTTON_R1, "START" to KeyEvent.KEYCODE_BUTTON_START, "SELECT" to KeyEvent.KEYCODE_BUTTON_SELECT, "ARRIBA" to KeyEvent.KEYCODE_DPAD_UP, "ABAJO" to KeyEvent.KEYCODE_DPAD_DOWN, "IZQUIERDA" to KeyEvent.KEYCODE_DPAD_LEFT, "DERECHA" to KeyEvent.KEYCODE_DPAD_RIGHT)
    private val kbFallback = mapOf(KeyEvent.KEYCODE_Z to BIT_B, KeyEvent.KEYCODE_X to BIT_A, KeyEvent.KEYCODE_A to BIT_Y, KeyEvent.KEYCODE_S to BIT_X, KeyEvent.KEYCODE_Q to BIT_L, KeyEvent.KEYCODE_W to BIT_R, KeyEvent.KEYCODE_ENTER to BIT_START, KeyEvent.KEYCODE_SPACE to BIT_SELECT, KeyEvent.KEYCODE_DPAD_UP to BIT_UP, KeyEvent.KEYCODE_DPAD_DOWN to BIT_DOWN, KeyEvent.KEYCODE_DPAD_LEFT to BIT_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT to BIT_RIGHT)
    @Volatile var hwMask = 0; @Volatile var wifiMask = 0
    private val wifiRunning = AtomicBoolean(false); private var t3ds: Thread? = null; private var tds: Thread? = null

    fun getLocalIpAddress(): String = try {
        NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .firstOrNull { !it.isLoopbackAddress && it.hostAddress?.contains(':') == false }?.hostAddress ?: "127.0.0.1"
    } catch (_: Exception) { "127.0.0.1" }

    fun getMappedKey(ctx: Context, b: String) = ctx.getSharedPreferences("pretta_input_map", Context.MODE_PRIVATE).getInt("key_$b", defaultKeys[b] ?: 0)
    fun saveMappedKey(ctx: Context, b: String, code: Int) = ctx.getSharedPreferences("pretta_input_map", Context.MODE_PRIVATE).edit().putInt("key_$b", code).apply()

    fun handleKeyEvent(ctx: Context, ev: KeyEvent): Boolean {
        val c = ev.keyCode
        if (c == KeyEvent.KEYCODE_BACK || c == KeyEvent.KEYCODE_VOLUME_UP || c == KeyEvent.KEYCODE_VOLUME_DOWN) return false
        var bit = 0
        for (i in buttonNames.indices) if (getMappedKey(ctx, buttonNames[i]) == c) bit = bit or buttonBits[i]
        if (bit == 0) bit = kbFallback[c] ?: 0
        if (bit == 0) return false
        hwMask = if (ev.action == KeyEvent.ACTION_DOWN) (hwMask or bit) else if (ev.action == KeyEvent.ACTION_UP) (hwMask and bit.inv()) else hwMask
        pushMask(); return true
    }

    fun handleGenericMotion(ev: MotionEvent): Boolean {
        if ((ev.source and InputDevice.SOURCE_JOYSTICK) == 0 && (ev.source and InputDevice.SOURCE_GAMEPAD) == 0) return false
        val hx = ev.getAxisValue(MotionEvent.AXIS_HAT_X); val hy = ev.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val ax = if (kotlin.math.abs(hx) > 0.3f) hx else ev.getAxisValue(MotionEvent.AXIS_X)
        val ay = if (kotlin.math.abs(hy) > 0.3f) hy else ev.getAxisValue(MotionEvent.AXIS_Y)
        var m = hwMask and (BIT_UP or BIT_DOWN or BIT_LEFT or BIT_RIGHT).inv()
        if (ax < -0.4f) m = m or BIT_LEFT; if (ax > 0.4f) m = m or BIT_RIGHT
        if (ay < -0.4f) m = m or BIT_UP; if (ay > 0.4f) m = m or BIT_DOWN
        hwMask = m; pushMask(); return true
    }
    @JvmStatic fun getLiveMask(): Int = hwMask or wifiMask
    @JvmStatic fun resetHwMask() { hwMask = 0; pushMask() }
    private fun pushMask() { try { PrettaCoreBridge.nativeSetPadMask(hwMask or wifiMask) } catch (_: Throwable) {} }

    private fun decodeKeys(k: Int): Int {
        var m = 0
        if ((k and 1) != 0) m = m or BIT_A; if ((k and 2) != 0) m = m or BIT_B; if ((k and 4) != 0) m = m or BIT_SELECT; if ((k and 8) != 0) m = m or BIT_START
        if ((k and 16) != 0) m = m or BIT_RIGHT; if ((k and 32) != 0) m = m or BIT_LEFT; if ((k and 64) != 0) m = m or BIT_UP; if ((k and 128) != 0) m = m or BIT_DOWN
        if ((k and 256) != 0) m = m or BIT_R; if ((k and 512) != 0) m = m or BIT_L; if ((k and 1024) != 0) m = m or BIT_X; if ((k and 2048) != 0) m = m or BIT_Y
        return m
    }

    fun startConsoleReceivers(ctx: Context, en3ds: Boolean, enDs: Boolean) {
        stopConsoleReceivers(); if (!en3ds && !enDs) return; wifiRunning.set(true)
        if (en3ds) t3ds = Thread({
            try { DatagramSocket(8889).use { s -> s.soTimeout = 1500; val b = ByteArray(64)
                while (wifiRunning.get()) try {
                    val p = DatagramPacket(b, b.size); s.receive(p)
                    if (p.length >= 12) {
                        val bb = ByteBuffer.wrap(p.data, 0, p.length).order(ByteOrder.LITTLE_ENDIAN)
                        var m = decodeKeys(bb.getShort(2).toInt() and 0xFFFF)
                        val cx = bb.getShort(8).toInt(); val cy = bb.getShort(10).toInt()
                        if (cx < -45) m = m or BIT_LEFT; if (cx > 45) m = m or BIT_RIGHT; if (cy > 45) m = m or BIT_UP; if (cy < -45) m = m or BIT_DOWN
                        wifiMask = m; pushMask()
                        if (bb.get(1).toInt() != 0) PrettaCoreBridge.nativeTouch(true, ((bb.getShort(4).toInt() and 0xFFFF) / 320f).coerceIn(0f, 1f), ((bb.getShort(6).toInt() and 0xFFFF) / 240f).coerceIn(0f, 1f))
                        else PrettaCoreBridge.nativeTouch(false, 0f, 0f)
                    }
                } catch (_: Exception) {}
            } } catch (_: Exception) {}
        }, "Rx3DS").apply { isDaemon = true; start() }

        if (enDs) tds = Thread({
            try { DatagramSocket(9000).use { s -> s.soTimeout = 1500; val b = ByteArray(64)
                while (wifiRunning.get()) try {
                    val p = DatagramPacket(b, b.size); s.receive(p)
                    if (p.length >= 6) {
                        val bb = ByteBuffer.wrap(p.data, 0, p.length).order(ByteOrder.LITTLE_ENDIAN)
                        wifiMask = decodeKeys(bb.getShort(0).toInt() and 0xFFFF); pushMask()
                        val tx = bb.getShort(2).toInt() and 0xFFFF; val ty = bb.getShort(4).toInt() and 0xFFFF
                        if (tx in 1..255 && ty in 1..191) PrettaCoreBridge.nativeTouch(true, tx / 256f, ty / 192f) else PrettaCoreBridge.nativeTouch(false, 0f, 0f)
                    }
                } catch (_: Exception) {}
            } } catch (_: Exception) {}
        }, "RxDS").apply { isDaemon = true; start() }
    }

    fun stopConsoleReceivers() { wifiRunning.set(false); wifiMask = 0; t3ds?.interrupt(); t3ds = null; tds?.interrupt(); tds = null }

    fun showInputConfigDialog(ctx: Context) {
        val ip = getLocalIpAddress(); val prefs = ctx.getSharedPreferences("pretta_input_map", Context.MODE_PRIVATE)
        val r3 = prefs.getBoolean("rx_3ds", false); val rd = prefs.getBoolean("rx_ds", false)
        AlertDialog.Builder(ctx).setTitle("Mandos, Teclado y Consolas (IP: $ip)")
            .setItems(arrayOf("Mapear Teclado / Mando Bluetooth o USB", "Receptor 3DS Real (3DSController :8889) [${if (r3) "ON" else "OFF"}]", "Receptor DS/DSi Real (DS2Win :9000) [${if (rd) "ON" else "OFF"}]", "Restaurar por defecto")) { _, w ->
                when (w) {
                    0 -> showMapper(ctx)
                    1 -> { val n = !r3; prefs.edit().putBoolean("rx_3ds", n).apply(); startConsoleReceivers(ctx, n, rd); Toast.makeText(ctx, "3DSController IP $ip:8889 -> ${if (n) "ACTIVO" else "OFF"}", Toast.LENGTH_LONG).show() }
                    2 -> { val n = !rd; prefs.edit().putBoolean("rx_ds", n).apply(); startConsoleReceivers(ctx, r3, n); Toast.makeText(ctx, "DS2Win IP $ip:9000 -> ${if (n) "ACTIVO" else "OFF"}", Toast.LENGTH_LONG).show() }
                    3 -> { prefs.edit().clear().apply(); stopConsoleReceivers() }
                }
            }.show()
    }

    private fun showMapper(ctx: Context) {
        val items = buttonNames.map { "$it -> ${KeyEvent.keyCodeToString(getMappedKey(ctx, it))}" }.toTypedArray()
        AlertDialog.Builder(ctx).setTitle("Toca un boton para mapear").setItems(items) { _, idx ->
            val btn = buttonNames[idx]
            val d = AlertDialog.Builder(ctx).setTitle("Asignar $btn").setMessage("Pulsa tecla o boton de mando...").setNegativeButton("Cancelar", null).create()
            d.setOnKeyListener { _, code, ev -> if (ev.action == KeyEvent.ACTION_DOWN && code != KeyEvent.KEYCODE_BACK) { saveMappedKey(ctx, btn, code); d.dismiss(); showMapper(ctx); true } else false }
            d.show()
        }.show()
    }
}
