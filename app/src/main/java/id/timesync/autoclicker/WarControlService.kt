package id.timesync.autoclicker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

class WarControlService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val monitor = object : Runnable {
        override fun run() {
            if (!WarScheduler.isRunning()) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            } else {
                updateNotification()
                handler.postDelayed(this, 500L)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                WarScheduler.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                startForeground(NOTIFICATION_ID, buildNotification())
                val started = WarScheduler.start(this)
                if (!started) {
                    updateNotification("Gagal memulai: periksa sinkronisasi NTP dan Accessibility.")
                    handler.postDelayed({ stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }, 2500L)
                } else {
                    updateNotification("WAR aktif / menunggu waktu jadwal")
                    handler.removeCallbacks(monitor)
                    handler.postDelayed(monitor, 500L)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Kontrol TimeSync WAR", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String = "Kontrol tersedia saat aplikasi target dibuka."): Notification {
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 2, Intent(this, WarControlService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("TimeSync AutoClicker")
            .setContentText(message)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "STOP WAR", stop).build())
            .build()
    }

    private fun updateNotification(message: String = if (WarScheduler.isRunning()) "WAR aktif / menunggu jadwal" else "WAR selesai") {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(message))
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (WarScheduler.isRunning()) WarScheduler.stop()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "id.timesync.autoclicker.START_WAR"
        const val ACTION_STOP = "id.timesync.autoclicker.STOP_WAR"
        private const val CHANNEL_ID = "timesync_war_control"
        private const val NOTIFICATION_ID = 4117
    }
}
