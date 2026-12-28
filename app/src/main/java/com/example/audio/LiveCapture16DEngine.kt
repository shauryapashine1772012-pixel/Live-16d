package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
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
 * Lag-free Android 10+ (API 29+) real-time AudioPlaybackCapture engine.
 *
 * Fixes & optimizations over basic capture loops:
 * - Queries device native output sample rate (48 kHz primary, 44.1 kHz fallback)
 * - Uses PERFORMANCE_MODE_LOW_LATENCY + jitter-safe DMA buffers
 * - Captures USAGE_MEDIA, USAGE_GAME, and USAGE_UNKNOWN (supports more browsers/players)
 * - Prevents L/R channel swap on odd-sized partial reads via carry sample
 * - Eliminates main-thread freeze/jank on stop() (non-blocking teardown signal)
 * - Checks STATE_INITIALIZED cleanly and preserves real error messages
 * - Zero heap allocations inside the hot audio loop
 */
class LiveCapture16DEngine(
    private val context: Context,
    private val processor: Binaural16DProcessor,
    private val onStateChanged: (running: Boolean, message: String?, drmSilentHint: Boolean) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private val stopDispatched = AtomicBoolean(false)

    @Volatile
    private var workerThread: Thread? = null

    @Volatile
    private var activeProjection: MediaProjection? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stop(nonBlocking = true)
        }
    }

    val isRunning: Boolean
        get() = running.get()

    val isPaused: Boolean
        get() = paused.get()

    private fun dispatchState(isRunning: Boolean, message: String?, drmSilent: Boolean) {
        mainHandler.post {
            onStateChanged(isRunning, message, drmSilent)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    fun start(projection: MediaProjection) {
        stop(nonBlocking = true)
        stopDispatched.set(false)
        activeProjection = projection
        runCatching {
            projection.registerCallback(projectionCallback, mainHandler)
        }

        processor.resetState()
        processor.setPaused(false)
        paused.set(false)
        running.set(true)

        val preferredRate = resolveNativeSampleRate()

        workerThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            var audioRecord: AudioRecord? = null
            var audioTrack: AudioTrack? = null
            var exitMessage: String? = null

            try {
                val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .excludeUid(Process.myUid())
                    .build()

                // Try native rate first (48 kHz -> 44.1 kHz fallback)
                val candidates = if (preferredRate == 48_000) intArrayOf(48_000, 44_100) else intArrayOf(44_100, 48_000)
                var chosenRate = 48_000
                var initError: String? = null

                for (rate in candidates) {
                    val minRecBytes = AudioRecord.getMinBufferSize(
                        rate,
                        AudioFormat.CHANNEL_IN_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    )
                    val minPlayBytes = AudioTrack.getMinBufferSize(
                        rate,
                        AudioFormat.CHANNEL_OUT_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    )
                    if (minRecBytes <= 0 || minPlayBytes <= 0) continue

                    val recBufBytes = (minRecBytes * 3).coerceIn(16_384, 65_536)
                    val playBufBytes = (minPlayBytes * 2).coerceIn(12_288, 49_152)

                    val testRec = runCatching {
                        AudioRecord.Builder()
                            .setAudioFormat(
                                AudioFormat.Builder()
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setSampleRate(rate)
                                    .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                                    .build()
                            )
                            .setBufferSizeInBytes(recBufBytes)
                            .setAudioPlaybackCaptureConfig(config)
                            .build()
                    }.getOrNull()

                    if (testRec == null || testRec.state != AudioRecord.STATE_INITIALIZED) {
                        runCatching { testRec?.release() }
                        initError = "System audio capture could not initialize at ${rate / 1000} kHz."
                        continue
                    }

                    val testTrack = runCatching {
                        AudioTrack.Builder()
                            .setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                    .build()
                            )
                            .setAudioFormat(
                                AudioFormat.Builder()
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setSampleRate(rate)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                                    .build()
                            )
                            .setBufferSizeInBytes(playBufBytes)
                            .setTransferMode(AudioTrack.MODE_STREAM)
                            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                            .build()
                    }.getOrNull()

                    if (testTrack == null || testTrack.state != AudioTrack.STATE_INITIALIZED) {
                        runCatching { testRec.release() }
                        runCatching { testTrack?.release() }
                        initError = "Low-latency audio output failed to initialize."
                        continue
                    }

                    audioRecord = testRec
                    audioTrack = testTrack
                    chosenRate = rate
                    break
                }

                if (audioRecord == null || audioTrack == null) {
                    throw IllegalStateException(initError ?: "Live app capture is unavailable on this device. Try My Song for pure 16D.")
                }

                audioRecord.startRecording()
                if (audioRecord.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    throw IllegalStateException("Audio capture permission blocked by system.")
                }
                audioTrack.play()

                dispatchState(true, "Live 16D active (${chosenRate / 1000} kHz • low-latency)", false)

                // Low-latency 256-frame chunks (~5.3 ms @ 48 kHz) keep response crisp and lag-free
                val framesPerRead = 256
                val samplesPerRead = framesPerRead * 2
                val rawReadBuf = ShortArray(samplesPerRead)
                val alignedBuf = ShortArray(samplesPerRead + 2)
                var hasCarry = false
                var carrySample: Short = 0

                // Brief silent warmup avoids startup click
                audioTrack.write(rawReadBuf, 0, rawReadBuf.size, AudioTrack.WRITE_BLOCKING)

                var silentReads = 0
                var lastSilentFlag = false
                var consecutiveErrors = 0
                var activeAudioNotified = false

                while (running.get()) {
                    val readSamples = audioRecord.read(rawReadBuf, 0, rawReadBuf.size, AudioRecord.READ_BLOCKING)
                    if (readSamples < 0) {
                        consecutiveErrors++
                        if (consecutiveErrors > 12) {
                            exitMessage = "Live capture interrupted by system audio."
                            break
                        }
                        Thread.sleep(6L)
                        continue
                    }
                    if (readSamples == 0) {
                        Thread.sleep(3L)
                        continue
                    }
                    consecutiveErrors = 0

                    // Preserve L/R stereo alignment even if AudioRecord returns an odd sample count
                    var writeIdx = 0
                    if (hasCarry) {
                        alignedBuf[writeIdx++] = carrySample
                        hasCarry = false
                    }
                    System.arraycopy(rawReadBuf, 0, alignedBuf, writeIdx, readSamples)
                    val totalAvailable = writeIdx + readSamples
                    val usableSamples = if ((totalAvailable and 1) != 0) {
                        carrySample = alignedBuf[totalAvailable - 1]
                        hasCarry = true
                        totalAvailable - 1
                    } else {
                        totalAvailable
                    }

                    if (usableSamples <= 0) continue
                    val frames = usableSamples ushr 1

                    var maxSample = 0
                    var s = 0
                    while (s < usableSamples) {
                        val v = abs(alignedBuf[s].toInt())
                        if (v > maxSample) maxSample = v
                        s += 2 // check every other sample for fast silent detection
                    }

                    if (maxSample < 14) {
                        silentReads++
                        // Skip heavy DSP on pure digital silence when paused or idle to save battery & CPU
                        if (silentReads > 40) {
                            audioTrack.write(alignedBuf, 0, usableSamples, AudioTrack.WRITE_BLOCKING)
                            val silentWarning = silentReads > 360 // ~2s of silence
                            if (silentWarning != lastSilentFlag) {
                                lastSilentFlag = silentWarning
                                activeAudioNotified = false
                                dispatchState(
                                    true,
                                    if (silentWarning) {
                                        "No app audio detected (play media or try My Song for pure 16D)"
                                    } else {
                                        "Live 16D active (${chosenRate / 1000} kHz)"
                                    },
                                    silentWarning,
                                )
                            }
                            continue
                        }
                    } else {
                        silentReads = 0
                        if (lastSilentFlag || !activeAudioNotified) {
                            lastSilentFlag = false
                            activeAudioNotified = true
                            dispatchState(true, "Capturing live audio • ${chosenRate / 1000} kHz HD", false)
                        }
                    }

                    if (paused.get()) {
                        alignedBuf.fill(0, 0, usableSamples)
                    } else {
                        processor.processInterleavedPcm16(alignedBuf, frames)
                    }

                    audioTrack.write(alignedBuf, 0, usableSamples, AudioTrack.WRITE_BLOCKING)
                }
            } catch (err: Throwable) {
                if (running.get()) {
                    exitMessage = err.message ?: "Live capture failed to start."
                }
            } finally {
                running.set(false)
                runCatching { audioRecord?.stop() }
                runCatching { audioRecord?.release() }
                runCatching { audioTrack?.pause() }
                runCatching { audioTrack?.flush() }
                runCatching { audioTrack?.stop() }
                runCatching { audioTrack?.release() }

                val proj = activeProjection
                activeProjection = null
                if (proj != null) {
                    runCatching { proj.unregisterCallback(projectionCallback) }
                    runCatching { proj.stop() }
                }

                if (stopDispatched.compareAndSet(false, true)) {
                    dispatchState(false, exitMessage, false)
                }
            }
        }, "Live16DCaptureWorker").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun setPaused(isPaused: Boolean) {
        paused.set(isPaused)
        processor.setPaused(isPaused)
    }

    fun stop(nonBlocking: Boolean = true) {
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
        if (!nonBlocking && t != null && t !== Thread.currentThread()) {
            runCatching { t.join(250L) }
        }

        if (wasRunning && nonBlocking && stopDispatched.compareAndSet(false, true)) {
            dispatchState(false, "Live 16D stopped", false)
        }
    }

    private fun resolveNativeSampleRate(): Int {
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val prop = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
            if (prop == 44_100 || prop == 48_000) prop else 48_000
        }.getOrDefault(48_000)
    }
}
