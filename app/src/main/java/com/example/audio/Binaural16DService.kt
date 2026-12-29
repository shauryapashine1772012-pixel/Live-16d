package com.example.audio

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Persistent foreground service keeping both Live Apps capture and My Song / Test 16D
 * audio engines alive smoothly in the background with PARTIAL_WAKE_LOCK and notification controls.
 */
class Binaural16DService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var mediaProjection: MediaProjection? = null
    private var captureEngine: LiveCapture16DEngine? = null
    private var isCaptureRunning = false
    private var isCapturePaused = false
    private var currentWetOnly = true

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Live16D::AudioEngine")?.apply {
            setReferenceCounted(false)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_CAPTURE -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val wetOnly = intent.getBooleanExtra(EXTRA_WET_ONLY, true)
                currentWetOnly = wetOnly

                // Validate projection result BEFORE calling startForeground(MEDIA_PROJECTION)
                // so Android 14+ never throws SecurityException on cancelled consent.
                if (resultData == null || resultCode != Activity.RESULT_OK) {
                    statusListener?.invoke(false, false, "Screen/audio capture cancelled", false)
                    stopSelfSafely()
                    return START_NOT_STICKY
                }

                if (!startForegroundCompat(isProjection = true, subtitle = if (wetOnly) "Live Apps Anti-Double 16D" else "Live Apps Full 16D")) {
                    statusListener?.invoke(false, false, "Foreground service blocked — check permissions", false)
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                acquireWakeLock()

                // Stop local player cleanly before capture starts (zero overlap)
                sharedPlayerInstance?.stopAll()
                sharedProcessor.setWetOnlyMode(wetOnly)

                val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                val projection = try {
                    mpm?.getMediaProjection(resultCode, resultData)
                } catch (_: SecurityException) {
                    statusListener?.invoke(false, false, "Permission denied by Android — check ADB/AppOps", false)
                    stopSelfSafely()
                    return START_NOT_STICKY
                }

                if (projection == null) {
                    statusListener?.invoke(false, false, "MediaProjection unavailable on this device", false)
                    stopSelfSafely()
                    return START_NOT_STICKY
                }

                mediaProjection = projection
                projection.registerCallback(object : MediaProjection.Callback() {
                    override fun onStop() {
                        stopCaptureOnly()
                        statusListener?.invoke(false, false, "Live capture ended", false)
                        stopSelfSafely()
                    }
                }, null)

                val engine = LiveCapture16DEngine(
                    processorProvider = { sampleRate -> getProcessorForSampleRate(sampleRate) }
                ) { active, status, silentHint ->
                    isCaptureRunning = active
                    if (!active) isCapturePaused = false
                    statusListener?.invoke(active, isCapturePaused, status, silentHint)
                    if (active) {
                        updateNotification(subtitle = status, paused = isCapturePaused)
                    }
                }
                captureEngine = engine
                val started = engine.start(projection, wetOnly = wetOnly)
                if (!started) {
                    stopSelfSafely()
                }
            }

            ACTION_SET_CAPTURE_MODE -> {
                val wetOnly = intent.getBooleanExtra(EXTRA_WET_ONLY, true)
                currentWetOnly = wetOnly
                if (isCaptureRunning) {
                    captureEngine?.setWetOnlyMode(wetOnly)
                    sharedProcessor.setWetOnlyMode(wetOnly)
                    val label = if (wetOnly) "Anti-Double ON" else "Full 16D ON"
                    statusListener?.invoke(true, isCapturePaused, label, false)
                    updateNotification(subtitle = label, paused = isCapturePaused)
                }
            }

            ACTION_TOGGLE_PAUSE -> {
                if (isCaptureRunning) {
                    isCapturePaused = !isCapturePaused
                    captureEngine?.setPaused(isCapturePaused)
                    val label = if (isCapturePaused) {
                        "Paused · Tap Resume"
                    } else if (currentWetOnly) {
                        "Anti-Double ON"
                    } else {
                        "Full 16D ON"
                    }
                    statusListener?.invoke(true, isCapturePaused, label, false)
                    updateNotification(subtitle = label, paused = isCapturePaused)
                } else {
                    sharedPlayerInstance?.let { player ->
                        if (player.isSongCurrentlyPlaying()) {
                            player.toggleSongPlayPause()
                        } else if (player.isTestCurrentlyPlaying()) {
                            player.toggleTestAudio()
                        }
                    }
                }
            }

            ACTION_START_PLAYBACK -> {
                // Stop any active live capture WITHOUT killing the song/test player (fixes async race)
                if (isCaptureRunning || captureEngine != null) {
                    stopCaptureOnly()
                    statusListener?.invoke(false, false, "Switched to Pure 16D playback", false)
                }
                val proc = getProcessorForSampleRate(48_000)
                proc.setWetOnlyMode(false)
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Pure 16D Audio playing"
                startForegroundCompat(isProjection = false, subtitle = title)
                acquireWakeLock()
            }

            ACTION_STOP_ALL -> {
                stopAllEngines()
                stopSelfSafely()
            }
        }
        return START_STICKY
    }

    private fun stopCaptureOnly() {
        captureEngine?.stop(nonBlocking = true)
        captureEngine = null
        isCaptureRunning = false
        isCapturePaused = false
        try {
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null
    }

    private fun stopAllEngines() {
        stopCaptureOnly()
        sharedPlayerInstance?.stopAll()
        statusListener?.invoke(false, false, "Ready for Live Apps capture", false)
    }

    private fun stopSelfSafely() {
        releaseWakeLock()
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        stopSelf()
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(4 * 60 * 60 * 1000L)
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
    }

    private fun startForegroundCompat(isProjection: Boolean, subtitle: String): Boolean {
        val notification = buildNotification(subtitle, paused = false)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val type = if (isProjection) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                }
                startForeground(NOTIFICATION_ID, notification, type)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    private fun updateNotification(subtitle: String, paused: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(NOTIFICATION_ID, buildNotification(subtitle, paused))
    }

    private fun buildNotification(subtitle: String, paused: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleIntent = Intent(this, Binaural16DService::class.java).apply {
            action = ACTION_TOGGLE_PAUSE
        }
        val togglePending = PendingIntent.getService(
            this,
            1,
            toggleIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, Binaural16DService::class.java).apply {
            action = ACTION_STOP_ALL
        }
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(subtitle)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setSilent(true)
            .addAction(
                if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                getString(if (paused) R.string.action_resume else R.string.action_pause),
                togglePending
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.action_stop),
                stopPending
            )
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        stopAllEngines()
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "live_16d_engine_channel"
        const val NOTIFICATION_ID = 1601
        const val ACTION_START_CAPTURE = "com.example.action.START_CAPTURE"
        const val ACTION_START_PLAYBACK = "com.example.action.START_PLAYBACK"
        const val ACTION_SET_CAPTURE_MODE = "com.example.action.SET_CAPTURE_MODE"
        const val ACTION_TOGGLE_PAUSE = "com.example.action.TOGGLE_PAUSE"
        const val ACTION_STOP_ALL = "com.example.action.STOP_ALL"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_WET_ONLY = "extra_wet_only"

        @Volatile var sharedProcessor = Binaural16DProcessor(48_000)
        var sharedPlayerInstance: Binaural16DAudioPlayer? = null
        var statusListener: ((active: Boolean, paused: Boolean, status: String, silentHint: Boolean) -> Unit)? = null

        @Synchronized
        fun getProcessorForSampleRate(sampleRate: Int): Binaural16DProcessor {
            val current = sharedProcessor
            if (current.sampleRate == sampleRate) return current
            val next = Binaural16DProcessor(sampleRate).apply {
                updateParams(current.getParams())
                updateReverbParams(current.getReverbParams())
                updateLosslessParams(current.getLosslessParams())
                setWetOnlyMode(current.isWetOnlyMode())
            }
            sharedProcessor = next
            return next
        }
    }
}
