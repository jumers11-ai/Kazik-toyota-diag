package com.kazik.toyotadiag.service

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.kazik.toyotadiag.ToyotaDiagApp

/**
 * Keeps the OBD/UDS polling loop alive while the app is backgrounded during a long
 * live-data logging session, with a low-priority persistent notification as required by
 * Android for a `connectedDevice` foreground service.
 */
class LiveDataLoggingService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification: Notification = NotificationCompat.Builder(this, ToyotaDiagApp.CHANNEL_LOGGING)
            .setContentTitle("Kazik Toyota Diag")
            .setContentText("Logging live data…")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification)
        return START_STICKY
    }

    companion object {
        private const val NOTIFICATION_ID = 42
    }
}
