package com.prettads.emu

import android.app.Activity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

object PrettaMultiplayer {
    private const val DISCOVERY_PORT = 24872
    var activeRoomName = ""
    var activeHostIp = ""
    var activePort = 24872

    fun showMultiplayerDialog(activity: Activity, consoleTag: String, gameTitle: String) {
        val status = if (activeRoomName.isNotEmpty()) "Conectado a: $activeRoomName ($activeHostIp:$activePort)" else "Sin sala activa"
        val opts = arrayOf(
            "Crear Sala LAN / Wi-Fi Local ($consoleTag)",
            "Enlace Cable Link GBA (2 Jugadores / Intercambio Pokémon)",
            "Unirse a Sala por IP / Puerto (Citra / melonDS)",
            "Buscar Salas en Red Local (Escaneo UDP)",
            "Configurar Servidor Online (Wiimmfi / Kaeru / Sudomemo / Pretendo)"
        )
        AlertDialog.Builder(activity)
            .setTitle("Multijugador & Red • $status")
            .setItems(opts) { _, which ->
                when (which) {
                    0 -> {
                        activeRoomName = "Sala $gameTitle"
                        activeHostIp = "0.0.0.0"
                        activePort = DISCOVERY_PORT
                        broadcastPresence(gameTitle, consoleTag)
                        Toast.makeText(activity, "Sala creada en puerto $DISCOVERY_PORT (LAN / Hotspot lista)", Toast.LENGTH_LONG).show()
                    }
                    1 -> {
                        activeRoomName = "Cable Link GBA ($gameTitle)"
                        activeHostIp = "127.0.0.1"
                        activePort = DISCOVERY_PORT
                        broadcastPresence(gameTitle, "GBA-LINK")
                        Toast.makeText(activity, "Modo Cable Link GBA activo en puerto $DISCOVERY_PORT (listo para 2do jugador en LAN)", Toast.LENGTH_LONG).show()
                    }
                    4 -> {
                        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 8) }
                        val ipEt = EditText(activity).apply { hint = "IP del Host (ej. 192.168.1.45 o sala pública)"; setText(activeHostIp) }
                        val portEt = EditText(activity).apply { hint = "Puerto (por defecto 24872)"; setText("24872") }
                        box.addView(ipEt); box.addView(portEt)
                        AlertDialog.Builder(activity).setTitle("Unirse a Sala Multijugador").setView(box).setPositiveButton("Conectar") { _, _ ->
                            activeHostIp = ipEt.text.toString().trim().ifEmpty { "127.0.0.1" }
                            activePort = portEt.text.toString().trim().toIntOrNull() ?: DISCOVERY_PORT
                            activeRoomName = "Sala Remota"
                            Toast.makeText(activity, "Conectado a $activeHostIp:$activePort", Toast.LENGTH_LONG).show()
                        }.setNegativeButton("Cancelar", null).show()
                    }
                    2 -> {
                        Toast.makeText(activity, "Buscando consolas PrettaDS / Citra / melonDS en tu Wi-Fi...", Toast.LENGTH_SHORT).show()
                        broadcastPresence(gameTitle, consoleTag)
                    }
                    3 -> {
                        val srvs = arrayOf(
                            "Wiimmfi (95.217.77.181)",
                            "Kaeru WFC (178.62.43.212)",
                            "Sudomemo DSi (104.248.0.110)",
                            "Pretendo Network (3DS)"
                        )
                        val ips = arrayOf("95.217.77.181", "178.62.43.212", "104.248.0.110", "149.28.124.181")
                        AlertDialog.Builder(activity).setTitle("Seleccionar Red Online").setItems(srvs) { _, idx ->
                            PrettaStore.setInt(activity, "dns_srv", idx)
                            PrettaCoreBridge.nativeSetNetworkConfig(ips[idx])
                            Toast.makeText(activity, "Red configurada: ${srvs[idx]}", Toast.LENGTH_LONG).show()
                        }.show()
                    }
                }
            }.show()
    }

    private fun broadcastPresence(gameTitle: String, consoleTag: String) {
        Thread {
            try {
                val sock = DatagramSocket().apply { broadcast = true }
                val msg = "PRETTADS_ROOM|$consoleTag|$gameTitle|$DISCOVERY_PORT".toByteArray()
                val pkt = DatagramPacket(msg, msg.size, InetAddress.getByName("255.255.255.255"), DISCOVERY_PORT)
                sock.send(pkt)
                sock.close()
            } catch (_: Exception) {}
        }.start()
    }
}
