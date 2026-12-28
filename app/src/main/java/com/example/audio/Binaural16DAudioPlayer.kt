package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Process
import android.provider.OpenableColumns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Zero-doubling real-time audio player that routes 100% of audio directly through
 * [Binaural16DProcessor]. Supports:
 * - User-selected songs (MP3, M4A, WAV, FLAC, OGG via OpenDocument URI)
 * - Built-in lush stereo Test 16D musical loop for instant headphone audition
 */
class Binaural16DAudioPlayer(
    private val context: Context,
    private val processor: Binaural16DProcessor,
) {
    private val targetSampleRate = 48_000

    private val _songState = MutableStateFlow(SongPlaybackState())
    val songState: StateFlow<SongPlaybackState> = _songState.asStateFlow()

    private val _isTestPlaying = MutableStateFlow(false)
    val isTestPlaying: StateFlow<Boolean> = _isTestPlaying.asStateFlow()

    private var songThread: Thread? = null
    private val songRunning = AtomicBoolean(false)
    private val songPaused = AtomicBoolean(false)
    private val pendingSeekMs = AtomicLong(-1L)
    private var currentSongUri: Uri? = null

    private var testThread: Thread? = null
    private val testRunning = AtomicBoolean(false)

    @Volatile
    private var isLooping = true

    fun selectSong(uri: Uri, autoPlay: Boolean = true) {
        stopTestAudio()
        stopSongPlayback()
        currentSongUri = uri
        val displayTitle = queryDisplayName(uri) ?: "Selected Song"
        _songState.value = SongPlaybackState(
            uriString = uri.toString(),
            title = displayTitle,
            isLoading = autoPlay,
            isLooping = isLooping,
        )
        if (autoPlay) {
            startSongPlayback(uri)
        }
    }

    fun toggleSongPlayPause() {
        val uri = currentSongUri ?: return
        if (!songRunning.get()) {
            stopTestAudio()
            startSongPlayback(uri)
            return
        }
        val nowPaused = !songPaused.get()
        songPaused.set(nowPaused)
        processor.setPaused(nowPaused)
        _songState.update { it.copy(isPlaying = !nowPaused) }
    }

    fun seekSongTo(positionMs: Long) {
        val dur = _songState.value.durationMs
        val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        pendingSeekMs.set(clamped)
        _songState.update { it.copy(positionMs = clamped) }
    }

    fun toggleLooping() {
        isLooping = !isLooping
        _songState.update { it.copy(isLooping = isLooping) }
    }

    fun stopSongPlayback() {
        songRunning.set(false)
        songPaused.set(false)
        val t = songThread
        songThread = null
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(500L) }
        }
        _songState.update { it.copy(isPlaying = false, isLoading = false) }
    }

    fun toggleTestAudio() {
        if (testRunning.get()) {
            stopTestAudio()
        } else {
            stopSongPlayback()
            startTestAudio()
        }
    }

    fun stopTestAudio() {
        testRunning.set(false)
        val t = testThread
        testThread = null
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(400L) }
        }
        _isTestPlaying.value = false
    }

    fun stopAll() {
        stopSongPlayback()
        stopTestAudio()
    }

    private fun startSongPlayback(uri: Uri) {
        processor.resetState()
        processor.setPaused(false)
        songPaused.set(false)
        songRunning.set(true)
        pendingSeekMs.set(-1L)

        _songState.update {
            it.copy(
                isPlaying = true,
                isLoading = true,
                errorMessage = null,
            )
        }

        songThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            var extractor: MediaExtractor? = null
            var codec: MediaCodec? = null
            var audioTrack: AudioTrack? = null

            try {
                extractor = MediaExtractor().apply {
                    setDataSource(context, uri, null)
                }

                var audioTrackIndex = -1
                var inputFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        inputFormat = fmt
                        break
                    }
                }
                if (audioTrackIndex < 0 || inputFormat == null) {
                    throw IllegalStateException("No playable audio track found in selected file.")
                }

                extractor.selectTrack(audioTrackIndex)
                val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                    ?: throw IllegalStateException("Unknown audio format.")
                val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                    inputFormat.getLong(MediaFormat.KEY_DURATION)
                } else {
                    0L
                }
                var srcSampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                } else {
                    targetSampleRate
                }
                var srcChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                    inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else {
                    2
                }

                _songState.update {
                    it.copy(
                        durationMs = (durationUs / 1000L).coerceAtLeast(0L),
                        isLoading = false,
                        errorMessage = null,
                    )
                }

                codec = MediaCodec.createDecoderByType(mime).apply {
                    configure(inputFormat, null, null, 0)
                    start()
                }

                audioTrack = createStereoAudioTrack(targetSampleRate)
                audioTrack.play()

                val bufferInfo = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false
                var lastUiUpdateMs = 0L

                // Simple linear resampler state if source sample rate != 48 kHz
                var resamplePhase = 0.0
                var prevL = 0f
                var prevR = 0f
                var outScratch = ShortArray(4096)
                var stereoInScratch = ShortArray(4096)

                while (songRunning.get() && !sawOutputEos) {
                    // Handle pause gracefully without tearing down codec
                    if (songPaused.get()) {
                        Thread.sleep(24L)
                        continue
                    }

                    // Handle seek requests cleanly
                    val reqSeekMs = pendingSeekMs.getAndSet(-1L)
                    if (reqSeekMs >= 0L) {
                        extractor.seekTo(reqSeekMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        codec.flush()
                        sawInputEos = false
                        sawOutputEos = false
                        resamplePhase = 0.0
                        prevL = 0f
                        prevR = 0f
                    }

                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(8_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    if (isLooping) {
                                        extractor.seekTo(0L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                                        val restartedSize = extractor.readSampleData(inBuf, 0)
                                        if (restartedSize > 0) {
                                            codec.queueInputBuffer(inIdx, 0, restartedSize, extractor.sampleTime, 0)
                                            extractor.advance()
                                        } else {
                                            codec.queueInputBuffer(
                                                inIdx,
                                                0,
                                                0,
                                                0L,
                                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                            )
                                            sawInputEos = true
                                        }
                                    } else {
                                        codec.queueInputBuffer(
                                            inIdx,
                                            0,
                                            0,
                                            0L,
                                            MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                        )
                                        sawInputEos = true
                                    }
                                } else {
                                    val pts = extractor.sampleTime
                                    codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 8_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        }
                        outIdx >= 0 -> {
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawOutputEos = true
                            }
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                outBuf.order(ByteOrder.LITTLE_ENDIAN)
                                val shortBuf = outBuf.asShortBuffer()
                                val totalSamples = shortBuf.remaining()
                                val channels = srcChannels.coerceAtLeast(1)
                                val inFrames = totalSamples / channels

                                if (inFrames > 0) {
                                    val ratio = srcSampleRate.toDouble() / targetSampleRate.toDouble()
                                    val estOutFrames = ((inFrames / ratio).toInt() + 8).coerceAtLeast(16)
                                    if (outScratch.size < estOutFrames * 2) {
                                        outScratch = ShortArray(estOutFrames * 2 + 256)
                                    }

                                    // Reuse scratch buffer to avoid GC stutters on every decoded frame
                                    if (stereoInScratch.size < inFrames * 2) {
                                        stereoInScratch = ShortArray(inFrames * 2 + 256)
                                    }
                                    val stereoIn = stereoInScratch
                                    if (channels == 1) {
                                        for (f in 0 until inFrames) {
                                            val s = shortBuf.get(f)
                                            stereoIn[f * 2] = s
                                            stereoIn[f * 2 + 1] = s
                                        }
                                    } else {
                                        for (f in 0 until inFrames) {
                                            stereoIn[f * 2] = shortBuf.get(f * channels)
                                            stereoIn[f * 2 + 1] = shortBuf.get(f * channels + 1)
                                        }
                                    }

                                    val outFrames: Int = if (srcSampleRate == targetSampleRate) {
                                        val needed = inFrames * 2
                                        if (outScratch.size < needed) outScratch = ShortArray(needed)
                                        System.arraycopy(stereoIn, 0, outScratch, 0, needed)
                                        inFrames
                                    } else {
                                        var written = 0
                                        var pos = resamplePhase
                                        val maxPos = (inFrames - 1).toDouble()
                                        while (pos <= maxPos && (written * 2 + 1) < outScratch.size) {
                                            val idx = kotlin.math.floor(pos).toInt()
                                            val frac = (pos - idx).toFloat()
                                            val s0L = if (idx < 0) prevL else stereoIn[idx * 2].toFloat()
                                            val s0R = if (idx < 0) prevR else stereoIn[idx * 2 + 1].toFloat()
                                            val nextIdx = (idx + 1).coerceIn(0, inFrames - 1)
                                            val s1L = stereoIn[nextIdx * 2].toFloat()
                                            val s1R = stereoIn[nextIdx * 2 + 1].toFloat()

                                            outScratch[written * 2] = (s0L + (s1L - s0L) * frac).toInt().coerceIn(-32768, 32767).toShort()
                                            outScratch[written * 2 + 1] = (s0R + (s1R - s0R) * frac).toInt().coerceIn(-32768, 32767).toShort()
                                            written++
                                            pos += ratio
                                        }
                                        resamplePhase = pos - inFrames.toDouble()
                                        prevL = stereoIn[(inFrames - 1) * 2].toFloat()
                                        prevR = stereoIn[(inFrames - 1) * 2 + 1].toFloat()
                                        written
                                    }

                                    if (outFrames > 0) {
                                        processor.processInterleavedPcm16(outScratch, outFrames)
                                        audioTrack.write(
                                            outScratch,
                                            0,
                                            outFrames * 2,
                                            AudioTrack.WRITE_BLOCKING,
                                        )
                                    }
                                }

                                val posMs = (bufferInfo.presentationTimeUs / 1000L).coerceAtLeast(0L)
                                val now = System.currentTimeMillis()
                                if (now - lastUiUpdateMs > 120L) {
                                    lastUiUpdateMs = now
                                    _songState.update { it.copy(positionMs = posMs) }
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                        }
                    }
                }
            } catch (err: Throwable) {
                if (songRunning.get()) {
                    _songState.update {
                        it.copy(
                            isPlaying = false,
                            isLoading = false,
                            errorMessage = err.message ?: "Could not decode this audio file.",
                        )
                    }
                }
            } finally {
                songRunning.set(false)
                runCatching { audioTrack?.stop() }
                runCatching { audioTrack?.release() }
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { extractor?.release() }
                _songState.update { it.copy(isPlaying = false, isLoading = false) }
            }
        }, "Binaural16DSongPlayer").apply {
            isDaemon = true
            start()
        }
    }

    /**
     * Lush musical stereo audition track (warm sub-bass groove + velvety chord pad +
     * vocal-range plucked arpeggio + airy rhythmic pulse) so users hear TRUE 16D cues instantly.
     */
    private fun startTestAudio() {
        processor.resetState()
        processor.setPaused(false)
        testRunning.set(true)
        _isTestPlaying.value = true

        testThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val audioTrack = createStereoAudioTrack(targetSampleRate)
            val framesPerBlock = 512
            val block = ShortArray(framesPerBlock * 2)

            // 116 BPM ambient-electronic chord loop in A minor / F / C / G (lush & clear)
            val bpm = 116.0
            val beatSamples = (targetSampleRate * 60.0 / bpm)
            val chords = arrayOf(
                doubleArrayOf(220.00, 261.63, 329.63, 392.00), // Am7
                doubleArrayOf(174.61, 220.00, 261.63, 329.63), // Fmaj7
                doubleArrayOf(261.63, 329.63, 392.00, 493.88), // Cmaj7
                doubleArrayOf(196.00, 246.94, 293.66, 392.00), // G6
            )
            val bassRoots = doubleArrayOf(55.00, 43.65, 65.41, 49.00)
            val arpOrder = intArrayOf(0, 2, 1, 3, 2, 3, 1, 0)

            var sampleIndex = 0L
            val padPhases = DoubleArray(4)
            var subPhase = 0.0
            var kickPhase = 0.0
            var arpPhase = 0.0
            var arpPhase2 = 0.0
            var hatNoiseState = 1234567

            try {
                audioTrack.play()
                while (testRunning.get()) {
                    for (i in 0 until framesPerBlock) {
                        val tBeats = sampleIndex / beatSamples
                        val barIndex = ((tBeats / 4.0).toInt()) % chords.size
                        val beatInBar = tBeats % 4.0
                        val beatFrac = tBeats % 1.0
                        val eighthIdx = ((tBeats * 2.0).toInt()) % arpOrder.size
                        val eighthFrac = (tBeats * 2.0) % 1.0

                        val chord = chords[barIndex]

                        // Warm velvety stereo pad (slightly detuned for gorgeous width)
                        var padL = 0.0
                        var padR = 0.0
                        val padEnv = 0.78 + 0.22 * sin(2.0 * PI * (beatInBar / 4.0))
                        for (n in chord.indices) {
                            padPhases[n] += (2.0 * PI * chord[n]) / targetSampleRate
                            if (padPhases[n] > 2.0 * PI) padPhases[n] -= 2.0 * PI
                            val ph = padPhases[n]
                            val voice = sin(ph) * 0.65 + sin(ph * 2.0) * 0.16
                            if (n % 2 == 0) {
                                padL += voice * 0.85
                                padR += voice * 0.45
                            } else {
                                padL += voice * 0.45
                                padR += voice * 0.85
                            }
                        }
                        padL *= 0.085 * padEnv
                        padR *= 0.085 * padEnv

                        // Clean deep sub-bass groove (tests bass anchor preservation!)
                        val subFreq = bassRoots[barIndex]
                        subPhase += (2.0 * PI * subFreq) / targetSampleRate
                        if (subPhase > 2.0 * PI) subPhase -= 2.0 * PI
                        val bassPulse = exp(-beatFrac * 2.6) * 0.55 + 0.45
                        val sub = sin(subPhase) * 0.24 * bassPulse

                        // Soft studio kick on every beat
                        val kickEnv = exp(-beatFrac * 18.0)
                        val kickHz = 48.0 + 108.0 * exp(-beatFrac * 34.0)
                        kickPhase += (2.0 * PI * kickHz) / targetSampleRate
                        if (kickPhase > 2.0 * PI) kickPhase -= 2.0 * PI
                        val kick = sin(kickPhase) * kickEnv * 0.30

                        // Crisp vocal-range plucked melody (really pops in ITD + pinna front/back!)
                        val arpFreq = chord[arpOrder[eighthIdx]] * 2.0
                        arpPhase += (2.0 * PI * arpFreq) / targetSampleRate
                        arpPhase2 += (2.0 * PI * (arpFreq * 1.003)) / targetSampleRate
                        if (arpPhase > 2.0 * PI) arpPhase -= 2.0 * PI
                        if (arpPhase2 > 2.0 * PI) arpPhase2 -= 2.0 * PI
                        val arpEnv = exp(-eighthFrac * 7.2) * (1.0 - exp(-eighthFrac * 140.0))
                        val pluckL = (sin(arpPhase) * 0.7 + sin(arpPhase * 2.0) * 0.22 + sin(arpPhase * 3.0) * 0.08) * arpEnv * 0.21
                        val pluckR = (sin(arpPhase2) * 0.7 + sin(arpPhase2 * 2.0) * 0.22 + sin(arpPhase2 * 3.0) * 0.08) * arpEnv * 0.21

                        // Airy crisp hi-hat tick (highlights elevation & head-shadow filtering!)
                        val offBeatFrac = (tBeats + 0.5) % 1.0
                        hatNoiseState = hatNoiseState * 1664525 + 1013904223
                        val noise = ((hatNoiseState shr 16).toDouble() / 32768.0) - 1.0
                        val hatEnv = exp(-offBeatFrac * 42.0)
                        val hat = noise * hatEnv * 0.055

                        val l = tanh((padL + sub + kick + pluckL + hat) * 1.05)
                        val r = tanh((padR + sub + kick + pluckR + hat) * 1.05)
                        block[i * 2] = (l * 30000.0).toInt().coerceIn(-32768, 32767).toShort()
                        block[i * 2 + 1] = (r * 30000.0).toInt().coerceIn(-32768, 32767).toShort()
                        sampleIndex++
                    }

                    processor.processInterleavedPcm16(block, framesPerBlock)
                    audioTrack.write(block, 0, block.size, AudioTrack.WRITE_BLOCKING)
                }
            } catch (_: Throwable) {
                // Stop quietly
            } finally {
                testRunning.set(false)
                _isTestPlaying.value = false
                runCatching { audioTrack.stop() }
                runCatching { audioTrack.release() }
            }
        }, "Binaural16DTestSynth").apply {
            isDaemon = true
            start()
        }
    }

    private fun createStereoAudioTrack(sampleRate: Int): AudioTrack {
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4096)

        val bufBytes = (minBufBytes * 2).coerceAtLeast(16_384)
        return AudioTrack.Builder()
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
            .setBufferSizeInBytes(bufBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.substringBeforeLast('.') else null
                } else null
            }
        }.getOrNull()
    }
}
