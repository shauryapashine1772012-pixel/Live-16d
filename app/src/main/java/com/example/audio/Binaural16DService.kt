package com.example.audio

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Foreground service keeping BOTH Live App Capture AND Song/Test 16D playback running
 * seamlessly in the background or when the screen is locked (with partial wake lock + notification controls).
 */
class Binaural16DService : Service() {

    companion object {
        private const val CHANNEL_ID = "live_16d_channel"
        private const val NOTIFICATION_ID = 1601

        const val ACTION_START_CAPTURE = "com.example.action.START_CAPTURE_16D"
        const val ACTION_START_MEDIA_BG = "com.example.action.START_MEDIA_BG_16D"
        const val ACTION_UPDATE_MEDIA_BG = "com.example.action.UPDATE_MEDIA_BG_16D"
        const val ACTION_TOGGLE_PAUSE = "com.example.action.TOGGLE_PAUSE_16D"
        const val ACTION_STOP = "com.example.action.STOP_16D"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_BG_LABEL = "extra_bg_label"
        const val EXTRA_BG_PAUSED = "extra_bg_paused"

        // Shared processor & player so switching apps or rotating screen never interrupts audio
        val sharedProcessor: Binaural16DProcessor = Binaural16DProcessor(48_000)

        @Volatile
        private var sharedPlayerInstance: Binaural16DAudioPlayer? = null

        fun getSharedPlayer(context: Context): Binaural16DAudioPlayer {
            return sharedPlayerInstance ?: synchronized(this) {
                sharedPlayerInstance ?: Binaural16DAudioPlayer(
                    context.applicationContext,
                    sharedProcessor,
                ).also { sharedPlayerInstance = it }
            }
        }

        @Volatile
        var captureActive: Boolean = false
            private set

        @Volatile
        var capturePaused: Boolean = false
            private set

        @Volatile
        var mediaBgActive: Boolean = false
            private set

        @Volatile
        var statusCallback: ((running: Boolean, paused: Boolean, message: String?, drmSilent: Boolean) -> Unit)? = null

        @Volatile
        var mediaActionCallback: ((action: String) -> Unit)? = null

        fun startCaptureIntent(context: Context, resultCode: Int, data: Intent): Intent {
            return Intent(context, Binaural16DService::class.java).apply {
                action = ACTION_START_CAPTURE
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
        }

        fun startMediaBackgroundIntent(context: Context, label: String, isPaused: Boolean = false): Intent {
            return Intent(context, Binaural16DService::class.java).apply {
                action = ACTION_START_MEDIA_BG
                putExtra(EXTRA_BG_LABEL, label)
                putExtra(EXTRA_BG_PAUSED, isPaused)
            }
        }

        fun updateMediaBackgroundIntent(context: Context, label: String, isPaused: Boolean): Intent {
            return Intent(context, Binaural16DService::class.java).apply {
                action = ACTION_UPDATE_MEDIA_BG
                putExtra(EXTRA_BG_LABEL, label)
                putExtra(EXTRA_BG_PAUSED, isPaused)
            }
        }

        fun togglePauseIntent(context: Context): Intent {
            return Intent(context, Binaural16DService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            }
        }

        fun stopIntent(context: Context): Intent {
            return Intent(context, Binaural16DService::class.java).apply {
                action = ACTION_STOP
            }
        }
    }

    private var captureEngine: LiveCapture16DEngine? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastMediaLabel: String = "Playing in background"
    private var lastMediaPaused: Boolean = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_CAPTURE -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    notifyStatus(false, false, "Live app capture requires Android 10+. Use My Song for pure 16D.", false)
                    stopSelf()
                    return START_NOT_STICKY
                }
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || data == null) {
                    notifyStatus(false, false, "Capture permission canceled.", false)
                    stopSelf()
                    return START_NOT_STICKY
                }

                mediaBgActive = false
                acquireWakeLock()
                startForegroundCompat(
                    buildNotification(
                        title = getString(R.string.notif_title),
                        text = "Live Apps 16D capture active in background",
                        isPaused = false,
                    ),
                    isProjection = true,
                )

                val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                val projection = runCatching {
                    projectionManager.getMediaProjection(resultCode, data)
                }.getOrNull()
                if (projection == null) {
                    releaseWakeLock()
                    notifyStatus(false, false, "Could not start media projection.", false)
                    stopSelf()
                    return START_NOT_STICKY
                }

                captureEngine?.stop(nonBlocking = true)
                captureEngine = LiveCapture16DEngine(
                    context = this,
                    processor = sharedProcessor,
                    onStateChanged = { running, message, drmSilent ->
                        captureActive = running
                        if (!running) capturePaused = false
                        notifyStatus(running, capturePaused, message, drmSilent)
                        if (!running && !mediaBgActive) {
                            releaseWakeLock()
                            stopForeground(STOP_FOREGROUND_REMOVE)
                            stopSelf()
                        }
                    },
                ).also { it.start(projection) }
            }

            ACTION_START_MEDIA_BG -> {
                val label = intent.getStringExtra(EXTRA_BG_LABEL) ?: "Playing 16D audio"
                val isPaused = intent.getBooleanExtra(EXTRA_BG_PAUSED, false)
                lastMediaLabel = label
                lastMediaPaused = isPaused
                mediaBgActive = true
                acquireWakeLock()
                startForegroundCompat(
                    buildNotification(
                        title = getString(R.string.notif_title),
                        text = if (isPaused) "Paused • $label" else label,
                        isPaused = isPaused,
                    ),
                    isProjection = false,
                )
            }

            ACTION_UPDATE_MEDIA_BG -> {
                val label = intent.getStringExtra(EXTRA_BG_LABEL) ?: lastMediaLabel
                val isPaused = intent.getBooleanExtra(EXTRA_BG_PAUSED, lastMediaPaused)
                lastMediaLabel = label
                lastMediaPaused = isPaused
                if (mediaBgActive && !captureActive) {
                    val nm = getSystemService(NotificationManager::class.java)
                    nm?.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            title = getString(R.string.notif_title),
                            text = if (isPaused) "Paused • $label" else label,
                            isPaused = isPaused,
                        ),
                    )
                }
            }

            ACTION_TOGGLE_PAUSE -> {
                val engine = captureEngine
                if (engine != null && engine.isRunning) {
                    val nextPaused = !engine.isPaused
                    engine.setPaused(nextPaused)
                    capturePaused = nextPaused
                    val nm = getSystemService(NotificationManager::class.java)
                    nm?.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            title = getString(R.string.notif_title),
                            text = if (nextPaused) "Paused • tap Resume to continue" else "Live Apps 16D capture active",
                            isPaused = nextPaused,
                        ),
                    )
                    notifyStatus(true, nextPaused, if (nextPaused) "Live 16D paused" else "Live 16D active", false)
                } else if (mediaBgActive) {
                    mediaActionCallback?.invoke(ACTION_TOGGLE_PAUSE)
                }
            }

            ACTION_STOP -> {
                if (captureActive) {
                    stopCaptureAndExit()
                } else {
                    mediaActionCallback?.invoke(ACTION_STOP)
                    sharedPlayerInstance?.stopAll()
                    mediaBgActive = false
                    releaseWakeLock()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        captureEngine?.stop(nonBlocking = true)
        captureEngine = null
        captureActive = false
        capturePaused = false
        mediaBgActive = false
        releaseWakeLock()
        notifyStatus(false, false, null, false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopCaptureAndExit() {
        captureEngine?.stop(nonBlocking = true)
        captureEngine = null
        captureActive = false
        capturePaused = false
        mediaBgActive = false
        releaseWakeLock()
        notifyStatus(false, false, "Live 16D stopped", false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun notifyStatus(running: Boolean, paused: Boolean, message: String?, drmSilent: Boolean) {
        statusCallback?.invoke(running, paused, message, drmSilent)
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Live16D::AudioEngineLock").apply {
                setReferenceCounted(false)
                acquire(6 * 60 * 60 * 1000L) // up to 6 hours safe timeout
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun startForegroundCompat(notification: Notification, isProjection: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = if (isProjection) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            }
            startForeground(NOTIFICATION_ID, notification, fgsType)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, text: String, isPaused: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val togglePausePi = PendingIntent.getService(
            this,
            1,
            togglePauseIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val stopPi = PendingIntent.getService(
            this,
            2,
            stopIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val toggleLabel = if (isPaused) {
            getString(R.string.notif_action_resume)
        } else {
            getString(R.string.notif_action_pause)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, toggleLabel, togglePausePi)
            .addAction(0, getString(R.string.notif_action_stop), stopPi)
            .build()
    }
}
