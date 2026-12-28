package com.example.audio

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.EnvironmentalReverb
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class EngineRuntimeSnapshot(
    val serviceRunning: Boolean = false,
    val sessionZeroAttached: Boolean = false,
    val dynamicsAvailable: Boolean = false,
    val equalizerAvailable: Boolean = false,
    val envReverbAvailable: Boolean = false,
    val virtualizerAvailable: Boolean = false,
    val bassBoostAvailable: Boolean = false,
    val presetReverbAvailable: Boolean = false,
    val adbScanStatus: String = "Waiting for service start",
    val diagnosticLog: String = "",
    val statusNote: String = "Standby",
    val activeSessions: List<ActiveSessionInfo> = emptyList(),
)

private const val EFFECT_PRIORITY = 1000
private val SPLIT_BAND_FREQS = floatArrayOf(65f, 150f, 320f, 950f, 2600f, 7200f)

private class SessionEffectRack(val sessionId: Int, var packageName: String) {
    var dynamics: DynamicsProcessing? = null
    var equalizer: Equalizer? = null
    var envReverb: EnvironmentalReverb? = null
    var presetReverb: PresetReverb? = null
    var virtualizer: Virtualizer? = null
    var bassBoost: BassBoost? = null

    private val attachNotes = mutableListOf<String>()

    // Reusable per-band EqBand objects for zero-GC 40Hz Split-Band 16D updates
    private val bandLeft = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Array(SPLIT_BAND_FREQS.size) { idx ->
            DynamicsProcessing.EqBand(true, SPLIT_BAND_FREQS[idx], 0f)
        }
    } else null

    private val bandRight = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Array(SPLIT_BAND_FREQS.size) { idx ->
            DynamicsProcessing.EqBand(true, SPLIT_BAND_FREQS[idx], 0f)
        }
    } else null

    fun attach(): List<String> {
        attachNotes.clear()
        val attached = mutableListOf<String>()

        // 1. DynamicsProcessing (API 28+) — 6-band stereo Pre-EQ enables true Split-Band 16D
        // (Vocals on one side, Bass & Low-Mid on the opposite side) with low-latency TIME_RESOLUTION.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamics = runCatching {
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION,
                    2, // stereo channels: 0 = Left, 1 = Right
                    true, SPLIT_BAND_FREQS.size, // 6-band stereo Pre-EQ for Split-Band 16D
                    false, 0,
                    false, 0,
                    true, // soft limiter prevents any clipping
                ).build()
                DynamicsProcessing(EFFECT_PRIORITY, sessionId, config).also { dp ->
                    runCatching {
                        val limiter = DynamicsProcessing.Limiter(
                            true,
                            true,
                            0,
                            2f,
                            80f,
                            8f,
                            -1.5f,
                            0f,
                        )
                        dp.setLimiterAllChannelsTo(limiter)
                    }
                    attached.add("16D Split")
                    attachNotes.add("DP:OK(6b-T)")
                }
            }.recoverCatching {
                val fallbackConfig = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2, true, SPLIT_BAND_FREQS.size, false, 0, false, 0, true,
                ).build()
                DynamicsProcessing(EFFECT_PRIORITY, sessionId, fallbackConfig).also {
                    attached.add("16D Split")
                    attachNotes.add("DP:OK(6b-F)")
                }
            }.onFailure { e ->
                attachNotes.add("DP:${e.javaClass.simpleName}")
            }.getOrNull()
        }

        // 2. Equalizer — universal tonal voicing across Android devices
        equalizer = runCatching {
            Equalizer(EFFECT_PRIORITY, sessionId).also {
                attached.add("EQ")
                attachNotes.add("EQ:OK(${it.numberOfBands}b)")
            }
        }.onFailure { e ->
            attachNotes.add("EQ:${e.javaClass.simpleName}")
        }.getOrNull()

        // 3. EnvironmentalReverb — Room, Hall, Stadium, Decay, Pre-Delay, Diffusion
        envReverb = runCatching {
            EnvironmentalReverb(EFFECT_PRIORITY, sessionId).also {
                attached.add("EnvReverb")
                attachNotes.add("EnvRev:OK")
            }
        }.onFailure { e ->
            attachNotes.add("EnvRev:${e.javaClass.simpleName}")
        }.getOrNull()

        // 4. PresetReverb — reliable Android 11 reverb engine for Small/Med/Large/Hall/Plate
        presetReverb = runCatching {
            PresetReverb(EFFECT_PRIORITY, sessionId).also {
                attached.add("PresetRev")
                attachNotes.add("PreRev:OK")
            }
        }.onFailure { e ->
            attachNotes.add("PreRev:${e.javaClass.simpleName}")
        }.getOrNull()

        // 5. Virtualizer — spatial width modulated dynamically with orbit
        virtualizer = runCatching {
            Virtualizer(EFFECT_PRIORITY, sessionId).also {
                attached.add("Virtualizer")
                attachNotes.add("Virt:OK")
            }
        }.onFailure { e ->
            attachNotes.add("Virt:${e.javaClass.simpleName}")
        }.getOrNull()

        // 6. BassBoost — warm low-end depth punch
        bassBoost = runCatching {
            BassBoost(EFFECT_PRIORITY, sessionId).also {
                attached.add("BassBoost")
                attachNotes.add("Bass:OK")
            }
        }.onFailure { e ->
            attachNotes.add("Bass:${e.javaClass.simpleName}")
        }.getOrNull()

        return attached
    }

    fun attachedNames(): List<String> = buildList {
        if (dynamics != null) add("16D Split")
        if (equalizer != null) add("EQ")
        if (envReverb != null) add("EnvRev")
        if (presetReverb != null) add("PreRev")
        if (virtualizer != null) add("Virt")
        if (bassBoost != null) add("Bass")
    }

    fun summaryLog(): String = attachNotes.joinToString(" • ")

    fun applyParams(params: AudioDspParams, orbitAngleRad: Float, bypassForCapture: Boolean = false) {
        applyStaticEffects(params, bypassForCapture)
        applyOrbitFrame(params, orbitAngleRad, bypassForCapture)
    }

    fun applyStaticEffects(params: AudioDspParams, bypassForCapture: Boolean = false) {
        val active = params.engineEnabled
        val wantReverb = active && !bypassForCapture && params.space != AcousticSpace.OFF

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamics?.let { dp ->
                runCatching { dp.enabled = active }
            }
        }

        // Universal Equalizer
        equalizer?.let { eq ->
            runCatching {
                val range = eq.bandLevelRange
                val minMb = range[0].toInt()
                val maxMb = range[1].toInt()
                val count = eq.numberOfBands.toInt()
                if (active && count > 0) {
                    val bassTarget = (params.bassBoost * 0.42f + params.roomLevel * 0.10f).coerceIn(0f, 0.72f)
                    val airTarget = (params.stadiumMix * 0.36f + (params.hfDampingRatio / 2f) * 0.32f).coerceIn(0f, 0.75f)
                    for (b in 0 until count) {
                        val pos = if (count > 1) b.toFloat() / (count - 1) else 0.5f
                        val gainNorm = when {
                            pos < 0.28f -> bassTarget * 0.58f
                            pos < 0.52f -> (params.roomLevel * 0.14f - params.stadiumMix * 0.08f)
                            pos < 0.78f -> (params.echoMix * 0.16f + 0.08f)
                            else -> airTarget * 0.56f
                        }.coerceIn(-0.28f, 0.62f)
                        val mb = (gainNorm * maxMb).toInt().coerceIn(minMb, maxMb).toShort()
                        runCatching { eq.setBandLevel(b.toShort(), mb) }
                    }
                }
                eq.enabled = active
            }
        }

        // Dual-engine Reverb selection: AUTO (Env -> Preset fallback), ENV, or PRESET
        val tryEnv = wantReverb && (params.reverbBackend == ReverbBackend.AUTO || params.reverbBackend == ReverbBackend.ENV)
        var envActuallyEnabled = false
        envReverb?.let { er ->
            if (tryEnv) {
                val roomMb = ((-2800f) + params.roomLevel * 2800f).toInt().coerceIn(-9000, 0).toShort()
                val roomHfMb = ((-2200f) + params.hfDampingRatio.coerceIn(0.1f, 2f) * 1100f)
                    .toInt().coerceIn(-9000, 0).toShort()
                val decayMs = params.decayTimeMs.toInt().coerceIn(100, 20000)
                val decayHfRatio = (params.hfDampingRatio * 1000f).toInt().coerceIn(100, 2000).toShort()
                val reflectionsMb = ((-2200f) + params.earlyReflections * 3200f)
                    .toInt().coerceIn(-9000, 1000).toShort()
                val reflectionsDelayMs = (params.echoDelayMs * 0.22f).toInt().coerceIn(0, 300)
                val reverbBaseMb = -1600f + params.stadiumMix * 3600f
                val echoLiftMb = if (params.echoEnabled) params.echoMix * 400f else 0f
                val reverbLevelMb = (reverbBaseMb + echoLiftMb).toInt().coerceIn(-9000, 2000).toShort()
                val reverbDelayMs = params.preDelayMs.toInt().coerceIn(0, 100)
                val diffusionPermille = (params.diffusion * 1000f).toInt().coerceIn(0, 1000).toShort()
                val densityPermille = (params.roomDensity * 1000f).toInt().coerceIn(0, 1000).toShort()

                runCatching { er.roomLevel = roomMb }
                runCatching { er.roomHFLevel = roomHfMb }
                runCatching { er.decayTime = decayMs }
                runCatching { er.decayHFRatio = decayHfRatio }
                runCatching { er.reflectionsLevel = reflectionsMb }
                runCatching { er.reflectionsDelay = reflectionsDelayMs }
                runCatching { er.reverbLevel = reverbLevelMb }
                runCatching { er.reverbDelay = reverbDelayMs }
                runCatching { er.diffusion = diffusionPermille }
                runCatching { er.density = densityPermille }
            }
            runCatching {
                er.enabled = tryEnv
                envActuallyEnabled = er.enabled
            }
        }

        val usePreset = wantReverb && (
            params.reverbBackend == ReverbBackend.PRESET ||
                (params.reverbBackend == ReverbBackend.AUTO && !envActuallyEnabled)
            )
        presetReverb?.let { pr ->
            runCatching {
                if (usePreset) {
                    pr.preset = params.space.presetReverbId
                } else {
                    pr.preset = PresetReverb.PRESET_NONE
                }
                pr.enabled = usePreset
            }
        }

        // BassBoost
        bassBoost?.let { bb ->
            runCatching {
                if (active && bb.strengthSupported) {
                    bb.setStrength((params.bassBoost * 1000f).toInt().coerceIn(0, 1000).toShort())
                }
                bb.enabled = active
            }
        }

        // Virtualizer mode & enable — set ONLY on parameter change (never inside 40Hz orbit loop!)
        virtualizer?.let { virt ->
            runCatching {
                if (active) {
                    runCatching { virt.forceVirtualizationMode(Virtualizer.VIRTUALIZATION_MODE_AUTO) }
                    if (virt.strengthSupported) {
                        virt.setStrength((params.spatialWidth * 860f).toInt().coerceIn(0, 1000).toShort())
                    }
                }
                virt.enabled = active
            }
        }
    }

    /**
     * Smooth ~40Hz orbital modulation:
     * - When Split-Band 16D is ON: uses per-channel 6-band Pre-EQ so Vocals/Mid-High orbit to
     *   one ear while Bass & Low-Mid orbit 180° opposite to the other ear!
     * - When Split-Band 16D is OFF: classic full-mix stereo L/R panning (±18 dB).
     */
    fun applyOrbitFrame(params: AudioDspParams, orbitAngleRad: Float, bypassForCapture: Boolean = false) {
        val active = params.engineEnabled
        val depth = if (params.orbitEnabled) params.orbitDepth.coerceIn(0f, 1f) else 0f
        val panSin = sin(orbitAngleRad.toDouble()).toFloat() * depth // -1 (L) .. +1 (R)
        val frontBackCos = cos(orbitAngleRad.toDouble()).toFloat() * depth
        val orbitWave = 0.5f + 0.5f * abs(panSin)
        val splitActive = active && params.splitBandEnabled && params.splitBandSeparation > 0.02f
        val splitSep = params.splitBandSeparation.coerceIn(0f, 1f)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamics?.let { dp ->
                val bL = bandLeft
                val bR = bandRight
                runCatching {
                    if (!active) {
                        dp.setInputGainbyChannel(0, 0f)
                        dp.setInputGainbyChannel(1, 0f)
                        if (bL != null && bR != null) {
                            for (idx in SPLIT_BAND_FREQS.indices) {
                                bL[idx].gain = 0f
                                bR[idx].gain = 0f
                                dp.setPreEqBandByChannelIndex(0, idx, bL[idx])
                                dp.setPreEqBandByChannelIndex(1, idx, bR[idx])
                            }
                        }
                    } else if (splitActive && bL != null && bR != null) {
                        val isViral = params.orbitMode == OrbitMode.VIRAL_16D
                        val distDropDb = ((1f - frontBackCos) * 0.5f) * (if (isViral) 3.4f else 2.5f)
                        dp.setInputGainbyChannel(0, -distDropDb)
                        dp.setInputGainbyChannel(1, -distDropDb)

                        val bassBaseDb = params.bassBoost * (if (isViral) 2.8f else 2.2f)
                        val frontAirTiltDb = if (isViral) frontBackCos * 2.2f else 0f
                        val airBaseDb = (params.hfDampingRatio - 0.7f) * 2.2f + frontAirTiltDb

                        // Positive panSin -> Vocal swings RIGHT (+dB R, cut L); Bass/Low-Mid swings LEFT (+dB L, cut R)
                        val bassBoostL = (panSin.coerceAtLeast(0f)) * (if (isViral) 3.4f else 2.8f) * splitSep
                        val bassCutL = ((-panSin).coerceAtLeast(0f)) * (if (isViral) 17.5f else 16.5f) * splitSep
                        val bassBoostR = ((-panSin).coerceAtLeast(0f)) * (if (isViral) 3.4f else 2.8f) * splitSep
                        val bassCutR = (panSin.coerceAtLeast(0f)) * (if (isViral) 17.5f else 16.5f) * splitSep

                        val vocalBoostL = ((-panSin).coerceAtLeast(0f)) * (if (isViral) 3.6f else 3.2f) * splitSep
                        val vocalCutL = (panSin.coerceAtLeast(0f)) * (if (isViral) 18.0f else 17.5f) * splitSep
                        val vocalBoostR = (panSin.coerceAtLeast(0f)) * (if (isViral) 3.6f else 3.2f) * splitSep
                        val vocalCutR = ((-panSin).coerceAtLeast(0f)) * (if (isViral) 18.0f else 17.5f) * splitSep

                        val bassWeights = floatArrayOf(1.0f, 1.0f, 0.85f)
                        for (i in 0..2) {
                            val w = bassWeights[i]
                            val gL = (bassBaseDb * (if (i == 0) 1f else 0.65f) + bassBoostL * w - bassCutL * w)
                                .coerceIn(-18.5f, 6.2f)
                            val gR = (bassBaseDb * (if (i == 0) 1f else 0.65f) + bassBoostR * w - bassCutR * w)
                                .coerceIn(-18.5f, 6.2f)
                            bL[i].gain = gL
                            bR[i].gain = gR
                            dp.setPreEqBandByChannelIndex(0, i, bL[i])
                            dp.setPreEqBandByChannelIndex(1, i, bR[i])
                        }

                        val vocalWeights = floatArrayOf(0.88f, 1.0f, 0.92f)
                        for (j in 0..2) {
                            val idx = 3 + j
                            val w = vocalWeights[j]
                            val air = if (j == 2) airBaseDb else if (isViral) frontBackCos * 0.9f else 0f
                            val gL = (air + vocalBoostL * w - vocalCutL * w).coerceIn(-19.5f, 6.2f)
                            val gR = (air + vocalBoostR * w - vocalCutR * w).coerceIn(-19.5f, 6.2f)
                            bL[idx].gain = gL
                            bR[idx].gain = gR
                            dp.setPreEqBandByChannelIndex(0, idx, bL[idx])
                            dp.setPreEqBandByChannelIndex(1, idx, bR[idx])
                        }
                    } else {
                        // Classic full-mix 16D stereo pan fallback when Split-Band is turned off
                        val panSwingDb = 18.0f * depth
                        val distanceDropDb = ((1f - frontBackCos) * 0.5f) * 3.8f
                        val gainLeftDb = (-panSin * panSwingDb - distanceDropDb).coerceIn(-24f, 2.5f)
                        val gainRightDb = (panSin * panSwingDb - distanceDropDb).coerceIn(-24f, 2.5f)
                        dp.setInputGainbyChannel(0, gainLeftDb)
                        dp.setInputGainbyChannel(1, gainRightDb)
                        if (bL != null && bR != null) {
                            val bassDb = params.bassBoost * 2.2f
                            for (idx in SPLIT_BAND_FREQS.indices) {
                                val g = if (idx <= 1) bassDb else 0f
                                bL[idx].gain = g
                                bR[idx].gain = g
                                dp.setPreEqBandByChannelIndex(0, idx, bL[idx])
                                dp.setPreEqBandByChannelIndex(1, idx, bR[idx])
                            }
                        }
                    }
                }
            }
        }

        virtualizer?.let { virt ->
            runCatching {
                if (active && virt.strengthSupported && virt.hasControl()) {
                    val modStrength = (params.spatialWidth * 700f + orbitWave * depth * 300f)
                        .toInt().coerceIn(0, 1000).toShort()
                    virt.setStrength(modStrength)
                }
            }
        }
    }

    fun release() {
        runCatching { dynamics?.enabled = false; dynamics?.release() }
        runCatching { equalizer?.enabled = false; equalizer?.release() }
        runCatching { envReverb?.enabled = false; envReverb?.release() }
        runCatching { presetReverb?.enabled = false; presetReverb?.release() }
        runCatching { virtualizer?.enabled = false; virtualizer?.release() }
        runCatching { bassBoost?.enabled = false; bassBoost?.release() }
        dynamics = null
        equalizer = null
        envReverb = null
        presetReverb = null
        virtualizer = null
        bassBoost = null
    }
}

/**
 * Coordinates Android's global audio output mix (session 0), dynamically discovered
 * third-party app audio sessions, the smooth ~40Hz Split-Band 16D orbital modulator
 * (Vocals one side, Bass & Low-Mid opposite side), the built-in Studio Reverb live
 * capture engine, and the built-in AuditionSynthEngine.
 */
object GlobalAudioEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var orbitJob: Job? = null
    private val rackLock = Any()

    private val _params = MutableStateFlow(BuiltInPresets.ALL.first().params)
    val params: StateFlow<AudioDspParams> = _params.asStateFlow()

    private val _orbitAngleRad = MutableStateFlow(0.6f)
    val orbitAngleRad: StateFlow<Float> = _orbitAngleRad.asStateFlow()

    private val _runtime = MutableStateFlow(EngineRuntimeSnapshot())
    val runtime: StateFlow<EngineRuntimeSnapshot> = _runtime.asStateFlow()

    @Volatile
    private var sessionZeroRack: SessionEffectRack? = null
    private val appSessionRacks = ConcurrentHashMap<Int, SessionEffectRack>()
    @Volatile
    private var lastAdbScanStatus: String = "Waiting for service start"

    @Volatile
    var nativeSampleRate: Int = 48000
        private set

    fun configureNativeSampleRate(context: Context) {
        val am = context.getSystemService(AudioManager::class.java)
        val raw = am?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
        if (raw == 44100 || raw == 48000) {
            nativeSampleRate = raw
            captureEngine.preferredSampleRate = raw
            auditionSynth.preferredSampleRate = raw
        }
    }

    val auditionSynth = AuditionSynthEngine(
        getParams = { _params.value },
        getOrbitAngleRad = { _orbitAngleRad.value },
    )

    val captureEngine = AudioCaptureEngine(
        getParams = { _params.value },
        getOrbitAngleRad = { _orbitAngleRad.value },
    )

    init {
        startOrbitLoop()
        scope.launch {
            captureEngine.isCapturing.collect {
                applyStaticAllRacks()
                applyOrbitAllRacks()
                publishRuntimeSnapshot(_runtime.value.serviceRunning)
            }
        }
    }

    fun setServiceRunning(running: Boolean) {
        if (running) {
            ensureSessionZeroAttached()
            applyStaticAllRacks()
            applyOrbitAllRacks()
        } else {
            captureEngine.stopCapture()
            releaseAllRacks()
        }
        publishRuntimeSnapshot(running)
    }

    fun updateParams(newParams: AudioDspParams) {
        _params.value = newParams
        if (newParams.engineEnabled && sessionZeroRack == null) {
            ensureSessionZeroAttached()
        }
        applyStaticAllRacks()
        applyOrbitAllRacks()
        publishRuntimeSnapshot(_runtime.value.serviceRunning)
    }

    fun updateAdbScanStatus(status: String) {
        lastAdbScanStatus = status
        publishRuntimeSnapshot(_runtime.value.serviceRunning)
    }

    fun syncDiscoveredSessions(discovered: List<DiscoveredAudioSession>) {
        if (!_params.value.engineEnabled && !_runtime.value.serviceRunning) return
        val bypass = captureEngine.isCapturing.value
        var changed = false
        discovered.forEach { s ->
            if (s.sessionId > 0) {
                val existing = appSessionRacks[s.sessionId]
                if (existing == null) {
                    val rack = SessionEffectRack(s.sessionId, s.packageName)
                    synchronized(rackLock) {
                        rack.attach()
                        rack.applyParams(_params.value, _orbitAngleRad.value, bypass)
                        appSessionRacks[s.sessionId] = rack
                    }
                    changed = true
                } else if (existing.packageName != s.packageName && s.packageName.isNotBlank()) {
                    existing.packageName = s.packageName
                    changed = true
                }
            }
        }
        if (changed) {
            publishRuntimeSnapshot(_runtime.value.serviceRunning)
        }
    }

    fun attachExternalSession(sessionId: Int, packageName: String) {
        if (sessionId <= 0) return
        val bypass = captureEngine.isCapturing.value
        val existing = appSessionRacks[sessionId]
        if (existing != null) {
            synchronized(rackLock) {
                existing.applyParams(_params.value, _orbitAngleRad.value, bypass)
            }
            return
        }
        val rack = SessionEffectRack(sessionId, packageName)
        synchronized(rackLock) {
            rack.attach()
            rack.applyParams(_params.value, _orbitAngleRad.value, bypass)
            appSessionRacks[sessionId] = rack
        }
        publishRuntimeSnapshot(_runtime.value.serviceRunning)
    }

    fun detachExternalSession(sessionId: Int) {
        synchronized(rackLock) {
            appSessionRacks.remove(sessionId)?.release()
        }
        publishRuntimeSnapshot(_runtime.value.serviceRunning)
    }

    private fun ensureSessionZeroAttached() {
        synchronized(rackLock) {
            if (sessionZeroRack != null) return
            val rack = SessionEffectRack(sessionId = 0, packageName = "Global Mix (All Apps)")
            rack.attach()
            sessionZeroRack = rack
        }
        publishRuntimeSnapshot(_runtime.value.serviceRunning)
    }

    private fun applyStaticAllRacks() {
        val p = _params.value
        val bypass = captureEngine.isCapturing.value
        synchronized(rackLock) {
            sessionZeroRack?.applyStaticEffects(p, bypass)
            appSessionRacks.values.forEach { it.applyStaticEffects(p, bypass) }
        }
    }

    private fun applyOrbitAllRacks() {
        val p = _params.value
        val angle = _orbitAngleRad.value
        val bypass = captureEngine.isCapturing.value
        synchronized(rackLock) {
            sessionZeroRack?.applyOrbitFrame(p, angle, bypass)
            appSessionRacks.values.forEach { it.applyOrbitFrame(p, angle, bypass) }
        }
    }

    private fun releaseAllRacks() {
        synchronized(rackLock) {
            sessionZeroRack?.release()
            sessionZeroRack = null
            appSessionRacks.values.forEach { it.release() }
            appSessionRacks.clear()
        }
        publishRuntimeSnapshot(false)
    }

    private fun publishRuntimeSnapshot(serviceRunning: Boolean) {
        val zero: SessionEffectRack?
        val allRacks: List<SessionEffectRack>
        val sessions: List<ActiveSessionInfo>
        synchronized(rackLock) {
            zero = sessionZeroRack
            allRacks = buildList {
                if (zero != null) add(zero)
                addAll(appSessionRacks.values)
            }
            sessions = allRacks.map { rack ->
                ActiveSessionInfo(
                    sessionId = rack.sessionId,
                    packageName = rack.packageName.ifBlank { "External Audio App" },
                    attachedEffects = rack.attachedNames(),
                )
            }
        }

        val p = _params.value
        val totalAttachedCount = allRacks.sumOf { it.attachedNames().size }
        val zeroCount = zero?.attachedNames()?.size ?: 0
        val appCount = appSessionRacks.size
        val modeNote = if (p.splitBandEnabled) "Vocal/Bass Split 16D" else "Classic 16D"
        val statusNote = when {
            captureEngine.isCapturing.value && p.engineEnabled ->
                "Built-in Reverb Live (${p.space.label}) + $modeNote"
            !p.engineEnabled -> "Standby — Engine Paused"
            allRacks.isEmpty() -> "Waiting for audio session attachment"
            totalAttachedCount > 0 ->
                "$modeNote • $zeroCount Global + $appCount app session(s)"
            else -> "Tap Enable Live Reverb or grant DUMP via ADB"
        }

        _runtime.value = EngineRuntimeSnapshot(
            serviceRunning = serviceRunning,
            sessionZeroAttached = totalAttachedCount > 0,
            dynamicsAvailable = allRacks.any { it.dynamics != null },
            equalizerAvailable = allRacks.any { it.equalizer != null },
            envReverbAvailable = allRacks.any { it.envReverb != null },
            virtualizerAvailable = allRacks.any { it.virtualizer != null },
            bassBoostAvailable = allRacks.any { it.bassBoost != null },
            presetReverbAvailable = allRacks.any { it.presetReverb != null },
            adbScanStatus = lastAdbScanStatus,
            diagnosticLog = zero?.summaryLog().orEmpty(),
            statusNote = statusNote,
            activeSessions = sessions,
        )
    }

    private fun startOrbitLoop() {
        orbitJob?.cancel()
        var phase = 0.0
        orbitJob = scope.launch {
            while (isActive) {
                val p = _params.value
                val shouldAnimate = p.orbitEnabled && (
                    p.engineEnabled ||
                        auditionSynth.isPlaying.value ||
                        captureEngine.isCapturing.value
                    )
                if (shouldAnimate) {
                    phase += 0.025 * (2.0 * PI * p.orbitSpeedHz.coerceIn(0.05f, 2.0f))
                    val rawAngle = when (p.orbitMode) {
                        OrbitMode.VIRAL_16D -> phase + sin(phase * 2.0) * 0.24 // hypnotic ear-linger YouTube 16D wave
                        OrbitMode.CIRCULAR -> phase
                        OrbitMode.FIGURE_EIGHT -> sin(phase) * PI
                        OrbitMode.STADIUM_SWEEP -> sin(phase * 0.85) * (PI * 0.72)
                    }
                    _orbitAngleRad.value = rawAngle.toFloat()

                    if (p.engineEnabled) {
                        applyOrbitAllRacks()
                    }
                }
                delay(25L)
            }
        }
    }
}
