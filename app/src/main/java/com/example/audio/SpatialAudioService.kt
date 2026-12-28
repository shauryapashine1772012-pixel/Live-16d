package com.example.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.app.Activity
import android.media.audiofx.AudioEffect
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Persistent foreground service keeping Live 16D audio effects running across all apps.
 * Supports both system-wide DSP racks (session 0 + ADB `dumpsys audio` polling) and
 * Android 10+ MediaProjection AudioPlaybackCapture for true IRS convolution reverb.
 */
class SpatialAudioService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var scanJob: Job? = null

    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
            val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) ?: "Audio App"
            if (sessionId <= 0) return

            when (action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                    GlobalAudioEngine.attachExternalSession(sessionId, pkg)
                    updateNotification()
                }
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                    GlobalAudioEngine.detachExternalSession(sessionId)
                    updateNotification()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        GlobalAudioEngine.configureNativeSampleRate(applicationContext)
        createNotificationChannel()

        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        ContextCompat.registerReceiver(
            this,
            sessionReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        var promoteToMediaProjection = false

        when (intent?.action) {
            ACTION_STOP -> {
                stopScannerLoop()
                GlobalAudioEngine.captureEngine.stopCapture()
                val updated = GlobalAudioEngine.params.value.copy(engineEnabled = false)
                GlobalAudioEngine.updateParams(updated)
                GlobalAudioEngine.setServiceRunning(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START_CAPTURE -> {
                promoteToMediaProjection = true
                // Android 14+ requires startForeground with mediaProjection type BEFORE getMediaProjection()
                startForegroundInternal(includeProjection = true)
                val resultCode = intent.getIntExtra(EXTRA_PROJECTION_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    resultCode == Activity.RESULT_OK && resultData != null
                ) {
                    val mpm = getSystemService(MediaProjectionManager::class.java)
                    val projection = runCatching { mpm?.getMediaProjection(resultCode, resultData) }
                        .onFailure { e ->
                            GlobalAudioEngine.captureEngine.reportStatus("Projection error: ${e.javaClass.simpleName}")
                        }
                        .getOrNull()
                    if (projection != null) {
                        val updated = GlobalAudioEngine.params.value.copy(engineEnabled = true)
                        GlobalAudioEngine.updateParams(updated)
                        GlobalAudioEngine.setServiceRunning(true)
                        GlobalAudioEngine.captureEngine.startCapture(projection)
                        startScannerLoop()
                    } else {
                        promoteToMediaProjection = false
                        GlobalAudioEngine.captureEngine.reportStatus("Live Reverb denied — tap Enable Reverb")
                    }
                } else {
                    promoteToMediaProjection = false
                }
            }
            ACTION_STOP_CAPTURE -> {
                GlobalAudioEngine.captureEngine.stopCapture()
            }
            ACTION_TOGGLE -> {
                val current = GlobalAudioEngine.params.value
                GlobalAudioEngine.updateParams(current.copy(engineEnabled = !current.engineEnabled))
                if (GlobalAudioEngine.params.value.engineEnabled) {
                    startScannerLoop()
                } else {
                    stopScannerLoop()
                }
            }
            ACTION_SCAN_NOW -> {
                serviceScope.launch { runSingleScan() }
            }
            ACTION_REFRESH -> {
                // Just refresh notification text
            }
            else -> {
                GlobalAudioEngine.setServiceRunning(true)
                startScannerLoop()
            }
        }

        val keepProjectionType = promoteToMediaProjection || GlobalAudioEngine.captureEngine.isCapturing.value
        startForegroundInternal(includeProjection = keepProjectionType)
        return START_STICKY
    }

    private fun startForegroundInternal(includeProjection: Boolean) {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (includeProjection) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            }
            runCatching {
                startForeground(NOTIFICATION_ID, notification, type)
            }.onFailure {
                runCatching {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                    )
                }.onFailure {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onDestroy() {
        stopScannerLoop()
        GlobalAudioEngine.captureEngine.stopCapture()
        serviceScope.cancel()
        runCatching { unregisterReceiver(sessionReceiver) }
        GlobalAudioEngine.setServiceRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startScannerLoop() {
        if (scanJob?.isActive == true) return
        scanJob = serviceScope.launch {
            while (isActive && GlobalAudioEngine.params.value.engineEnabled) {
                runSingleScan()
                delay(2500L)
            }
        }
    }

    private fun stopScannerLoop() {
        scanJob?.cancel()
        scanJob = null
    }

    private suspend fun runSingleScan() {
        val result = AdbSessionScanner.scanActiveSessions(applicationContext)
        GlobalAudioEngine.updateAdbScanStatus(result.statusText)
        if (result.sessions.isNotEmpty()) {
            GlobalAudioEngine.syncDiscoveredSessions(result.sessions)
            updateNotification()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val p = GlobalAudioEngine.params.value
        val activeSessions = GlobalAudioEngine.runtime.value.activeSessions.size
        val capturing = GlobalAudioEngine.captureEngine.isCapturing.value

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, SpatialAudioService::class.java).apply { action = ACTION_TOGGLE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, SpatialAudioService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = when {
            capturing && p.engineEnabled -> "Live 16D • Built-In Reverb ON"
            p.engineEnabled -> getString(R.string.notification_title_active)
            else -> getString(R.string.notification_title_paused)
        }
        val decaySec = String.format(java.util.Locale.US, "%.1fs", p.decayTimeMs / 1000f)
        val splitLabel = if (p.splitBandEnabled) "Vocal/Bass Split" else "Classic 16D"
        val content = "$splitLabel • ${p.space.label} $decaySec • $activeSessions session(s)"

        val toggleLabel = if (p.engineEnabled) {
            getString(R.string.notification_action_pause)
        } else {
            getString(R.string.notification_action_resume)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, toggleLabel, toggleIntent)
            .addAction(0, getString(R.string.notification_action_stop), stopIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "live16d_engine_channel"
        const val NOTIFICATION_ID = 1601
        const val ACTION_START = "com.example.audio.ACTION_START"
        const val ACTION_START_CAPTURE = "com.example.audio.ACTION_START_CAPTURE"
        const val ACTION_STOP_CAPTURE = "com.example.audio.ACTION_STOP_CAPTURE"
        const val ACTION_TOGGLE = "com.example.audio.ACTION_TOGGLE"
        const val ACTION_SCAN_NOW = "com.example.audio.ACTION_SCAN_NOW"
        const val ACTION_REFRESH = "com.example.audio.ACTION_REFRESH"
        const val ACTION_STOP = "com.example.audio.ACTION_STOP"
        const val EXTRA_PROJECTION_CODE = "extra_projection_code"
        const val EXTRA_PROJECTION_DATA = "extra_projection_data"

        fun start(context: Context) {
            val intent = Intent(context, SpatialAudioService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startCapture(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, SpatialAudioService::class.java).apply {
                action = ACTION_START_CAPTURE
                putExtra(EXTRA_PROJECTION_CODE, resultCode)
                putExtra(EXTRA_PROJECTION_DATA, data)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopCapture(context: Context) {
            if (!GlobalAudioEngine.runtime.value.serviceRunning) return
            val intent = Intent(context, SpatialAudioService::class.java).apply {
                action = ACTION_STOP_CAPTURE
            }
            runCatching { context.startService(intent) }
        }

        fun scanNow(context: Context) {
            if (!GlobalAudioEngine.runtime.value.serviceRunning) return
            val intent = Intent(context, SpatialAudioService::class.java).apply {
                action = ACTION_SCAN_NOW
            }
            runCatching { context.startService(intent) }
        }

        fun refresh(context: Context) {
            if (!GlobalAudioEngine.runtime.value.serviceRunning) return
            val intent = Intent(context, SpatialAudioService::class.java).apply {
                action = ACTION_REFRESH
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, SpatialAudioService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
