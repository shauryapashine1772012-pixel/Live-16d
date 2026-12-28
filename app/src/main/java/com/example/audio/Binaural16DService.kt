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
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Clean foreground service holding Live 16D AudioPlaybackCapture session and media notification controls.
 */
class Binaural16DService : Service() {

    companion object {
        private const val CHANNEL_ID = "live_16d_channel"
        private const val NOTIFICATION_ID = 1601

        const val ACTION_START_CAPTURE = "com.example.action.START_CAPTURE_16D"
        const val ACTION_TOGGLE_PAUSE = "com.example.action.TOGGLE_PAUSE_16D"
        const val ACTION_STOP = "com.example.action.STOP_16D"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        // Shared singleton processor & state callback hub for clean ViewModel binding
        val sharedProcessor: Binaural16DProcessor = Binaural16DProcessor(48_000)

        @Volatile
        var captureActive: Boolean = false
            private set

        @Volatile
        var capturePaused: Boolean = false
            private set

        @Volatile
        var statusCallback: ((running: Boolean, paused: Boolean, message: String?, drmSilent: Boolean) -> Unit)? = null

        fun startCaptureIntent(context: Context, resultCode: Int, data: Intent): Intent {
            return Intent(context, Binaural16DService::class.java).apply {
                action = ACTION_START_CAPTURE
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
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

                startForegroundCompat(buildNotification(isPaused = false))

                val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                val projection = projectionManager.getMediaProjection(resultCode, data)
                if (projection == null) {
                    notifyStatus(false, false, "Could not start media projection.", false)
                    stopSelf()
                    return START_NOT_STICKY
                }

                captureEngine?.stop()
                captureEngine = LiveCapture16DEngine(
                    processor = sharedProcessor,
                    onStateChanged = { running, message, drmSilent ->
                        captureActive = running
                        if (!running) capturePaused = false
                        notifyStatus(running, capturePaused, message, drmSilent)
                        if (!running) {
                            stopForeground(STOP_FOREGROUND_REMOVE)
                            stopSelf()
                        }
                    },
                ).also { it.start(projection) }
            }

            ACTION_TOGGLE_PAUSE -> {
                val engine = captureEngine
                if (engine != null && engine.isRunning) {
                    val nextPaused = !engine.isPaused
                    engine.setPaused(nextPaused)
                    capturePaused = nextPaused
                    val nm = getSystemService(NotificationManager::class.java)
                    nm?.notify(NOTIFICATION_ID, buildNotification(isPaused = nextPaused))
                    notifyStatus(true, nextPaused, if (nextPaused) "Live 16D paused" else "Live 16D active", false)
                }
            }

            ACTION_STOP -> {
                stopCaptureAndExit()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        captureEngine?.stop()
        captureEngine = null
        captureActive = false
        capturePaused = false
        notifyStatus(false, false, null, false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopCaptureAndExit() {
        captureEngine?.stop()
        captureEngine = null
        captureActive = false
        capturePaused = false
        notifyStatus(false, false, "Live 16D stopped", false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun notifyStatus(running: Boolean, paused: Boolean, message: String?, drmSilent: Boolean) {
        statusCallback?.invoke(running, paused, message, drmSilent)
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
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

    private fun buildNotification(isPaused: Boolean): Notification {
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
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(if (isPaused) "Paused • tap Resume to continue" else "Real-time HRTF spatial audio running")
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, toggleLabel, togglePausePi)
            .addAction(0, getString(R.string.notif_action_stop), stopPi)
            .build()
    }
}
