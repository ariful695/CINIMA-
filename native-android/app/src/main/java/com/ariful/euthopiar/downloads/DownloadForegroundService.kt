package com.ariful.euthopiar.downloads

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.ariful.euthopiar.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "avoplay_universal_downloads"
        const val NOTIF_ID = 4401
        const val STATUS_NOTIF_ID = 4402
        const val ACTION_START = "com.ariful.euthopiar.downloads.START"
        const val ACTION_PAUSE_ALL = "com.ariful.euthopiar.downloads.PAUSE_ALL"
        const val ACTION_RESUME_ALL = "com.ariful.euthopiar.downloads.RESUME_ALL"
        const val ACTION_RETRY_FAILED = "com.ariful.euthopiar.downloads.RETRY_FAILED"
        const val ACTION_OPEN_DOWNLOADS = "com.ariful.euthopiar.downloads.OPEN_DOWNLOADS"

        fun ensureRunning(context: Context) {
            runCatching {
                val intent = Intent(context, DownloadForegroundService::class.java).apply {
                    action = ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null
    private var stopGraceJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var lastNotifyAtMs = 0L
    private var isForegroundPromoted = false

    override fun onCreate() {
        super.onCreate()
        createChannel()
        acquireLocks()
        isForegroundPromoted = promoteForeground(buildNotification("Preparing app vault download...", 0, true, 0L, 0, hasPaused = false, hasFailed = false))
        if (isForegroundPromoted) {
            observeEngine()
        } else {
            releaseLocks()
            runCatching { stopSelf() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val engine = UniversalDownloadEngine.getInstance(applicationContext)
        when (intent?.action) {
            ACTION_PAUSE_ALL -> engine.pauseAllActive()
            ACTION_RESUME_ALL -> engine.resumeAllPaused()
            ACTION_RETRY_FAILED -> engine.retryAllFailed()
        }
        if (!isForegroundPromoted) {
            isForegroundPromoted = promoteForeground(buildNotification("Preparing app vault download...", 0, true, 0L, 0, hasPaused = false, hasFailed = false))
            if (isForegroundPromoted) {
                acquireLocks()
                observeEngine()
            } else {
                releaseLocks()
                runCatching { stopSelfResult(startId) }
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun observeEngine() {
        val engine = UniversalDownloadEngine.getInstance(applicationContext)
        observerJob?.cancel()
        observerJob = scope.launch {
            engine.jobs.collectLatest { list ->
                val activeJobs = list.filter { it.state.isServiceActive }
                val pausedJobs = list.filter { it.state == DownloadState.PAUSED }
                val failedJobs = list.filter { it.state == DownloadState.FAILED }
                if (activeJobs.isEmpty()) {
                    // Brief startup/transition grace so QUEUED -> DETECTING or backup switch doesn't tear down the FGS mid-launch
                    if (stopGraceJob?.isActive != true) {
                        stopGraceJob = scope.launch {
                            kotlinx.coroutines.delay(1_200L)
                            val latestList = engine.jobs.value
                            if (latestList.none { it.state.isServiceActive }) {
                                postIdleSummaryNotification(
                                    pausedCount = latestList.count { it.state == DownloadState.PAUSED },
                                    failedCount = latestList.count { it.state == DownloadState.FAILED },
                                    lastFailedTitle = latestList.firstOrNull { it.state == DownloadState.FAILED }?.title
                                )
                                releaseLocks()
                                isForegroundPromoted = false
                                runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                                runCatching { stopSelf() }
                            }
                        }
                    }
                    return@collectLatest
                }
                stopGraceJob?.cancel()
                stopGraceJob = null

                // Clear any stale paused/failed summary banner once downloads resume
                runCatching {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.cancel(STATUS_NOTIF_ID)
                }

                val running = activeJobs.filter { it.state.isRunning }.ifEmpty { activeJobs }
                val now = System.currentTimeMillis()
                if (now - lastNotifyAtMs < 950L) return@collectLatest
                lastNotifyAtMs = now

                val totalSpeed = running.sumOf { it.speedBps }
                val totalBytes = running.sumOf { if (it.bytesTotal > 0L) it.bytesTotal else 0L }
                val doneBytes = running.sumOf { it.bytesDone }
                val indeterminate = totalBytes <= 0L
                val pct = if (!indeterminate) ((doneBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
                val title = if (running.size == 1) running.first().title
                else "Downloading ${running.size} items in app vault"
                runCatching {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(
                        NOTIF_ID,
                        buildNotification(
                            title = title,
                            progressPct = pct,
                            indeterminate = indeterminate,
                            speedBps = totalSpeed,
                            count = running.size,
                            hasPaused = pausedJobs.isNotEmpty(),
                            hasFailed = failedJobs.isNotEmpty()
                        )
                    )
                }
            }
        }
    }

    private fun postIdleSummaryNotification(pausedCount: Int, failedCount: Int, lastFailedTitle: String?) {
        if (pausedCount <= 0 && failedCount <= 0) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openPi = PendingIntent.getActivity(
            this,
            201,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                action = ACTION_OPEN_DOWNLOADS
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = when {
            failedCount > 0 && pausedCount > 0 -> "$failedCount failed · $pausedCount paused"
            failedCount > 0 -> if (failedCount == 1 && !lastFailedTitle.isNullOrBlank()) "Failed: $lastFailedTitle" else "$failedCount downloads failed"
            else -> "$pausedCount download${if (pausedCount == 1) "" else "s"} paused"
        }
        val body = when {
            failedCount > 0 -> "Tap Retry to restart failed downloads"
            else -> "Tap Resume to continue downloading"
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(if (failedCount > 0) android.R.drawable.stat_notify_error else android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPi)
        if (pausedCount > 0) {
            val resumePi = PendingIntent.getService(
                this,
                202,
                Intent(this, DownloadForegroundService::class.java).apply { action = ACTION_RESUME_ALL },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_media_play, "Resume All", resumePi)
        }
        if (failedCount > 0) {
            val retryPi = PendingIntent.getService(
                this,
                203,
                Intent(this, DownloadForegroundService::class.java).apply { action = ACTION_RETRY_FAILED },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.stat_notify_sync, "Retry Failed", retryPi)
        }
        runCatching { nm.notify(STATUS_NOTIF_ID, builder.build()) }
    }

    private fun buildNotification(
        title: String,
        progressPct: Int,
        indeterminate: Boolean,
        speedBps: Long,
        count: Int,
        hasPaused: Boolean,
        hasFailed: Boolean
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            action = ACTION_OPEN_DOWNLOADS
        }
        val openPi = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pauseIntent = Intent(this, DownloadForegroundService::class.java).apply {
            action = ACTION_PAUSE_ALL
        }
        val pausePi = PendingIntent.getService(
            this,
            102,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val sub = buildString {
            append("Saved in app")
            if (speedBps > 0L) append(" · ${formatDownloadSpeed(speedBps)}")
            if (!indeterminate && count > 0) append(" · $progressPct%")
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(sub)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPi)
            .setProgress(100, progressPct, indeterminate)
            .addAction(android.R.drawable.ic_media_pause, "Pause All", pausePi)
        if (hasPaused) {
            val resumePi = PendingIntent.getService(
                this,
                103,
                Intent(this, DownloadForegroundService::class.java).apply { action = ACTION_RESUME_ALL },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_media_play, "Resume", resumePi)
        }
        if (hasFailed) {
            val retryPi = PendingIntent.getService(
                this,
                104,
                Intent(this, DownloadForegroundService::class.java).apply { action = ACTION_RETRY_FAILED },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.stat_notify_sync, "Retry", retryPi)
        }
        return builder.build()
    }

    private fun promoteForeground(notification: Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIF_ID, notification)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun onTimeout(startId: Int) {
        handleForegroundTimeout(startId)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        handleForegroundTimeout(startId)
    }

    private fun handleForegroundTimeout(startId: Int) {
        releaseLocks()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { stopSelf(startId) }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "App Vault Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "High-speed offline downloads stored privately inside AVOPLAY"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun acquireLocks() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "avoplay:vault_dl_wake").apply {
                    setReferenceCounted(false)
                    acquire(6 * 60 * 60 * 1000L)
                }
            }
        }
        runCatching {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            if (wifiLock == null) {
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "avoplay:vault_dl_wifi").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
    }

    private fun releaseLocks() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        wakeLock = null
        runCatching { wifiLock?.takeIf { it.isHeld }?.release() }
        wifiLock = null
    }

    override fun onDestroy() {
        releaseLocks()
        observerJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
