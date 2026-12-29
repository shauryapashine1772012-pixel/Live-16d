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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Low-latency, feedback-proof real-time AudioPlaybackCapture engine for Android 10+.
 * Uses a double firewall against self-capture howling/screaming loops:
 *  1) AudioPlaybackCaptureConfiguration.excludeUid(Process.myUid())
 *  2) AudioAttributes.ALLOW_CAPTURE_BY_NONE on our output AudioTrack
 * Also preserves odd-sample L/R carry alignment and zeroes buffers during silence bypass.
 */
class LiveCapture16DEngine(
    private val processorProvider: (sampleRate: Int) -> Binaural16DProcessor,
    private val onStatusChanged: (active: Boolean, status: String, silentHint: Boolean) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var activeProcessor: Binaural16DProcessor? = null
    private val isRunning = AtomicBoolean(false)
    private val stopDispatched = AtomicBoolean(false)

    @Volatile private var paused = false

    fun setPaused(isPaused: Boolean) {
        paused = isPaused
        activeProcessor?.setPaused(isPaused)
    }

    fun setWetOnlyMode(wetOnly: Boolean) {
        activeProcessor?.setWetOnlyMode(wetOnly)
    }

    @SuppressLint("MissingPermission")
    fun start(projection: MediaProjection, wetOnly: Boolean = true): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            dispatchStatus(false, "Live Apps capture requires Android 10 or newer", false)
            return false
        }
        stop(nonBlocking = false)
        stopDispatched.set(false)

        // Exclude our own UID so Android can NEVER feed our output back into AudioRecord (stops screaming loop!)
        val captureConfig = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .excludeUid(Process.myUid())
            .build()

        val chosenRate = pickSupportedSampleRate(captureConfig) ?: run {
            dispatchStatus(false, "Unable to initialize audio capture rate", false)
            return false
        }

        val minRecBuf = AudioRecord.getMinBufferSize(
            chosenRate,
            AudioFormat.CHANNEL_IN_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chosenRate / 10)

        val record = try {
            AudioRecord.Builder()
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(chosenRate)
                        .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minRecBuf * 2)
                .setAudioPlaybackCaptureConfig(captureConfig)
                .build()
        } catch (e: Exception) {
            dispatchStatus(false, "Capture failed: ${e.message ?: "permission denied"}", false)
            return false
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            dispatchStatus(false, "AudioRecord could not initialize", false)
            return false
        }

        val minPlayBuf = AudioTrack.getMinBufferSize(
            chosenRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chosenRate / 10)

        // Double firewall: forbid ANY AudioPlaybackCapture session from capturing our output AudioTrack!
        val attrBuilder = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            attrBuilder.setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE)
        }

        val trackBuilder = AudioTrack.Builder()
            .setAudioAttributes(attrBuilder.build())
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(chosenRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(minPlayBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            trackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        val track = trackBuilder.build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            record.release()
            track.release()
            dispatchStatus(false, "AudioTrack could not initialize", false)
            return false
        }
        try {
            track.setVolume(1.0f)
        } catch (_: Exception) {
        }

        val proc = processorProvider(chosenRate)
        activeProcessor = proc
        audioRecord = record
        audioTrack = track
        paused = false
        proc.setWetOnlyMode(wetOnly)
        proc.setPaused(false)
        proc.resetState()
        isRunning.set(true)

        val modeLabel = if (wetOnly) "Anti-Double ON" else "Full 16D ON"

        captureJob = scope.launch {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val chunkShorts = 1024
            val readBuf = ShortArray(chunkShorts)
            val alignedBuf = ShortArray(chunkShorts + 2)
            val outBuf = ShortArray(chunkShorts + 2)
            var hasCarry = false
            var carrySample: Short = 0
            var silentFrames = 0L
            var silenceHintSent = false

            try {
                record.startRecording()
                track.play()
                dispatchStatus(true, "$modeLabel · ${chosenRate / 1000} kHz", false)

                while (isActive && isRunning.get()) {
                    val read = record.read(readBuf, 0, chunkShorts, AudioRecord.READ_BLOCKING)
                    if (read <= 0) {
                        if (read == AudioRecord.ERROR_INVALID_OPERATION || read == AudioRecord.ERROR_BAD_VALUE) {
                            break
                        }
                        continue
                    }

                    var offset = 0
                    if (hasCarry) {
                        alignedBuf[0] = carrySample
                        offset = 1
                        hasCarry = false
                    }

                    val totalSamples = offset + read
                    val usableSamples = totalSamples and 1.inv()
                    if (totalSamples > usableSamples) {
                        carrySample = readBuf[read - 1]
                        hasCarry = true
                    }

                    val copyFromRead = usableSamples - offset
                    if (copyFromRead > 0) {
                        System.arraycopy(readBuf, 0, alignedBuf, offset, copyFromRead)
                    }

                    if (usableSamples <= 0) continue

                    var maxAmp = 0
                    for (i in 0 until usableSamples) {
                        val a = abs(alignedBuf[i].toInt())
                        if (a > maxAmp) maxAmp = a
                    }

                    if (maxAmp < 12) {
                        silentFrames += usableSamples / 2
                        alignedBuf.fill(0, 0, usableSamples)
                        if (silentFrames > chosenRate * 3L && !silenceHintSent) {
                            silenceHintSent = true
                            dispatchStatus(
                                true,
                                "Waiting for capturable app audio…",
                                true
                            )
                        }
                    } else {
                        silentFrames = 0L
                        if (silenceHintSent) {
                            silenceHintSent = false
                            dispatchStatus(true, "$modeLabel · ${chosenRate / 1000} kHz", false)
                        }
                    }

                    if (!paused) {
                        val frames = usableSamples / 2
                        proc.processStereoShorts(alignedBuf, outBuf, frames)
                        track.write(outBuf, 0, usableSamples, AudioTrack.WRITE_BLOCKING)
                    }
                }
            } catch (e: Exception) {
                dispatchStatus(false, "Capture stopped: ${e.message ?: "error"}", false)
            } finally {
                cleanupResources()
                isRunning.set(false)
                if (!stopDispatched.getAndSet(true)) {
                    dispatchStatus(false, "Ready for Live Apps capture", false)
                }
            }
        }
        return true
    }

    @SuppressLint("MissingPermission")
    private fun pickSupportedSampleRate(config: AudioPlaybackCaptureConfiguration): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val candidates = intArrayOf(48_000, 44_100)
        for (rate in candidates) {
            val minBuf = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) continue
            try {
                val probe = AudioRecord.Builder()
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setAudioPlaybackCaptureConfig(config)
                    .build()
                val ok = probe.state == AudioRecord.STATE_INITIALIZED
                probe.release()
                if (ok) return rate
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun stop(nonBlocking: Boolean = true) {
        isRunning.set(false)
        paused = false
        captureJob?.cancel()
        captureJob = null
        activeProcessor = null
        if (nonBlocking) {
            scope.launch { cleanupResources() }
        } else {
            cleanupResources()
        }
        if (!stopDispatched.getAndSet(true)) {
            dispatchStatus(false, "Ready for Live Apps capture", false)
        }
    }

    private fun cleanupResources() {
        val rec = audioRecord
        audioRecord = null
        if (rec != null) {
            try {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop()
            } catch (_: IllegalStateException) {
            } finally {
                try {
                    rec.release()
                } catch (_: Exception) {
                }
            }
        }
        val trk = audioTrack
        audioTrack = null
        if (trk != null) {
            try {
                if (trk.playState == AudioTrack.PLAYSTATE_PLAYING) trk.pause()
                trk.flush()
            } catch (_: IllegalStateException) {
            } finally {
                try {
                    trk.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun dispatchStatus(active: Boolean, status: String, silentHint: Boolean) {
        mainHandler.post {
            onStatusChanged(active, status, silentHint)
        }
    }

    fun isActive(): Boolean = isRunning.get()
}
