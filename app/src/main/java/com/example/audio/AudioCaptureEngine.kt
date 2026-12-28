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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Clean, zero-feedback real-time internal audio capture + True IRS Reverb + Ping-Pong Echo engine
 * (Android 10+ / API 29+).
 *
 * Studio reliability hardening:
 * - URGENT_AUDIO thread priority + generous 16x jitter buffers eliminate crackling & underruns
 * - Prefilled silent startup + 45ms smooth fade-in ramp eliminate start pops/noise bursts
 * - MediaProjection.Callback registered cleanly for Android 14/15 system-stop resilience
 * - ALLOW_CAPTURE_BY_NONE + excludeUid(myUid()) prevent any OS feedback loop
 * - Clean `wetOnly = true` mode prevents dry doubling/phasing noise while 16D rotates natively
 */
class AudioCaptureEngine(
    private val getParams: () -> AudioDspParams,
    private val getOrbitAngleRad: () -> Float,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var captureJob: Job? = null
    private var activeProjection: MediaProjection? = null
    private var activeCallback: MediaProjection.Callback? = null

    @Volatile
    private var activeRecorder: AudioRecord? = null

    @Volatile
    var preferredSampleRate: Int = 48000

    private val _isCapturing = MutableStateFlow(false)
    val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    private val _captureLevel = MutableStateFlow(0f)
    val captureLevel: StateFlow<Float> = _captureLevel.asStateFlow()

    private val _captureStatus = MutableStateFlow("Off — using system DSP rack")
    val captureStatus: StateFlow<String> = _captureStatus.asStateFlow()

    val isSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    @SuppressLint("MissingPermission")
    fun startCapture(mediaProjection: MediaProjection) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            _captureStatus.value = "Requires Android 10+ (API 29)"
            return
        }
        stopCapture()
        activeProjection = mediaProjection
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                if (activeProjection === mediaProjection) {
                    stopCapture()
                }
            }
        }
        activeCallback = callback
        runCatching {
            mediaProjection.registerCallback(callback, Handler(Looper.getMainLooper()))
        }

        _isCapturing.value = true
        _captureStatus.value = "Starting clean True IRS..."

        captureJob = scope.launch {
            runCaptureLoop(mediaProjection)
        }
    }

    fun stopCapture() {
        _isCapturing.value = false
        runCatching { activeRecorder?.stop() }
        captureJob?.cancel()
        captureJob = null
        activeRecorder = null
        val proj = activeProjection
        val cb = activeCallback
        activeProjection = null
        activeCallback = null
        if (proj != null && cb != null) {
            runCatching { proj.unregisterCallback(cb) }
        }
        runCatching { proj?.stop() }
        _captureLevel.value = 0f
        _captureStatus.value = "Off — using system DSP rack"
    }

    fun reportStatus(message: String) {
        _captureStatus.value = message
    }

    @SuppressLint("MissingPermission")
    private fun runCaptureLoop(projection: MediaProjection) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return

        // Promote thread priority to eliminate scheduling pops & crackles
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }

        val sampleRate = chooseSupportedSampleRate()
        val framesPerBuffer = 1024
        val bytesPerFrame = 4 // stereo 16-bit PCM

        val minRecBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val recBufBytes = maxOf(minRecBuf * 2, framesPerBuffer * bytesPerFrame * 8).coerceAtLeast(32768)

        val minPlayBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val playBufBytes = maxOf(minPlayBuf * 2, framesPerBuffer * bytesPerFrame * 8).coerceAtLeast(32768)

        val config = runCatching {
            AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .excludeUid(Process.myUid())
                .build()
        }.onFailure { e ->
            _captureStatus.value = "Capture blocked: ${e.javaClass.simpleName}"
            _isCapturing.value = false
        }.getOrNull() ?: return

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
            .build()

        val recorder = runCatching {
            AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(recBufBytes)
                .setAudioPlaybackCaptureConfig(config)
                .build()
        }.onFailure { e ->
            _captureStatus.value = "AudioRecord unavailable: ${e.javaClass.simpleName}"
            _isCapturing.value = false
        }.getOrNull() ?: return

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            _captureStatus.value = "Capture init failed — retry Enable IRS"
            _isCapturing.value = false
            return
        }

        // OS-level anti-feedback flag: guarantees our reverb output can NEVER be recaptured
        val outAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE)
            .build()

        val player = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(outAttrs)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(playBufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()

        if (player == null || player.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { player?.release() }
            runCatching { recorder.release() }
            _captureStatus.value = "AudioTrack init failed"
            _isCapturing.value = false
            return
        }

        val processor = IrsReverbProcessor(sampleRate)
        val inPcm = ShortArray(framesPerBuffer * 2)
        val outPcm = ShortArray(framesPerBuffer * 2)
        val bufL = FloatArray(framesPerBuffer)
        val bufR = FloatArray(framesPerBuffer)
        var silentBuffers = 0
        var fadeSamplesDone = 0
        val fadeTotalSamples = (sampleRate * 0.045f).toInt().coerceAtLeast(512)

        try {
            activeRecorder = recorder
            // Pre-fill silence so AudioTrack starts smoothly without an initial pop
            player.write(outPcm, 0, outPcm.size)
            recorder.startRecording()
            player.play()
            _captureStatus.value = "True IRS ON (${sampleRate / 1000} kHz clean wet-only)"

            while (scope.isActive && _isCapturing.value) {
                val shortsRead = recorder.read(inPcm, 0, inPcm.size, AudioRecord.READ_BLOCKING)
                if (shortsRead < 0) {
                    _captureStatus.value = "Capture ended by system ($shortsRead)"
                    break
                }
                if (shortsRead <= 1) continue

                val frames = (shortsRead / 2).coerceAtMost(framesPerBuffer)
                var inputPeak = 0f
                for (i in 0 until frames) {
                    val l = inPcm[i * 2] / 32768f
                    val r = inPcm[i * 2 + 1] / 32768f
                    bufL[i] = l
                    bufR[i] = r
                    val m = maxOf(kotlin.math.abs(l), kotlin.math.abs(r))
                    if (m > inputPeak) inputPeak = m
                }

                if (inputPeak < 0.002f) {
                    silentBuffers++
                    if (silentBuffers == 80) {
                        _captureStatus.value = "True IRS ready — play non-DRM audio"
                    }
                } else {
                    if (silentBuffers >= 80) {
                        _captureStatus.value = "True IRS ON (${sampleRate / 1000} kHz clean wet-only)"
                    }
                    silentBuffers = 0
                }

                val p = getParams()
                val peak = if (p.engineEnabled) {
                    processor.processStereoBuffer(
                        inOutL = bufL,
                        inOutR = bufR,
                        frames = frames,
                        params = p,
                        orbitAngleRad = getOrbitAngleRad(),
                        wetOnly = true,
                    )
                } else {
                    bufL.fill(0f, 0, frames)
                    bufR.fill(0f, 0, frames)
                    0f
                }

                for (i in 0 until frames) {
                    val env = if (fadeSamplesDone < fadeTotalSamples) {
                        val g = fadeSamplesDone.toFloat() / fadeTotalSamples.toFloat()
                        fadeSamplesDone++
                        g
                    } else {
                        1f
                    }
                    outPcm[i * 2] = (bufL[i] * env * 27000f).toInt().coerceIn(-31500, 31500).toShort()
                    outPcm[i * 2 + 1] = (bufR[i] * env * 27000f).toInt().coerceIn(-31500, 31500).toShort()
                }
                val written = player.write(outPcm, 0, frames * 2)
                if (written < 0) break
                _captureLevel.value = peak
            }
        } catch (e: Throwable) {
            _captureStatus.value = "Capture stopped: ${e.javaClass.simpleName}"
        } finally {
            if (activeRecorder === recorder) activeRecorder = null
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            runCatching { player.stop() }
            runCatching { player.release() }
            _captureLevel.value = 0f
            _isCapturing.value = false
        }
    }

    private fun chooseSupportedSampleRate(): Int {
        val candidates = if (preferredSampleRate == 44100) {
            intArrayOf(44100, 48000)
        } else {
            intArrayOf(48000, 44100)
        }
        for (sr in candidates) {
            val minSize = AudioRecord.getMinBufferSize(
                sr,
                AudioFormat.CHANNEL_IN_STEREO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minSize > 0) return sr
        }
        return 44100
    }
}
