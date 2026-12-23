package com.prettads.emu

import android.content.Context
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean

object PrettaNetManager {
    enum class NetRole { OFFLINE, HOST, CLIENT, ONLINE_RELAY }

    data class RoomConfig(
        val role: NetRole = NetRole.OFFLINE,
        val hostIp: String = "127.0.0.1",
        val port: Int = 55435,
        val verifiedMode: Boolean = true,
        val antiCheat: Boolean = true,
        val qosMaxPacketsPerSec: Int = 60,
        val autoRehost: Boolean = true,
        val crossPlayBridge: Boolean = true,
        val serviceDns: String = "178.62.43.212"
    )

    @Volatile var currentConfig = RoomConfig()
    private val running = AtomicBoolean(false)
    private var workerThread: Thread? = null

    fun startSession(ctx: Context, cfg: RoomConfig, romHash: String, onStatus: (String) -> Unit) {
        stopSession()
        currentConfig = cfg
        if (cfg.role == NetRole.OFFLINE) {
            onStatus("Offline")
            return
        }
        PrettaCoreBridge.nativeSetWfcDns(cfg.serviceDns)
        running.set(true)
        workerThread = Thread({
            var retries = 0
            while (running.get()) {
                try {
                    DatagramSocket(if (cfg.role == NetRole.HOST) cfg.port else 0).use { sock ->
                        sock.soTimeout = 2500
                        val minIntervalMs = (1000L / cfg.qosMaxPacketsPerSec.coerceIn(15, 120))
                        onStatus("Red activa (${cfg.role.name}) puerto ${cfg.port}")
                        val buf = ByteArray(1400)
                        var lastSend = 0L
                        while (running.get()) {
                            val now = System.currentTimeMillis()
                            if (now - lastSend >= minIntervalMs) {
                                val hello = "PRETTA3|${cfg.role.name}|${romHash.take(16)}".toByteArray()
                                val dst = InetAddress.getByName(if (cfg.role == NetRole.HOST) "255.255.255.255" else cfg.hostIp)
                                sock.broadcast = (cfg.role == NetRole.HOST)
                                sock.send(DatagramPacket(hello, hello.size, dst, cfg.port))
                                lastSend = now
                            }
                            try {
                                sock.receive(DatagramPacket(buf, buf.size))
                            } catch (_: Exception) {}
                        }
                    }
                } catch (e: Exception) {
                    if (!running.get()) break
                    if (cfg.autoRehost && retries < 10) {
                        retries++
                        Thread.sleep(1000)
                    } else {
                        break
                    }
                }
            }
        }, "PrettaNetWorker").apply { isDaemon = true; start() }
    }

    fun stopSession() {
        running.set(false)
        workerThread?.interrupt()
        workerThread = null
    }
}
