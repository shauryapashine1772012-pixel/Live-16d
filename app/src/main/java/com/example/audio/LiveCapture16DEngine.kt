package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.annotation.RequiresApi
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Android 10+ (API 29+) real-time system AudioPlaybackCapture engine routed cleanly through
 * [Binaural16DProcessor] with anti-feedback exclusion and silent DRM detection.
 */
class LiveCapture16DEngine(
    private val processor: Binaural16DProcessor,
    private val onStateChanged: (running: Boolean, message: String?, drmSilentHint: Boolean) -> Unit,
) {
    private val sampleRate = 48_000
    private val running = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)

    private var workerThread: Thread? = null
    private var activeProjection: MediaProjection? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stop()
        }
    }

    val isRunning: Boolean
        get() = running.get()

    val isPaused: Boolean
        get() = paused.get()

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    fun start(projection: MediaProjection) {
        stop()
        activeProjection = projection
        projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

        processor.resetState()
        processor.setPaused(false)
        paused.set(false)
        running.set(true)

        workerThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            var audioRecord: AudioRecord? = null
            var audioTrack: AudioTrack? = null

            try {
                val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .excludeUid(Process.myUid())
                    .build()

                val minRecBytes = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(4096)

                audioRecord = AudioRecord.Builder()
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(minRecBytes * 2)
                    .setAudioPlaybackCaptureConfig(config)
                    .build()

                val minPlayBytes = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(4096)

                audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(minPlayBytes * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                audioRecord.startRecording()
                audioTrack.play()

                onStateChanged(true, "Live 16D capture active", false)

                val framesPerRead = 512
                val pcm = ShortArray(framesPerRead * 2)
                var silentReads = 0
                var lastSilentFlag = false

                // Short silent pre-roll to avoid startup pop
                val silentWarmup = ShortArray(framesPerRead * 2)
                audioTrack.write(silentWarmup, 0, silentWarmup.size, AudioTrack.WRITE_BLOCKING)

                while (running.get()) {
                    val readSamples = audioRecord.read(pcm, 0, pcm.size, AudioRecord.READ_BLOCKING)
                    if (readSamples <= 0) {
                        Thread.sleep(10L)
                        continue
                    }

                    val frames = readSamples / 2
                    var maxSample = 0
                    for (s in 0 until readSamples) {
                        val v = abs(pcm[s].toInt())
                        if (v > maxSample) maxSample = v
                    }

                    if (maxSample < 12) {
                        silentReads++
                    } else {
                        silentReads = 0
                    }
                    val silentWarning = silentReads > 180 // ~2 seconds of complete digital silence
                    if (silentWarning != lastSilentFlag) {
                        lastSilentFlag = silentWarning
                        onStateChanged(
                            true,
                            if (silentWarning) "No capturable audio (play media or use My Song for pure 16D)" else "Live 16D capture active",
                            silentWarning,
                        )
                    }

                    if (paused.get()) {
                        pcm.fill(0)
                    } else {
                        processor.processInterleavedPcm16(pcm, frames)
                    }
                    audioTrack.write(pcm, 0, frames * 2, AudioTrack.WRITE_BLOCKING)
                }
            } catch (err: Throwable) {
                if (running.get()) {
                    onStateChanged(false, err.message ?: "Live capture failed to start.", false)
                }
            } finally {
                running.set(false)
                runCatching { audioRecord?.stop() }
                runCatching { audioRecord?.release() }
                runCatching { audioTrack?.stop() }
                runCatching { audioTrack?.release() }
                onStateChanged(false, null, false)
            }
        }, "Binaural16DLiveCapture").apply {
            isDaemon = true
            start()
        }
    }

    fun setPaused(isPaused: Boolean) {
        paused.set(isPaused)
        processor.setPaused(isPaused)
    }

    fun stop() {
        val wasRunning = running.getAndSet(false)
        paused.set(false)
        val proj = activeProjection
        activeProjection = null
        if (proj != null) {
            runCatching { proj.unregisterCallback(projectionCallback) }
            runCatching { proj.stop() }
        }
        val t = workerThread
        workerThread = null
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(500L) }
        }
        if (wasRunning) {
            onStateChanged(false, null, false)
        }
    }
}
