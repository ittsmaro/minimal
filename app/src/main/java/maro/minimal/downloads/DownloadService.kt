package maro.minimal.downloads

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import maro.minimal.MainActivity
import maro.minimal.R

/**
 * Keeps the process alive while files are downloading, so leaving the app does not kill a
 * half-finished file. The engine owns the transfer; this follows it and shows speed and
 * time remaining, and tapping it opens the download list.
 */
class DownloadService : Service() {

    private var lastDone = 0L
    private var lastAt = 0L
    private var speed = 0.0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Downloads.onActiveChanged = { refresh() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        refresh()
        return START_STICKY
    }

    private fun refresh() {
        val running = Downloads.items.filter { it.status == Downloads.Status.Running }
        if (running.isEmpty()) {
            lastDone = 0
            speed = 0.0
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        val first = running.first()
        val now = System.currentTimeMillis()
        if (lastAt > 0 && now > lastAt) {
            val delta = first.done - lastDone
            if (delta > 0) {
                val instant = delta * 1000.0 / (now - lastAt)
                speed = if (speed <= 0) instant else speed * 0.7 + instant * 0.3
            }
        }
        lastDone = first.done
        lastAt = now

        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val title = if (running.size == 1) first.name else running.size.toString() + " downloads"
        val text = if (first.total > 0) {
            val left = first.total - first.done
            val seconds = if (speed > 0) (left / speed).toLong() else -1L
            val head = "${percent(first)}%  ·  ${speedText()}"
            if (seconds >= 0) head + "  ·  " + timeLeft(seconds) else head
        } else {
            speedText()
        }
        val open = Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_DOWNLOADS, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        val tap = PendingIntent.getActivity(
            this,
            0,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(tap)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent(first), first.total <= 0)
            .build()
        startForeground(NOTIFICATION_ID, notification)
    }

    private fun percent(item: Downloads.Item): Int =
        if (item.total > 0) ((item.done * 100) / item.total).toInt().coerceIn(0, 100) else 0

    private fun speedText(): String {
        val mb = speed / (1024.0 * 1024.0)
        val kb = speed / 1024.0
        return when {
            speed >= 1024 * 1024 -> (Math.round(mb * 10) / 10.0).toString() + " MB/s"
            speed >= 1024 -> Math.round(kb).toString() + " KB/s"
            else -> ""
        }
    }

    private fun timeLeft(seconds: Long): String = when {
        seconds >= 3600 -> (seconds / 3600).toString() + "h " + ((seconds % 3600) / 60) + "m left"
        seconds >= 60 -> (seconds / 60).toString() + "m left"
        else -> seconds.toString() + "s left"
    }

    override fun onDestroy() {
        Downloads.onActiveChanged = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "downloads"
        private const val NOTIFICATION_ID = 41

        fun start(context: Context) {
            val intent = Intent(context, DownloadService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure { runCatching { context.startService(intent) } }
        }
    }
}
