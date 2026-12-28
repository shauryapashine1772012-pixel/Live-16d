package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AcousticSpace
import com.example.audio.AdbDiagnosticsHelper
import com.example.audio.AudioDspParams
import com.example.audio.AudioPreset
import com.example.audio.BuiltInPresets
import com.example.audio.CustomIrsStore
import com.example.audio.GlobalAudioEngine
import com.example.audio.ReverbFocusTab
import com.example.audio.SpatialAudioService
import com.example.audio.SystemDiagnostics
import com.example.data.AudioPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class NavTab {
    STAGE,
    REVERB,
    PRESETS,
    SYSTEM,
}

data class HexaUiState(
    val selectedTab: NavTab = NavTab.STAGE,
    val reverbFocusTab: ReverbFocusTab = ReverbFocusTab.STADIUM,
    val params: AudioDspParams = GlobalAudioEngine.params.value,
    val activePresetId: String = "preset_16d_concert",
    val customPresets: List<AudioPreset> = emptyList(),
    val autoStartOnBoot: Boolean = false,
    val keepAliveEnabled: Boolean = true,
    val customWallpaperPath: String = "",
    val wallpaperDim: Float = 0.48f,
    val orbitAngleRad: Float = 0.6f,
    val isAuditionPlaying: Boolean = false,
    val auditionLevel: Float = 0f,
    val isCaptureActive: Boolean = false,
    val captureStatus: String = "Off — using system DSP rack",
    val captureLevel: Float = 0f,
    val captureSupported: Boolean = GlobalAudioEngine.captureEngine.isSupported,
    val diagnostics: SystemDiagnostics = SystemDiagnostics(),
    val toastMessage: String? = null,
    val isInitialized: Boolean = false,
) {
    val allPresets: List<AudioPreset>
        get() = customPresets + BuiltInPresets.ALL
}

class HexaViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = AudioPreferencesRepository(application.applicationContext)
    private var saveJob: Job? = null

    private val _uiState = MutableStateFlow(HexaUiState())
    val uiState: StateFlow<HexaUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = repo.getSnapshot()
            // Restore params while keeping engineEnabled synced with live service state
            val restored = saved.params.copy(
                engineEnabled = GlobalAudioEngine.runtime.value.serviceRunning && saved.params.engineEnabled,
            )
            GlobalAudioEngine.updateParams(restored)
            _uiState.update {
                it.copy(
                    params = restored,
                    activePresetId = saved.activePresetId,
                    customPresets = saved.customPresets,
                    autoStartOnBoot = saved.autoStartOnBoot,
                    keepAliveEnabled = saved.keepAliveEnabled,
                    customWallpaperPath = saved.customWallpaperPath,
                    wallpaperDim = saved.wallpaperDim,
                    isInitialized = true,
                )
            }
            refreshDiagnostics()
        }

        viewModelScope.launch {
            GlobalAudioEngine.params.collect { liveParams ->
                _uiState.update { it.copy(params = liveParams) }
            }
        }

        viewModelScope.launch {
            GlobalAudioEngine.orbitAngleRad.collect { angle ->
                _uiState.update { it.copy(orbitAngleRad = angle) }
            }
        }

        viewModelScope.launch {
            GlobalAudioEngine.runtime.collect { snapshot ->
                val diag = AdbDiagnosticsHelper.collect(getApplication(), snapshot)
                _uiState.update { it.copy(diagnostics = diag) }
            }
        }

        viewModelScope.launch {
            GlobalAudioEngine.auditionSynth.isPlaying.collect { playing ->
                _uiState.update { it.copy(isAuditionPlaying = playing) }
            }
        }

        viewModelScope.launch {
            GlobalAudioEngine.auditionSynth.levelMeter.collect { lvl ->
                _uiState.update { it.copy(auditionLevel = lvl) }
            }
        }

        viewModelScope.launch {
            GlobalAudioEngine.captureEngine.isCapturing.collect { active ->
                _uiState.update { it.copy(isCaptureActive = active) }
                refreshDiagnostics()
            }
        }

        viewModelScope.launch {
            GlobalAudioEngine.captureEngine.captureStatus.collect { status ->
                _uiState.update { it.copy(captureStatus = status) }
            }
        }

        viewModelScope.launch {
            GlobalAudioEngine.captureEngine.captureLevel.collect { lvl ->
                _uiState.update { it.copy(captureLevel = lvl) }
            }
        }
    }

    fun selectTab(tab: NavTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        if (tab == NavTab.SYSTEM) refreshDiagnostics()
    }

    fun selectReverbFocus(tab: ReverbFocusTab) {
        _uiState.update { it.copy(reverbFocusTab = tab) }
    }

    fun setEngineEnabled(enabled: Boolean, toastText: String? = null) {
        val ctx = getApplication<Application>()
        val updated = _uiState.value.params.copy(engineEnabled = enabled)
        GlobalAudioEngine.updateParams(updated)

        if (enabled) {
            SpatialAudioService.start(ctx)
            showToast(toastText ?: "Live 16D + True IRS starting...")
        } else {
            SpatialAudioService.stopCapture(ctx)
            if (_uiState.value.keepAliveEnabled) {
                SpatialAudioService.refresh(ctx)
                showToast(toastText ?: "Engine & IRS paused")
            } else {
                SpatialAudioService.stop(ctx)
                showToast(toastText ?: "Live 16D & IRS stopped")
            }
        }
        persistParamsDebounced(updated, _uiState.value.activePresetId)
        refreshDiagnostics()
    }

    fun toggleGlobalEngine() {
        val nextEnabled = !_uiState.value.params.engineEnabled
        setEngineEnabled(
            enabled = nextEnabled,
            toastText = if (nextEnabled) "Live 16D Engine activated for all apps" else null,
        )
    }

    fun stopForegroundService() {
        val ctx = getApplication<Application>()
        val updated = _uiState.value.params.copy(engineEnabled = false)
        GlobalAudioEngine.updateParams(updated)
        SpatialAudioService.stop(ctx)
        persistParamsDebounced(updated, _uiState.value.activePresetId)
        showToast("Background service stopped")
    }

    fun toggleAuditionSynth() {
        GlobalAudioEngine.auditionSynth.toggle()
    }

    fun startLiveCapture(resultCode: Int, data: Intent) {
        val ctx = getApplication<Application>()
        SpatialAudioService.startCapture(ctx, resultCode, data)
        showToast("True IRS Live Capture started")
    }

    fun stopLiveCapture() {
        val ctx = getApplication<Application>()
        SpatialAudioService.stopCapture(ctx)
        showToast("Live Capture stopped")
    }

    fun loadCustomIrsUri(uri: Uri) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val displayName = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                }.getOrNull() ?: "Custom IRS.wav"
            }
            val result = withContext(Dispatchers.IO) {
                CustomIrsStore.loadFromUri(ctx, uri, displayName)
            }
            result.onSuccess { loadedName ->
                val updated = _uiState.value.params
                    .withSpaceDefaults(AcousticSpace.CUSTOM_IRS)
                    .copy(customIrsName = loadedName)
                applyParams(updated, presetId = "custom_irs")
                _uiState.update { it.copy(reverbFocusTab = ReverbFocusTab.STADIUM) }
                showToast("Loaded IRS: $loadedName")
            }.onFailure { err ->
                showToast(err.message ?: "Could not load .wav IRS file")
            }
        }
    }

    fun selectAcousticSpace(space: AcousticSpace) {
        val updated = _uiState.value.params.withSpaceDefaults(space)
        applyParams(updated, presetId = "custom_live")
        if (space in setOf(
                AcousticSpace.HALL,
                AcousticSpace.STADIUM,
                AcousticSpace.CATHEDRAL,
                AcousticSpace.CUSTOM_IRS,
            )
        ) {
            _uiState.update { it.copy(reverbFocusTab = ReverbFocusTab.STADIUM) }
        } else {
            _uiState.update { it.copy(reverbFocusTab = ReverbFocusTab.ROOM) }
        }
    }

    fun updateParams(transform: (AudioDspParams) -> AudioDspParams) {
        val updated = transform(_uiState.value.params)
        applyParams(updated, presetId = "custom_live")
    }

    fun applyPreset(preset: AudioPreset) {
        val engineState = _uiState.value.params.engineEnabled
        val updated = preset.params.copy(engineEnabled = engineState)
        applyParams(updated, presetId = preset.id)
        showToast("Loaded \"${preset.name}\"")
    }

    fun saveCustomPreset(name: String, subtitle: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val newPreset = AudioPreset(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            subtitle = subtitle.trim().ifEmpty {
                "${_uiState.value.params.space.label} • ${String.format(java.util.Locale.US, "%.1fs", _uiState.value.params.decayTimeMs / 1000f)} decay"
            },
            params = _uiState.value.params.copy(engineEnabled = false),
            isCustom = true,
        )
        val updatedList = listOf(newPreset) + _uiState.value.customPresets
        _uiState.update { it.copy(customPresets = updatedList, activePresetId = newPreset.id) }
        viewModelScope.launch {
            repo.saveCustomPresets(updatedList)
            repo.saveParams(_uiState.value.params, newPreset.id)
        }
        showToast("Saved preset \"$cleanName\"")
    }

    fun deleteCustomPreset(presetId: String) {
        val updatedList = _uiState.value.customPresets.filterNot { it.id == presetId }
        _uiState.update {
            it.copy(
                customPresets = updatedList,
                activePresetId = if (it.activePresetId == presetId) "custom_live" else it.activePresetId,
            )
        }
        viewModelScope.launch {
            repo.saveCustomPresets(updatedList)
        }
        showToast("Preset deleted")
    }

    fun setAutoStartOnBoot(enabled: Boolean) {
        _uiState.update { it.copy(autoStartOnBoot = enabled) }
        viewModelScope.launch { repo.setAutoStartOnBoot(enabled) }
    }

    fun setKeepAliveEnabled(enabled: Boolean) {
        _uiState.update { it.copy(keepAliveEnabled = enabled) }
        viewModelScope.launch { repo.setKeepAliveEnabled(enabled) }
    }

    fun setCustomWallpaperUri(uri: Uri) {
        val ctx = getApplication<Application>()
        val oldPath = _uiState.value.customWallpaperPath
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = java.io.File(ctx.filesDir, "wallpapers").apply { mkdirs() }
                    val target = java.io.File(dir, "custom_wp_${System.currentTimeMillis()}.jpg")
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    } ?: error("Could not read selected image")
                    if (oldPath.isNotBlank()) {
                        runCatching { java.io.File(oldPath).delete() }
                    }
                    target.absolutePath
                }
            }
            savedPath.onSuccess { path ->
                repo.setCustomWallpaperPath(path)
                _uiState.update { it.copy(customWallpaperPath = path) }
                showToast("Custom wallpaper applied")
            }.onFailure { err ->
                showToast(err.message ?: "Could not load wallpaper image")
            }
        }
    }

    fun resetCustomWallpaper() {
        val oldPath = _uiState.value.customWallpaperPath
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (oldPath.isNotBlank()) {
                    runCatching { java.io.File(oldPath).delete() }
                }
            }
            repo.setCustomWallpaperPath("")
            _uiState.update { it.copy(customWallpaperPath = "") }
            showToast("Restored default Velvet Dusk wallpaper")
        }
    }

    fun setWallpaperDim(dim: Float) {
        val clamped = dim.coerceIn(0.15f, 0.85f)
        _uiState.update { it.copy(wallpaperDim = clamped) }
        viewModelScope.launch { repo.setWallpaperDim(clamped) }
    }

    fun refreshDiagnostics() {
        SpatialAudioService.scanNow(getApplication())
        val diag = AdbDiagnosticsHelper.collect(getApplication(), GlobalAudioEngine.runtime.value)
        _uiState.update { it.copy(diagnostics = diag) }
    }

    fun copyAdbCommand(label: String, command: String) {
        val ctx = getApplication<Application>()
        val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, command))
        showToast("Copied ADB command")
    }

    fun openBatteryOptimizationSettings() {
        val ctx = getApplication<Application>()
        val intent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${ctx.packageName}"),
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(intent) }.onFailure {
            runCatching { ctx.startActivity(fallback) }
        }
    }

    fun openAppDetailsSettings() {
        val ctx = getApplication<Application>()
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${ctx.packageName}"),
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { ctx.startActivity(intent) }
    }

    fun resetRoomDefaults() {
        updateParams {
            it.copy(
                roomLevel = 0.56f,
                roomDensity = 0.80f,
                diffusion = 0.82f,
                earlyReflections = 0.60f,
            )
        }
        showToast("Room parameters reset")
    }

    fun resetStadiumDefaults() {
        updateParams {
            it.copy(
                stadiumMix = 0.88f,
                preDelayMs = 64f,
                hfDampingRatio = 0.72f,
                decayTimeMs = 8200f,
            )
        }
        showToast("Stadium parameters reset")
    }

    fun resetEchoDefaults() {
        updateParams {
            it.copy(
                echoEnabled = true,
                echoDelayMs = 420f,
                echoFeedback = 0.50f,
                echoMix = 0.42f,
                echoPingPong = 0.78f,
            )
        }
        showToast("Echo parameters reset")
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    private fun applyParams(updated: AudioDspParams, presetId: String) {
        GlobalAudioEngine.updateParams(updated)
        SpatialAudioService.refresh(getApplication())
        _uiState.update { it.copy(params = updated, activePresetId = presetId) }
        persistParamsDebounced(updated, presetId)
    }

    private fun persistParamsDebounced(params: AudioDspParams, presetId: String) {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(180L)
            repo.saveParams(params, presetId)
        }
    }

    override fun onCleared() {
        // Keep SpatialAudioService running across activity destruction; only stop audition synth UI preview
        GlobalAudioEngine.auditionSynth.stop()
        super.onCleared()
    }
}
