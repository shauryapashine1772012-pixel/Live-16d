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
import android.media.audiofx.AudioEffect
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
 * Combines broadcast session capture with automatic ADB `dumpsys audio` polling (when
 * android.permission.DUMP is granted) so YouTube, Spotify, Instagram, Chrome & games
 * all receive live 16D panning, EQ, bass, virtualizer, and reverb effects.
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
        when (intent?.action) {
            ACTION_STOP -> {
                stopScannerLoop()
                val updated = GlobalAudioEngine.params.value.copy(engineEnabled = false)
                GlobalAudioEngine.updateParams(updated)
                GlobalAudioEngine.setServiceRunning(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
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

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopScannerLoop()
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

        val title = if (p.engineEnabled) {
            getString(R.string.notification_title_active)
        } else {
            getString(R.string.notification_title_paused)
        }
        val decaySec = String.format(java.util.Locale.US, "%.1fs", p.decayTimeMs / 1000f)
        val content = "${p.space.label} • Decay $decaySec • Echo ${p.echoDelayMs.toInt()}ms • $activeSessions session(s)"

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
        const val ACTION_TOGGLE = "com.example.audio.ACTION_TOGGLE"
        const val ACTION_SCAN_NOW = "com.example.audio.ACTION_SCAN_NOW"
        const val ACTION_REFRESH = "com.example.audio.ACTION_REFRESH"
        const val ACTION_STOP = "com.example.audio.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context, SpatialAudioService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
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
