package com.prettads.emu

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class PrettaHostService : Service() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val chId = "prettads_host_srv"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(NotificationChannel(chId, "PrettaDS Servidor Host", NotificationManager.IMPORTANCE_LOW))
        }
        val notif = NotificationCompat.Builder(this, chId)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("PrettaDS • Servidor Host Activo")
            .setContentText("Puerto HTTP 8080 y Salas LAN (24872) activos en segundo plano")
            .setOngoing(true)
            .build()
        startForeground(620, notif)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
