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
 * Real-time internal audio capture + IRS Reverb + Binaural 16D processor (Android 10+ / API 29+).
 * Captures playback PCM from external apps (YouTube, Chrome, music players, games — excluding
 * Live 16D's own UID to prevent feedback), runs it through [IrsReverbProcessor] for genuine
 * Small/Medium/Large/Hall/Stadium/Cathedral/Custom .wav IRS convolution reverb and smooth
 * ITD + head-shadow 16D orbiting, and writes directly to a low-latency stereo AudioTrack.
 *
 * Note: Android OS blocks DRM-protected streams (e.g., certain Netflix/Spotify tracks) from
 * AudioPlaybackCapture; those apps automatically continue receiving the system DSP rack.
 */
class AudioCaptureEngine(
    private val getParams: () -> AudioDspParams,
    private val getOrbitAngleRad: () -> Float,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var captureJob: Job? = null
    private var activeProjection: MediaProjection? = null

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
        _captureStatus.value = "Starting Live Capture (True IRS)..."

        captureJob = scope.launch {
            runCaptureLoop(mediaProjection)
        }
    }

    fun stopCapture() {
        _isCapturing.value = false
        captureJob?.cancel()
        captureJob = null
        runCatching { activeProjection?.stop() }
        activeProjection = null
        _captureLevel.value = 0f
        _captureStatus.value = "Off — using system DSP rack"
    }

    @SuppressLint("MissingPermission")
    private fun runCaptureLoop(projection: MediaProjection) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return

        val sampleRate = 44100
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

        val player = runCatching {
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
            recorder.startRecording()
            player.play()
            _captureStatus.value = "Live IRS active — listening to media"

            while (scope.isActive && _isCapturing.value) {
                val shortsRead = recorder.read(inPcm, 0, inPcm.size)
                if (shortsRead <= 0) continue

                val frames = shortsRead / 2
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
                    if (silentBuffers == 120) {
                        _captureStatus.value = "Listening (play non-DRM audio to process)"
                    }
                } else {
                    if (silentBuffers >= 120) {
                        _captureStatus.value = "Live IRS active — processing audio"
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
                    )
                } else {
                    inputPeak
                }

                for (i in 0 until frames) {
                    outPcm[i * 2] = (bufL[i] * 32000f).toInt().coerceIn(-32767, 32767).toShort()
                    outPcm[i * 2 + 1] = (bufR[i] * 32000f).toInt().coerceIn(-32767, 32767).toShort()
                }
                player.write(outPcm, 0, frames * 2)
                _captureLevel.value = peak
            }
        } catch (e: Throwable) {
            _captureStatus.value = "Capture stopped: ${e.javaClass.simpleName}"
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            runCatching { player.stop() }
            runCatching { player.release() }
            _captureLevel.value = 0f
            _isCapturing.value = false
        }
    }
}
