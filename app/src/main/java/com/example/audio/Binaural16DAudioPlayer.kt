package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

class Binaural16DAudioPlayer(
    private val context: Context,
    private val onSongStateChanged: (SongPlaybackState) -> Unit,
    private val onTestPlayingChanged: (Boolean) -> Unit
) {
    private val processor get() = Binaural16DService.sharedProcessor
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var playbackJob: Job? = null
    private var activeTrack: AudioTrack? = null

    @Volatile private var selectedUri: Uri? = null
    @Volatile private var selectedTitle: String = "No song selected"
    @Volatile private var songDurationMs: Long = 0L
    @Volatile private var songPositionMs: Long = 0L
    @Volatile private var isLooping: Boolean = true
    @Volatile private var isSongPlaying: Boolean = false
    @Volatile private var isTestPlaying: Boolean = false
    @Volatile private var pendingSeekMs: Long = -1L

    private val stereoInScratch = ShortArray(4096)
    private val stereoOutScratch = ShortArray(4096)

    private fun emitSongState(isLoading: Boolean = false, errorMessage: String? = null) {
        onSongStateChanged(
            SongPlaybackState(
                hasSong = selectedUri != null,
                title = selectedTitle,
                isPlaying = isSongPlaying,
                positionMs = songPositionMs,
                durationMs = songDurationMs,
                isLooping = isLooping,
                isLoading = isLoading,
                errorMessage = errorMessage
            )
        )
    }

    fun selectSong(uri: Uri) {
        stopAll()
        selectedUri = uri
        selectedTitle = resolveDisplayName(uri)
        songDurationMs = 0L
        songPositionMs = 0L
        emitSongState(isLoading = false, errorMessage = null)
        startSongPlayback()
    }

    fun toggleSongPlayPause() {
        val uri = selectedUri ?: return
        if (isSongPlaying) {
            pauseSong()
        } else {
            selectedUri = uri
            startSongPlayback(resumeFromMs = songPositionMs)
        }
    }

    fun seekTo(positionMs: Long) {
        if (selectedUri == null) return
        val clamped = positionMs.coerceIn(0L, songDurationMs.coerceAtLeast(0L))
        songPositionMs = clamped
        pendingSeekMs = clamped
        emitSongState()
    }

    fun toggleLoop() {
        isLooping = !isLooping
        emitSongState()
    }

    fun toggleTestAudio() {
        if (isTestPlaying) {
            stopAll()
        } else {
            startTestAudio()
        }
    }

    private fun pauseSong() {
        isSongPlaying = false
        playbackJob?.cancel()
        playbackJob = null
        releaseTrack()
        emitSongState()
    }

    fun stopAll() {
        val wasTest = isTestPlaying
        val wasSong = isSongPlaying
        isTestPlaying = false
        isSongPlaying = false
        playbackJob?.cancel()
        playbackJob = null
        releaseTrack()
        if (wasTest) onTestPlayingChanged(false)
        if (wasSong || selectedUri != null) emitSongState()
    }

    private fun releaseTrack() {
        val track = activeTrack
        activeTrack = null
        if (track != null) {
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.pause()
                track.flush()
            } catch (_: IllegalStateException) {
            } finally {
                try {
                    track.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun createOutputTrack(sampleRate: Int): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate / 10)
        val attrBuilder = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            attrBuilder.setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE)
        }
        return AudioTrack.Builder()
            .setAudioAttributes(attrBuilder.build())
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun startSongPlayback(resumeFromMs: Long = 0L) {
        val uri = selectedUri ?: return
        stopAll()
        processor.setLiveMode(false)
        processor.setPaused(false)
        processor.resetState()
        isSongPlaying = true
        emitSongState(isLoading = true, errorMessage = null)

        playbackJob = scope.launch {
            var extractor: MediaExtractor? = null
            var codec: MediaCodec? = null
            try {
                extractor = MediaExtractor().apply {
                    setDataSource(context, uri, null)
                }
                var audioTrackIndex = -1
                var format: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val f = extractor.getTrackFormat(i)
                    val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        format = f
                        break
                    }
                }
                if (audioTrackIndex < 0 || format == null) {
                    isSongPlaying = false
                    emitSongState(errorMessage = "No supported audio track found.")
                    return@launch
                }

                extractor.selectTrack(audioTrackIndex)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: "audio/mpeg"
                var srcRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                } else 48_000
                var srcChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                    format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else 2
                if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    songDurationMs = format.getLong(MediaFormat.KEY_DURATION) / 1000L
                }

                val outRate = 48_000
                val track = createOutputTrack(outRate)
                activeTrack = track
                track.play()

                codec = MediaCodec.createDecoderByType(mime).apply {
                    configure(format, null, null, 0)
                    start()
                }

                if (resumeFromMs > 0L) {
                    extractor.seekTo(resumeFromMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                }

                emitSongState(isLoading = false, errorMessage = null)

                val info = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false
                var resamplePos = 0.0
                var ratio = srcRate.toDouble() / outRate.toDouble()
                var rawShorts = ShortArray(8192)
                var lastEmitTime = 0L

                while (isActive && isSongPlaying && !sawOutputEos) {
                    val seekTarget = pendingSeekMs
                    if (seekTarget >= 0L) {
                        pendingSeekMs = -1L
                        extractor.seekTo(seekTarget * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        codec.flush()
                        sawInputEos = false
                        sawOutputEos = false
                        resamplePos = 0.0
                        processor.resetState()
                        track.flush()
                    }

                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val buf = codec.getInputBuffer(inIdx)
                            if (buf != null) {
                                val size = extractor.readSampleData(buf, 0)
                                if (size < 0) {
                                    if (isLooping) {
                                        extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                                        songPositionMs = 0L
                                        resamplePos = 0.0
                                        codec.flush()
                                    } else {
                                        codec.queueInputBuffer(
                                            inIdx,
                                            0,
                                            0,
                                            0L,
                                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                        )
                                        sawInputEos = true
                                    }
                                } else {
                                    val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                                    codec.queueInputBuffer(inIdx, 0, size, ptsUs, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val newFmt = codec.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                            ratio = srcRate.toDouble() / outRate.toDouble()
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        continue
                    }
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val sampleCount = shortBuf.remaining()
                            val frameCountIn = sampleCount / srcChannels.coerceAtLeast(1)

                            if (frameCountIn > 1) {
                                if (rawShorts.size < sampleCount) {
                                    rawShorts = ShortArray(sampleCount)
                                }
                                shortBuf.get(rawShorts, 0, sampleCount)

                                val maxOutFrames = stereoInScratch.size / 2
                                val srcMaxIdx = frameCountIn - 1
                                val safeRatio = ratio.coerceAtLeast(0.1)

                                while (resamplePos < frameCountIn - 1 && isActive && isSongPlaying) {
                                    var outFrames = 0
                                    while (resamplePos < frameCountIn - 1 && outFrames < maxOutFrames) {
                                        val i0 = floor(resamplePos).toInt().coerceIn(0, srcMaxIdx)
                                        val i1 = (i0 + 1).coerceIn(0, srcMaxIdx)
                                        val frac = resamplePos - i0

                                        val l0 = rawShorts[i0 * srcChannels]
                                        val r0 = if (srcChannels > 1) rawShorts[i0 * srcChannels + 1] else l0
                                        val l1 = rawShorts[i1 * srcChannels]
                                        val r1 = if (srcChannels > 1) rawShorts[i1 * srcChannels + 1] else l1

                                        val sL = (l0 + (l1 - l0) * frac).toInt().coerceIn(-32768, 32767).toShort()
                                        val sR = (r0 + (r1 - r0) * frac).toInt().coerceIn(-32768, 32767).toShort()

                                        stereoInScratch[outFrames * 2] = sL
                                        stereoInScratch[outFrames * 2 + 1] = sR
                                        outFrames++
                                        resamplePos += safeRatio
                                    }

                                    if (outFrames > 0) {
                                        processor.processStereoShorts(
                                            stereoInScratch,
                                            stereoOutScratch,
                                            outFrames
                                        )
                                        track.write(stereoOutScratch, 0, outFrames * 2, AudioTrack.WRITE_BLOCKING)
                                    } else {
                                        break
                                    }
                                }
                                resamplePos = (resamplePos - frameCountIn).coerceAtLeast(0.0)
                            }
                        }

                        songPositionMs = (info.presentationTimeUs / 1000L).coerceAtLeast(0L)
                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime >= 250L) {
                            lastEmitTime = now
                            emitSongState()
                        }

                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                }
            } catch (e: Exception) {
                if (isSongPlaying) {
                    emitSongState(errorMessage = "Could not play audio file: ${e.message ?: "unknown error"}")
                }
            } finally {
                try {
                    codec?.stop()
                    codec?.release()
                } catch (_: Exception) {
                }
                try {
                    extractor?.release()
                } catch (_: Exception) {
                }
                releaseTrack()
                if (isSongPlaying) {
                    isSongPlaying = false
                    emitSongState()
                }
            }
        }
    }

    private fun startTestAudio() {
        stopAll()
        processor.setLiveMode(false)
        processor.setPaused(false)
        processor.resetState()
        isTestPlaying = true
        onTestPlayingChanged(true)

        playbackJob = scope.launch {
            val sr = 48_000
            val track = createOutputTrack(sr)
            activeTrack = track
            track.play()

            // Rich 116 BPM ambient-electronic chord loop for instant headphone 16D audition
            val chords = arrayOf(
                doubleArrayOf(220.0, 261.63, 329.63, 392.0),   // Am7
                doubleArrayOf(174.61, 220.0, 261.63, 329.63),  // Fmaj7
                doubleArrayOf(130.81, 196.0, 246.94, 329.63),  // Cmaj7
                doubleArrayOf(196.0, 246.94, 293.66, 392.0)    // G6
            )
            val bassNotes = doubleArrayOf(55.0, 43.65, 65.41, 49.0)
            val beatSamples = (sr * 60.0 / 116.0).toInt()
            val barSamples = beatSamples * 4
            val frameChunk = 512

            var sampleIndex = 0L
            val phases = DoubleArray(4)
            var bassPhase = 0.0
            var pluckPhase = 0.0

            try {
                while (isActive && isTestPlaying) {
                    for (i in 0 until frameChunk) {
                        val barIdx = ((sampleIndex / barSamples) % chords.size).toInt()
                        val inBeat = (sampleIndex % beatSamples).toDouble() / beatSamples
                        val inStep = ((sampleIndex % (beatSamples / 2)).toDouble() / (beatSamples / 2))

                        val chord = chords[barIdx]
                        var padL = 0.0
                        var padR = 0.0
                        for (c in chord.indices) {
                            phases[c] += (2.0 * PI * chord[c]) / sr
                            if (phases[c] > 2.0 * PI) phases[c] -= 2.0 * PI
                            val wave = sin(phases[c]) * 0.10 + sin(phases[c] * 2.0) * 0.025
                            if (c % 2 == 0) padL += wave else padR += wave
                        }

                        // Soft warm kick + sub-bass anchor
                        bassPhase += (2.0 * PI * bassNotes[barIdx]) / sr
                        if (bassPhase > 2.0 * PI) bassPhase -= 2.0 * PI
                        val kickEnv = exp(-inBeat * 8.5)
                        val kick = sin(2.0 * PI * (48.0 + kickEnv * 72.0) * (inBeat * 0.5)) * kickEnv * 0.24
                        val sub = sin(bassPhase) * 0.22

                        // Crisp pluck arpeggio + airy shaker pulse so ITD, Head Shadow & Lossless Air pop clearly
                        val stepIdx = ((sampleIndex / (beatSamples / 2)) % 4).toInt()
                        val pluckFreq = chord[stepIdx] * 2.0
                        pluckPhase += (2.0 * PI * pluckFreq) / sr
                        if (pluckPhase > 2.0 * PI) pluckPhase -= 2.0 * PI
                        val pluckEnv = exp(-inStep * 6.5)
                        val pluck = (sin(pluckPhase) * 0.16 + sin(pluckPhase * 3.0) * 0.055) * pluckEnv
                        val noiseRaw = ((sampleIndex * 1103515245L + 12345L) and 0x7FFF).toDouble() / 16384.0 - 1.0
                        val hatEnv = exp(-(((sampleIndex % (beatSamples / 2)).toDouble() / (beatSamples / 2)) * 22.0))
                        val shaker = noiseRaw * hatEnv * 0.075

                        val mixL = (padL + pluck * 0.92 + shaker * 0.85 + sub + kick).coerceIn(-0.95, 0.95)
                        val mixR = (padR + pluck * 0.72 + shaker * 1.00 + sub + kick).coerceIn(-0.95, 0.95)

                        stereoInScratch[i * 2] = (mixL * 32767.0).toInt().toShort()
                        stereoInScratch[i * 2 + 1] = (mixR * 32767.0).toInt().toShort()
                        sampleIndex++
                    }

                    processor.processStereoShorts(stereoInScratch, stereoOutScratch, frameChunk)
                    track.write(stereoOutScratch, 0, frameChunk * 2, AudioTrack.WRITE_BLOCKING)
                }
            } finally {
                releaseTrack()
                if (isTestPlaying) {
                    isTestPlaying = false
                    onTestPlayingChanged(false)
                }
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx) ?: "Audio track"
                    }
                }
            uri.lastPathSegment?.substringAfterLast('/') ?: "Audio track"
        } catch (_: Exception) {
            "Audio track"
        }
    }

    fun isAnyPlaying(): Boolean = isSongPlaying || isTestPlaying
    fun isSongCurrentlyPlaying(): Boolean = isSongPlaying
    fun isTestCurrentlyPlaying(): Boolean = isTestPlaying
    fun getCurrentSongTitle(): String = selectedTitle
}
