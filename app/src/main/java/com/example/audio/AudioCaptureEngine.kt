package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.projection.MediaProjection
import android.os.Build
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
 * Anti-noise / anti-feedback architecture:
 * - Uses Android's native 48 kHz HAL mixer sample rate (falling back to 44.1 kHz if needed) so
 *   AudioFlinger doesn't introduce harsh real-time resampling hiss.
 * - Marks the output AudioTrack with ALLOW_CAPTURE_BY_NONE + excludeUid(myUid()) so even OEM ROMs
 *   that ignore excludeUid can never create a screaming feedback loop.
 * - Runs [IrsReverbProcessor] in clean `wetOnly = true` mode so the source app plays natively with
 *   16D DynamicsProcessing panning while Live Capture adds pure, phase-free IRS reverb & echo.
 */
class AudioCaptureEngine(
    private val getParams: () -> AudioDspParams,
    private val getOrbitAngleRad: () -> Float,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var captureJob: Job? = null
    private var activeProjection: MediaProjection? = null
    @Volatile
    private var activeRecorder: AudioRecord? = null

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
        runCatching { activeProjection?.stop() }
        activeProjection = null
        _captureLevel.value = 0f
        _captureStatus.value = "Off — using system DSP rack"
    }

    @SuppressLint("MissingPermission")
    private fun runCaptureLoop(projection: MediaProjection) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return

        // Prefer 48 kHz native Android mixer rate to eliminate resampling static/crackling
        val sampleRate = chooseSupportedSampleRate()
        val framesPerBuffer = 512
        val minRecBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(framesPerBuffer * 8)

        val minPlayBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(framesPerBuffer * 8)

        val config = runCatching {
            AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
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
                .setBufferSizeInBytes(minRecBuf)
                .setAudioPlaybackCaptureConfig(config)
                .build()
        }.onFailure { e ->
            _captureStatus.value = "AudioRecord unavailable: ${e.javaClass.simpleName}"
            _isCapturing.value = false
        }.getOrNull() ?: return

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            _captureStatus.value = "Capture init failed — check permission"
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
                .setBufferSizeInBytes(minPlayBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()

        if (player == null) {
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

        try {
            activeRecorder = recorder
            recorder.startRecording()
            player.play()
            _captureStatus.value = "True IRS ON (${sampleRate / 1000} kHz clean wet-only)"

            while (scope.isActive && _isCapturing.value) {
                val shortsRead = recorder.read(inPcm, 0, inPcm.size, AudioRecord.READ_BLOCKING)
                if (shortsRead <= 1) continue

                // Always align strictly to complete L/R stereo frames to avoid channel swap static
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
                    if (silentBuffers == 140) {
                        _captureStatus.value = "True IRS ready (play music to hear reverb)"
                    }
                } else {
                    if (silentBuffers >= 140) {
                        _captureStatus.value = "True IRS ON (${sampleRate / 1000} kHz clean wet-only)"
                    }
                    silentBuffers = 0
                }

                val p = getParams()
                val peak = if (p.engineEnabled) {
                    // Clean Wet-Only IRS mode eliminates dry-signal doubling & phasing noise!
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
                    outPcm[i * 2] = (bufL[i] * 28000f).toInt().coerceIn(-32000, 32000).toShort()
                    outPcm[i * 2 + 1] = (bufR[i] * 28000f).toInt().coerceIn(-32000, 32000).toShort()
                }
                player.write(outPcm, 0, frames * 2)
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
        val candidates = intArrayOf(48000, 44100)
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
