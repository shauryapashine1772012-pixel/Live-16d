package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AdbDiagnosticsHelper
import com.example.audio.AdbDiagnosticsReport
import com.example.audio.AudioSourceMode
import com.example.audio.Binaural16DAudioPlayer
import com.example.audio.Binaural16DParams
import com.example.audio.Binaural16DService
import com.example.audio.BinauralTelemetry
import com.example.audio.LiveCaptureMode
import com.example.audio.LosslessParams
import com.example.audio.MotionPattern
import com.example.audio.NavTab
import com.example.audio.ReverbParams
import com.example.audio.ReverbPreset
import com.example.audio.SongPlaybackState
import com.example.data.AudioPreferencesRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class Live16DUiState(
    val activeTab: NavTab = NavTab.HOME,
    val sourceMode: AudioSourceMode = AudioSourceMode.LIVE_CAPTURE,
    val liveCaptureMode: LiveCaptureMode = LiveCaptureMode.ANTI_DOUBLE,
    val params: Binaural16DParams = Binaural16DParams(),
    val reverb: ReverbParams = ReverbParams(),
    val lossless: LosslessParams = LosslessParams(),
    val telemetry: BinauralTelemetry = BinauralTelemetry(),
    val songState: SongPlaybackState = SongPlaybackState(),
    val isTestPlaying: Boolean = false,
    val isCaptureActive: Boolean = false,
    val isCapturePaused: Boolean = false,
    val captureStatusText: String = "Anti-Double Mode ON (Zero Echo)",
    val captureDrmSilentHint: Boolean = false,
    val customWallpaperUri: String = "",
    val wallpaperDim: Float = 0.40f,
    val adbReport: AdbDiagnosticsReport = AdbDiagnosticsReport()
)

class HexaViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = AudioPreferencesRepository(application)
    private val processor get() = Binaural16DService.sharedProcessor

    private val _uiState = MutableStateFlow(
        Live16DUiState(adbReport = AdbDiagnosticsHelper.inspect(application))
    )
    val uiState: StateFlow<Live16DUiState> = _uiState.asStateFlow()

    private val player: Binaural16DAudioPlayer

    init {
        val existing = Binaural16DService.sharedPlayerInstance
        player = existing ?: Binaural16DAudioPlayer(
            context = application.applicationContext,
            processor = Binaural16DService.sharedProcessor,
            onSongStateChanged = { song ->
                _uiState.update { it.copy(songState = song) }
            },
            onTestPlayingChanged = { playing ->
                _uiState.update { it.copy(isTestPlaying = playing) }
            }
        ).also {
            Binaural16DService.sharedPlayerInstance = it
        }

        Binaural16DService.statusListener = { active, paused, status, silentHint ->
            _uiState.update {
                it.copy(
                    isCaptureActive = active,
                    isCapturePaused = paused,
                    captureStatusText = status,
                    captureDrmSilentHint = silentHint
                )
            }
        }

        // Load saved preferences ONCE on startup so DataStore emissions never overwrite active slider drags
        viewModelScope.launch {
            val stored = repo.settingsFlow.first()
            processor.updateParams(stored.binaural)
            processor.updateReverbParams(stored.reverb)
            processor.updateLosslessParams(stored.lossless)
            _uiState.update {
                it.copy(
                    params = stored.binaural,
                    reverb = stored.reverb,
                    lossless = stored.lossless,
                    customWallpaperUri = stored.wallpaperUri,
                    wallpaperDim = stored.wallpaperDim
                )
            }
        }

        // Poll real-time binaural telemetry (~30 fps)
        viewModelScope.launch {
            while (isActive) {
                val tel = processor.getTelemetry()
                _uiState.update { it.copy(telemetry = tel) }
                delay(33L)
            }
        }
    }

    fun refreshAdbDiagnostics() {
        val report = AdbDiagnosticsHelper.inspect(getApplication())
        _uiState.update { it.copy(adbReport = report) }
    }

    fun selectTab(tab: NavTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectSource(mode: AudioSourceMode) {
        _uiState.update { it.copy(sourceMode = mode) }
    }

    fun setLiveCaptureMode(mode: LiveCaptureMode) {
        val wetOnly = mode == LiveCaptureMode.ANTI_DOUBLE
        _uiState.update {
            it.copy(
                liveCaptureMode = mode,
                captureStatusText = if (it.isCaptureActive) {
                    if (wetOnly) "Anti-Double ON" else "Full 16D ON"
                } else {
                    mode.subtitle
                }
            )
        }
        if (_uiState.value.isCaptureActive) {
            val ctx = getApplication<Application>()
            val intent = Intent(ctx, Binaural16DService::class.java).apply {
                action = Binaural16DService.ACTION_SET_CAPTURE_MODE
                putExtra(Binaural16DService.EXTRA_WET_ONLY, wetOnly)
            }
            ctx.startService(intent)
        }
    }

    fun toggleMaster16D() {
        val next = _uiState.value.params.copy(enabled = !_uiState.value.params.enabled)
        applyBinaural(next)
    }

    fun selectPattern(pattern: MotionPattern) {
        val next = _uiState.value.params.copy(pattern = pattern)
        applyBinaural(next)
    }

    fun updateBinauralParam(transform: (Binaural16DParams) -> Binaural16DParams) {
        val next = transform(_uiState.value.params)
        applyBinaural(next)
    }

    fun resetDefaults() {
        applyBinaural(Binaural16DParams())
    }

    private fun applyBinaural(next: Binaural16DParams) {
        processor.updateParams(next)
        _uiState.update { it.copy(params = next) }
        viewModelScope.launch { repo.saveBinaural(next) }
    }

    fun toggleReverb() {
        val next = _uiState.value.reverb.copy(enabled = !_uiState.value.reverb.enabled)
        applyReverb(next)
    }

    fun selectReverbPreset(preset: ReverbPreset) {
        val next = _uiState.value.reverb.copy(
            enabled = true,
            preset = preset,
            roomSize = preset.roomSize,
            mix = preset.mix,
            tone = preset.tone,
            preDelayMs = preset.preDelayMs,
            stereoWidth = preset.stereoWidth,
            lowCutHz = preset.lowCutHz,
            diffusion = preset.diffusion,
            modulation = preset.modulation
        )
        applyReverb(next)
    }

    fun updateReverb(transform: (ReverbParams) -> ReverbParams) {
        val next = transform(_uiState.value.reverb)
        applyReverb(next)
    }

    private fun applyReverb(next: ReverbParams) {
        processor.updateReverbParams(next)
        _uiState.update { it.copy(reverb = next) }
        viewModelScope.launch { repo.saveReverb(next) }
    }

    fun toggleLossless() {
        val next = _uiState.value.lossless.copy(enabled = !_uiState.value.lossless.enabled)
        applyLossless(next)
    }

    fun updateLossless(transform: (LosslessParams) -> LosslessParams) {
        val next = transform(_uiState.value.lossless)
        applyLossless(next)
    }

    private fun applyLossless(next: LosslessParams) {
        processor.updateLosslessParams(next)
        _uiState.update { it.copy(lossless = next) }
        viewModelScope.launch { repo.saveLossless(next) }
    }

    fun onSongPicked(uri: Uri) {
        startPlaybackForeground("Playing song in Pure 16D")
        player.selectSong(uri)
    }

    fun toggleSongPlayPause() {
        if (!player.isSongCurrentlyPlaying()) {
            startPlaybackForeground("Playing ${player.getCurrentSongTitle()} in 16D")
        }
        player.toggleSongPlayPause()
    }

    fun seekSong(positionMs: Long) {
        player.seekTo(positionMs)
    }

    fun toggleSongLoop() {
        player.toggleLoop()
    }

    fun toggleTestAudio() {
        if (!player.isTestCurrentlyPlaying()) {
            startPlaybackForeground("Live 16D Test Audio playing")
        }
        player.toggleTestAudio()
    }

    fun startCaptureWithResult(resultCode: Int, data: Intent) {
        player.stopAll()
        val wetOnly = _uiState.value.liveCaptureMode == LiveCaptureMode.ANTI_DOUBLE
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, Binaural16DService::class.java).apply {
            action = Binaural16DService.ACTION_START_CAPTURE
            putExtra(Binaural16DService.EXTRA_RESULT_CODE, resultCode)
            putExtra(Binaural16DService.EXTRA_RESULT_DATA, data)
            putExtra(Binaural16DService.EXTRA_WET_ONLY, wetOnly)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(ctx, intent)
        } else {
            ctx.startService(intent)
        }
        refreshAdbDiagnostics()
    }

    fun toggleCapturePause() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, Binaural16DService::class.java).apply {
            action = Binaural16DService.ACTION_TOGGLE_PAUSE
        }
        ctx.startService(intent)
    }

    fun stopAllAudio() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, Binaural16DService::class.java).apply {
            action = Binaural16DService.ACTION_STOP_ALL
        }
        ctx.startService(intent)
    }

    private fun startPlaybackForeground(title: String) {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, Binaural16DService::class.java).apply {
            action = Binaural16DService.ACTION_START_PLAYBACK
            putExtra(Binaural16DService.EXTRA_TITLE, title)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(ctx, intent)
        } else {
            ctx.startService(intent)
        }
    }

    fun setWallpaperUri(uri: String) {
        val dim = _uiState.value.wallpaperDim
        _uiState.update { it.copy(customWallpaperUri = uri) }
        viewModelScope.launch { repo.saveWallpaper(uri, dim) }
    }

    fun setWallpaperDim(dim: Float) {
        val uri = _uiState.value.customWallpaperUri
        val clamped = dim.coerceIn(0.15f, 0.85f)
        _uiState.update { it.copy(wallpaperDim = clamped) }
        viewModelScope.launch { repo.saveWallpaper(uri, clamped) }
    }

    fun resetWallpaper() {
        setWallpaperUri("")
    }

    override fun onCleared() {
        // Keep foreground audio engine alive in background!
        Binaural16DService.statusListener = null
        super.onCleared()
    }
}
