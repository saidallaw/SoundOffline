package com.said.soundoffline

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/** Keeps the app alive while something is downloading, even with the screen off. */
class DownloadService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, ID, build(this, "جاري التحميل…", null), type)
        wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sma3ni:download")
            .apply { acquire(6 * 60 * 60 * 1000L) }
        instance = this
        if (!wanted) stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY.also { if (!wanted) stopSelf() }

    override fun onDestroy() {
        instance = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    companion object {
        private const val ID = 77
        private const val CHANNEL = "downloads"

        private var instance: DownloadService? = null
        private var wanted = false

        fun start(c: Context) {
            wanted = true
            // Downloading still works without the service, it is just easier for Android to kill it.
            runCatching { ContextCompat.startForegroundService(c, Intent(c, DownloadService::class.java)) }
        }

        fun stop(c: Context) {
            // Android crashes the app if a foreground service is stopped before it finished starting,
            // so a service that is still starting stops itself in onCreate instead.
            wanted = false
            instance?.stopSelf()
            runCatching { (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(ID) }
        }

        fun update(c: Context, title: String, percent: Int?) {
            runCatching {
                (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                    .notify(ID, build(c, title, percent))
            }
        }

        private fun build(c: Context, title: String, percent: Int?): Notification {
            if (Build.VERSION.SDK_INT >= 26) {
                (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                    .createNotificationChannel(
                        NotificationChannel(CHANNEL, "التحميل", NotificationManager.IMPORTANCE_LOW)
                    )
            }
            val open = PendingIntent.getActivity(
                c, 1, Intent(c, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setProgress(100, percent ?: 0, percent == null)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open)
                .build()
        }
    }
}
