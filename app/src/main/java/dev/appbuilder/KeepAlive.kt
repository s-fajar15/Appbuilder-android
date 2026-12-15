package dev.appbuilder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat

/**
 * Keeps the process alive while a download, install or terminal session runs, so leaving the app does not kill it.
 * It is a foreground service with one ongoing notification and a partial wake lock, both held only while there is work.
 */
object KeepAlive {
    val jobs = KeepAliveJobs()
    @Volatile var latestPercent: Int? = null

    fun update(c: Context, id: String, text: String) {
        KeepAliveJobs.percent(text)?.let { latestPercent = it }
        if (jobs.set(id, text)) sync(c)
    }

    fun end(c: Context, id: String) {
        if (jobs.remove(id)) { if (jobs.isEmpty()) latestPercent = null; sync(c) }
    }

    /** One call decides: start/refresh the service, or let it stop itself. Never stopService() directly (see BuildManager). */
    private fun sync(c: Context) {
        val app = c.applicationContext
        runCatching { ContextCompat.startForegroundService(app, Intent(app, KeepAliveService::class.java).setAction(KeepAliveService.ACTION_SYNC)) }
    }
}

class KeepAliveService : Service() {
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel(this)
        val (title, text) = KeepAlive.jobs.summary()
        val idle = KeepAlive.jobs.isEmpty()
        val pct = if (KeepAlive.jobs.count() == 1) KeepAlive.latestPercent else null
        val b = Notification.Builder(this, CH_KEEP)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(if (idle) "App Builder" else tr(title))
            .setContentText(if (text.isEmpty()) null else tr(text))
            .setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(BuildService.openApp(this))
        if (pct != null) b.setProgress(100, pct, false)
        startForeground(NOTIFICATION_ID, b.build()) // always, even when about to stop: Android requires it
        if (idle) {
            releaseWake()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else acquireWake()
        return START_NOT_STICKY
    }

    private fun acquireWake() {
        if (wake?.isHeld == true) return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "appbuilder:keepalive").apply {
            setReferenceCounted(false)
            runCatching { acquire(6 * 60 * 60 * 1000L) }
        }
    }

    private fun releaseWake() { runCatching { wake?.takeIf { it.isHeld }?.release() }; wake = null }

    override fun onDestroy() { releaseWake(); super.onDestroy() }

    companion object {
        const val ACTION_SYNC = "dev.appbuilder.KEEPALIVE_SYNC"
        const val CH_KEEP = "keepalive"
        const val NOTIFICATION_ID = 3

        fun ensureChannel(c: Context) {
            c.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CH_KEEP, "Background work", NotificationManager.IMPORTANCE_LOW))
        }
    }
}
