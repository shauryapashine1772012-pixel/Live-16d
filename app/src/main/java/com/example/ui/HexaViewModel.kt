package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioSourceMode
import com.example.audio.Binaural16DParams
import com.example.audio.Binaural16DService
import com.example.audio.BinauralTelemetry
import com.example.audio.LosslessParams
import com.example.audio.MotionPattern
import com.example.audio.ReverbParams
import com.example.audio.ReverbPreset
import com.example.audio.SongPlaybackState
import com.example.data.AudioPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class NavTab {
    HOME,
    THEME,
}

data class HexaUiState(
    val selectedTab: NavTab = NavTab.HOME,
    val sourceMode: AudioSourceMode = AudioSourceMode.LIVE_CAPTURE,
    val params: Binaural16DParams = Binaural16DParams(),
    val reverb: ReverbParams = ReverbParams(),
    val lossless: LosslessParams = LosslessParams(),
    val telemetry: BinauralTelemetry = BinauralTelemetry(),
    val songState: SongPlaybackState = SongPlaybackState(),
    val isTestPlaying: Boolean = false,
    val isCaptureActive: Boolean = false,
    val isCapturePaused: Boolean = false,
    val captureStatusText: String = "Ready for live playback capture",
    val captureDrmSilentHint: Boolean = false,
    val customWallpaperPath: String = "",
    val wallpaperDim: Float = 0.48f,
    val toastMessage: String? = null,
)

class HexaViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repo = AudioPreferencesRepository(appContext)
    private val processor = Binaural16DService.sharedProcessor
    private val audioPlayer = Binaural16DService.getSharedPlayer(appContext)

    private val _uiState = MutableStateFlow(HexaUiState())
    val uiState: StateFlow<HexaUiState> = _uiState.asStateFlow()

    private var saveParamsJob: Job? = null
    private var saveReverbJob: Job? = null
    private var saveLosslessJob: Job? = null
    private var idlePhaseRad = 0.0

    init {
        viewModelScope.launch {
            val saved = repo.getSnapshot()
            processor.updateParams(saved.binauralParams)
            processor.updateReverbParams(saved.reverbParams)
            processor.updateLosslessParams(saved.losslessParams)
            _uiState.update {
                it.copy(
                    customWallpaperPath = saved.customWallpaperPath,
                    wallpaperDim = saved.wallpaperDim,
                    params = saved.binauralParams,
                    reverb = saved.reverbParams,
                    lossless = saved.losslessParams,
                )
            }
        }

        viewModelScope.launch {
            audioPlayer.songState.collect { song ->
                _uiState.update { it.copy(songState = song) }
            }
        }

        viewModelScope.launch {
            audioPlayer.isTestPlaying.collect { playing ->
                _uiState.update { it.copy(isTestPlaying = playing) }
            }
        }

        Binaural16DService.statusCallback = { running, paused, message, drmSilent ->
            _uiState.update {
                it.copy(
                    isCaptureActive = running,
                    isCapturePaused = paused,
                    captureStatusText = message ?: if (running) "Live 16D capture active" else "Ready for live playback capture",
                    captureDrmSilentHint = drmSilent,
                    toastMessage = if (message != null && !running && message != "Live 16D stopped") message else it.toastMessage,
                )
            }
        }

        // Notification Pause/Resume/Stop actions control background Song / Test 16D playback too
        Binaural16DService.mediaActionCallback = { action ->
            when (action) {
                Binaural16DService.ACTION_TOGGLE_PAUSE -> {
                    val s = _uiState.value
                    if (s.songState.uriString.isNotBlank() && s.sourceMode == AudioSourceMode.SONG_FILE) {
                        audioPlayer.toggleSongPlayPause()
                        val nowPaused = !audioPlayer.songState.value.isPlaying
                        updateBgNotification(s.songState.title, nowPaused)
                    } else if (s.isTestPlaying) {
                        audioPlayer.stopTestAudio()
                        stopServiceIfMediaOnly()
                    }
                }
                Binaural16DService.ACTION_STOP -> {
                    audioPlayer.stopAll()
                }
            }
        }

        _uiState.update {
            it.copy(
                isCaptureActive = Binaural16DService.captureActive,
                isCapturePaused = Binaural16DService.capturePaused,
            )
        }

        // Smooth visual telemetry loop (~30–40 fps)
        viewModelScope.launch {
            val dtSec = 0.032
            while (isActive) {
                val cur = _uiState.value
                val audioRunning = cur.isTestPlaying || cur.songState.isPlaying || (cur.isCaptureActive && !cur.isCapturePaused)
                if (audioRunning) {
                    val t = processor.getTelemetry().copy(
                        isSilentDrmWarning = cur.isCaptureActive && cur.captureDrmSilentHint,
                    )
                    _uiState.update { it.copy(telemetry = t) }
                } else {
                    val p = cur.params
                    idlePhaseRad = (idlePhaseRad + 2.0 * PI * p.speedHz * dtSec) % (2.0 * PI)
                    val elRange = 42f * p.elevationRange
                    val azDeg: Float
                    val elDeg: Float
                    when (p.pattern) {
                        MotionPattern.ORBIT_360 -> {
                            val r = if (idlePhaseRad > PI) idlePhaseRad - 2.0 * PI else idlePhaseRad
                            azDeg = Math.toDegrees(r).toFloat()
                            elDeg = (sin(idlePhaseRad * 2.0) * elRange * 0.45).toFloat()
                        }
                        MotionPattern.SPIRAL_3D -> {
                            val r = if (idlePhaseRad > PI) idlePhaseRad - 2.0 * PI else idlePhaseRad
                            azDeg = Math.toDegrees(r).toFloat()
                            elDeg = (sin(idlePhaseRad * 0.5) * elRange * 1.15).toFloat()
                        }
                        MotionPattern.FIGURE_8 -> {
                            azDeg = Math.toDegrees(sin(idlePhaseRad) * (PI * 0.88)).toFloat()
                            elDeg = (sin(idlePhaseRad * 2.0) * elRange * 0.72).toFloat()
                        }
                        MotionPattern.CROSS_WAVE -> {
                            azDeg = Math.toDegrees(sin(idlePhaseRad) * (PI * 0.62)).toFloat()
                            elDeg = (cos(idlePhaseRad * 2.0) * elRange * 0.34).toFloat()
                        }
                    }
                    val previewLabel = when {
                        abs(azDeg) < 25f -> "FRONT"
                        abs(azDeg) > 152f -> "REAR"
                        azDeg in 25f..65f -> "FRONT-RIGHT"
                        azDeg in 65f..115f -> "RIGHT EAR"
                        azDeg > 115f -> "REAR-RIGHT"
                        azDeg in -65f..-25f -> "FRONT-LEFT"
                        azDeg in -115f..-65f -> "LEFT EAR"
                        else -> "REAR-LEFT"
                    }
                    val azRad = Math.toRadians(azDeg.toDouble() * p.depth)
                    val absA = abs(azRad)
                    val lat = if (absA <= PI * 0.5) absA else PI - absA
                    val sign = if (azRad >= 0.0) 1.0 else -1.0
                    val previewItd = (sign * (0.0875 / 343.0) * (lat + sin(lat)) * 1_000_000.0).toFloat()
                    _uiState.update {
                        it.copy(
                            telemetry = BinauralTelemetry(
                                azimuthDeg = azDeg,
                                elevationDeg = elDeg,
                                itdMicros = previewItd,
                                leftLevel = 0.08f,
                                rightLevel = 0.08f,
                                positionLabel = previewLabel,
                            )
                        )
                    }
                }
                delay(32L)
            }
        }
    }

    override fun onCleared() {
        // Do NOT stop audio here — keep 16D, Reverb & Lossless running smoothly in background!
        Binaural16DService.statusCallback = null
        Binaural16DService.mediaActionCallback = null
        super.onCleared()
    }

    fun selectTab(tab: NavTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectSourceMode(mode: AudioSourceMode) {
        _uiState.update { it.copy(sourceMode = mode) }
    }

    fun toggleMaster16D() {
        updateParams { it.copy(enabled = !it.enabled) }
    }

    fun selectPattern(pattern: MotionPattern) {
        updateParams { it.copy(pattern = pattern) }
    }

    fun updateSpeedHz(value: Float) = updateParams { it.copy(speedHz = value.coerceIn(0.03f, 0.35f)) }
    fun updateDepth(value: Float) = updateParams { it.copy(depth = value.coerceIn(0.1f, 1f)) }
    fun updateHeadShadow(value: Float) = updateParams { it.copy(headShadow = value.coerceIn(0f, 1f)) }
    fun updateExternalization(value: Float) = updateParams { it.copy(externalization = value.coerceIn(0f, 1f)) }
    fun updateElevationRange(value: Float) = updateParams { it.copy(elevationRange = value.coerceIn(0f, 1f)) }
    fun updateBassWarmth(value: Float) = updateParams { it.copy(bassWarmth = value.coerceIn(0f, 1f)) }
    fun updateStereoWidth(value: Float) = updateParams { it.copy(stereoWidth = value.coerceIn(0f, 1f)) }

    fun resetAudioDefaults() {
        val defaults = Binaural16DParams()
        processor.updateParams(defaults)
        _uiState.update {
            it.copy(
                params = defaults,
                toastMessage = "Reset to studio 16D tuning",
            )
        }
        persistParamsDebounced(defaults)
    }

    private fun updateParams(transform: (Binaural16DParams) -> Binaural16DParams) {
        val updated = transform(_uiState.value.params)
        processor.updateParams(updated)
        _uiState.update { it.copy(params = updated) }
        persistParamsDebounced(updated)
    }

    private fun persistParamsDebounced(params: Binaural16DParams) {
        saveParamsJob?.cancel()
        saveParamsJob = viewModelScope.launch {
            delay(250L)
            repo.saveBinauralParams(params)
        }
    }

    // --- Expanded Lightweight Real-Time Reverb ---

    fun toggleReverb() = updateReverb { it.copy(enabled = !it.enabled) }

    fun selectReverbPreset(preset: ReverbPreset) {
        updateReverb {
            it.copy(
                enabled = true,
                preset = preset,
                roomSize = preset.roomSize,
                mix = preset.mix,
                tone = preset.tone,
                preDelayMs = preset.preDelayMs,
                stereoWidth = preset.stereoWidth,
                lowCutHz = preset.lowCutHz,
                diffusion = preset.diffusion,
                modulation = preset.modulation,
            )
        }
    }

    fun updateReverbMix(value: Float) = updateReverb { it.copy(mix = value.coerceIn(0f, 0.85f)) }
    fun updateReverbSize(value: Float) = updateReverb { it.copy(roomSize = value.coerceIn(0.05f, 1f)) }
    fun updateReverbTone(value: Float) = updateReverb { it.copy(tone = value.coerceIn(0f, 1f)) }
    fun updateReverbPreDelay(value: Float) = updateReverb { it.copy(preDelayMs = value.coerceIn(0f, 60f)) }
    fun updateReverbWidth(value: Float) = updateReverb { it.copy(stereoWidth = value.coerceIn(0f, 1f)) }
    fun updateReverbLowCut(value: Float) = updateReverb { it.copy(lowCutHz = value.coerceIn(60f, 320f)) }
    fun updateReverbDiffusion(value: Float) = updateReverb { it.copy(diffusion = value.coerceIn(0.15f, 1f)) }
    fun updateReverbModulation(value: Float) = updateReverb { it.copy(modulation = value.coerceIn(0f, 1f)) }

    private fun updateReverb(transform: (ReverbParams) -> ReverbParams) {
        val updated = transform(_uiState.value.reverb)
        processor.updateReverbParams(updated)
        _uiState.update { it.copy(reverb = updated) }
        saveReverbJob?.cancel()
        saveReverbJob = viewModelScope.launch {
            delay(250L)
            repo.saveReverbParams(updated)
        }
    }

    // --- Lossless / Hi-Res Audio Clarity Effect ---

    fun toggleLossless() = updateLossless { it.copy(enabled = !it.enabled) }
    fun updateLosslessClarity(value: Float) = updateLossless { it.copy(clarity = value.coerceIn(0f, 1f)) }
    fun updateLosslessAir(value: Float) = updateLossless { it.copy(airSparkle = value.coerceIn(0f, 1f)) }
    fun updateLosslessBass(value: Float) = updateLossless { it.copy(bassTightness = value.coerceIn(0f, 1f)) }
    fun updateLosslessWidth(value: Float) = updateLossless { it.copy(wideDetail = value.coerceIn(0f, 1f)) }

    private fun updateLossless(transform: (LosslessParams) -> LosslessParams) {
        val updated = transform(_uiState.value.lossless)
        processor.updateLosslessParams(updated)
        _uiState.update { it.copy(lossless = updated) }
        saveLosslessJob?.cancel()
        saveLosslessJob = viewModelScope.launch {
            delay(250L)
            repo.saveLosslessParams(updated)
        }
    }

    // --- Song player (Pure 16D, Zero Doubling, Background Foreground Service) ---

    fun onSongPicked(uri: Uri) {
        stopLiveCaptureIfActive()
        _uiState.update { it.copy(sourceMode = AudioSourceMode.SONG_FILE) }
        audioPlayer.selectSong(uri, autoPlay = true)
        startBgNotification("Playing pure 16D song in background", isPaused = false)
    }

    fun toggleSongPlayPause() {
        stopLiveCaptureIfActive()
        audioPlayer.toggleSongPlayPause()
        val nowPlaying = audioPlayer.songState.value.isPlaying
        val title = audioPlayer.songState.value.title
        if (nowPlaying) {
            startBgNotification(title, isPaused = false)
        } else {
            updateBgNotification(title, isPaused = true)
        }
    }

    fun seekSongTo(positionMs: Long) {
        audioPlayer.seekSongTo(positionMs)
    }

    fun toggleSongLoop() {
        audioPlayer.toggleLooping()
    }

    // --- Built-in Test 16D Audio (Runs in Background Too) ---

    fun toggleTestAudio() {
        stopLiveCaptureIfActive()
        _uiState.update { it.copy(sourceMode = AudioSourceMode.TEST_AUDIO) }
        val willPlay = !_uiState.value.isTestPlaying
        audioPlayer.toggleTestAudio()
        if (willPlay) {
            startBgNotification("Test 16D audio playing in background", isPaused = false)
        } else {
            stopServiceIfMediaOnly()
        }
    }

    // --- Android 10+ Live App AudioPlaybackCapture ---

    fun startLiveCapture(resultCode: Int, data: Intent) {
        audioPlayer.stopAll()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            _uiState.update {
                it.copy(toastMessage = "Live app capture needs Android 10+. Use My Song for pure 16D.")
            }
            return
        }
        val intent = Binaural16DService.startCaptureIntent(appContext, resultCode, data)
        ContextCompat.startForegroundService(appContext, intent)
        _uiState.update { it.copy(sourceMode = AudioSourceMode.LIVE_CAPTURE) }
    }

    fun toggleCapturePause() {
        appContext.startService(Binaural16DService.togglePauseIntent(appContext))
    }

    fun stopLiveCapture() {
        appContext.startService(Binaural16DService.stopIntent(appContext))
    }

    private fun stopLiveCaptureIfActive() {
        if (_uiState.value.isCaptureActive || Binaural16DService.captureActive) {
            stopLiveCapture()
        }
    }

    private fun startBgNotification(label: String, isPaused: Boolean) {
        runCatching {
            ContextCompat.startForegroundService(
                appContext,
                Binaural16DService.startMediaBackgroundIntent(appContext, label, isPaused),
            )
        }
    }

    private fun updateBgNotification(label: String, isPaused: Boolean) {
        if (Binaural16DService.mediaBgActive) {
            runCatching {
                appContext.startService(
                    Binaural16DService.updateMediaBackgroundIntent(appContext, label, isPaused)
                )
            }
        }
    }

    private fun stopServiceIfMediaOnly() {
        if (Binaural16DService.mediaBgActive && !Binaural16DService.captureActive) {
            runCatching {
                appContext.startService(Binaural16DService.stopIntent(appContext))
            }
        }
    }

    // --- Wallpaper / Theme ---

    fun setCustomWallpaperUri(uri: Uri) {
        val oldPath = _uiState.value.customWallpaperPath
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(appContext.filesDir, "wallpapers").apply { mkdirs() }
                    val target = File(dir, "custom_wp_${System.currentTimeMillis()}.jpg")
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    } ?: error("Could not read selected image")
                    if (oldPath.isNotBlank()) {
                        runCatching { File(oldPath).delete() }
                    }
                    target.absolutePath
                }
            }
            savedPath.onSuccess { path ->
                repo.setCustomWallpaperPath(path)
                _uiState.update {
                    it.copy(
                        customWallpaperPath = path,
                        toastMessage = "Custom wallpaper applied",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(toastMessage = err.message ?: "Could not load wallpaper image")
                }
            }
        }
    }

    fun resetCustomWallpaper() {
        val oldPath = _uiState.value.customWallpaperPath
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (oldPath.isNotBlank()) {
                    runCatching { File(oldPath).delete() }
                }
            }
            repo.setCustomWallpaperPath("")
            _uiState.update {
                it.copy(
                    customWallpaperPath = "",
                    toastMessage = "Restored default Velvet Dusk wallpaper",
                )
            }
        }
    }

    fun setWallpaperDim(dim: Float) {
        val clamped = dim.coerceIn(0.15f, 0.85f)
        _uiState.update { it.copy(wallpaperDim = clamped) }
        viewModelScope.launch { repo.setWallpaperDim(clamped) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }
}
