package com.prettads.emu

import android.content.Context
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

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

    private val dashboardRunning = AtomicBoolean(false)
    private var dashboardSocket: ServerSocket? = null

    private val joyBusRunning = AtomicBoolean(false)
    private var joyBusThread: Thread? = null

    fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val intf = interfaces.nextElement()
                val addrs = intf.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        return addr.hostAddress ?: "127.0.0.1"
                    }
                }
            }
        } catch (_: Exception) {}
        return "127.0.0.1"
    }

    // Genera o recupera el Codigo de Amigo de 12 digitos estilo Nintendo (XXXX-XXXX-XXXX)
    fun getOrCreateFriendCode(ctx: Context, forceNew: Boolean = false): String {
        val saved = PrettaStore.getStr(ctx, "friend_code_12", "")
        if (!forceNew && saved.length == 14) return saved
        val seed = "${android.os.Build.MODEL}-${System.nanoTime()}-${Math.random()}"
        val hash = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray())
        var num = 0L
        for (i in 0 until 6) num = (num shl 8) or (hash[i].toLong() and 0xFFL)
        val digits = String.format("%012d", Math.abs(num) % 1000000000000L)
        val formatted = "${digits.substring(0, 4)}-${digits.substring(4, 8)}-${digits.substring(8, 12)}"
        PrettaStore.setStr(ctx, "friend_code_12", formatted)
        return formatted
    }

    // Enlace GBA-GameCube (JoyBus TCP hacia Dolphin en :49420)
    fun connectJoyBusGameCube(hostIp: String, port: Int = 49420, onStatus: (String) -> Unit) {
        stopJoyBusGameCube()
        joyBusRunning.set(true)
        joyBusThread = thread(name = "PrettaJoyBusTCP") {
            try {
                Socket().use { sock ->
                    sock.tcpNoDelay = true
                    sock.connect(InetSocketAddress(hostIp, port), 3500)
                    onStatus("JoyBus GBA-GameCube conectado ($hostIp:$port)")
                    val input = sock.getInputStream()
                    val output = sock.getOutputStream()
                    val cmdBuf = ByteArray(16)
                    while (joyBusRunning.get() && !sock.isClosed) {
                        val n = input.read(cmdBuf)
                        if (n <= 0) break
                        // Protocolo JoyBus: 0x00/0xFF Reset/ID -> responde ID GBA (0x00, 0x04, 0x00)
                        when (cmdBuf[0].toInt() and 0xFF) {
                            0x00, 0xFF -> output.write(byteArrayOf(0x00, 0x04, 0x00))
                            0x14 -> output.write(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00))
                            0x15 -> output.write(byteArrayOf(0x00))
                        }
                        output.flush()
                    }
                }
            } catch (e: Exception) {
                onStatus("JoyBus: sin respuesta de Dolphin en $hostIp:$port")
            } finally {
                joyBusRunning.set(false)
            }
        }
    }

    fun stopJoyBusGameCube() {
        joyBusRunning.set(false)
        joyBusThread?.interrupt()
        joyBusThread = null
    }

    // StreetPass Relay: sincroniza buzones StreetPass en la red local
    fun triggerStreetPassRelay(ctx: Context, onResult: (String) -> Unit) {
        thread(name = "PrettaStreetPassRelay") {
            try {
                val spDir = File(ctx.filesDir, "system/Citra/streetpass").apply { mkdirs() }
                val inbox = File(spDir, "streetpass_relay.bin")
                val fc = getOrCreateFriendCode(ctx)
                val nick = PrettaStore.getStr(ctx, "mii_nickname", "Pretta")
                val payload = "SP_RELAY|$fc|$nick|${System.currentTimeMillis()}".toByteArray()
                inbox.writeBytes(payload)
                DatagramSocket().use { ds ->
                    ds.broadcast = true
                    ds.send(DatagramPacket(payload, payload.size, InetAddress.getByName("255.255.255.255"), 55437))
                }
                onResult("StreetPass Relay enviado ($nick • $fc)")
            } catch (e: Exception) {
                onResult("StreetPass guardado localmente en NAND")
            }
        }
    }

    // Dashboard Web en vivo (:8080)
    fun startWebDashboard(ctx: Context, port: Int = 8080): String {
        val ip = getLocalIpAddress()
        if (dashboardRunning.getAndSet(true)) return "http://$ip:$port"
        thread(name = "PrettaWebDashboard") {
            try {
                dashboardSocket = ServerSocket(port)
                while (dashboardRunning.get()) {
                    val client = dashboardSocket?.accept() ?: break
                    thread {
                        try {
                            val req = client.getInputStream().bufferedReader().readLine() ?: ""
                            val out = client.getOutputStream()
                            val fc = getOrCreateFriendCode(ctx)
                            val nick = PrettaStore.getStr(ctx, "mii_nickname", "Pretta")
                            if (req.contains("/api/")) {
                                val json = """{"ok":true,"app":"PrettaDS","ip":"$ip","friend_code":"$fc","mii":"$nick","dns":"${PrettaCommunityEngine.activeDnsName}","wifi_touch":"http://$ip:8899"}"""
                                out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${json.toByteArray().size}\r\n\r\n$json".toByteArray())
                            } else {
                                val html = """<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                                <title>PrettaDS Dashboard</title>
                                <style>body{font-family:sans-serif;background:#0d1117;color:#e6edf3;padding:20px;max-width:680px;margin:auto}
                                .card{background:#161b22;border:1px solid #30363d;border-radius:12px;padding:16px;margin-bottom:14px}
                                h1{color:#58a6ff;margin-top:0} .badge{background:#238636;padding:4px 10px;border-radius:20px;font-size:12px}
                                a.btn{display:inline-block;background:#1f6feb;color:#fff;padding:10px 14px;border-radius:8px;text-decoration:none;margin-top:8px}</style></head>
                                <body><h1>PrettaDS • Dashboard en Vivo <span class="badge">ONLINE</span></h1>
                                <div class="card"><b>Perfil Mii:</b> $nick<br><b>Codigo de Amigo:</b> $fc<br><b>Red DNS:</b> ${PrettaCommunityEngine.activeDnsName} (${PrettaCommunityEngine.activeDnsIp})</div>
                                <div class="card"><b>Pantalla Tactil Remota Wi-Fi:</b><br><a class="btn" href="http://$ip:8899" target="_blank">Abrir Pantalla Tactil (:8899)</a></div>
                                </body></html>""".trimIndent().toByteArray()
                                out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${html.size}\r\n\r\n".toByteArray())
                                out.write(html)
                            }
                            out.flush()
                            client.close()
                        } catch (_: Exception) {}
                    }
                }
            } catch (_: Exception) {
                dashboardRunning.set(false)
            }
        }
        return "http://$ip:$port"
    }

    fun stopWebDashboard() {
        dashboardRunning.set(false)
        try { dashboardSocket?.close() } catch (_: Exception) {}
    }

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
cat << 'EOF' >> ~/PrettaDS/android/app/src/main/java/com/prettads/emu/PrettaNetManager.kt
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
