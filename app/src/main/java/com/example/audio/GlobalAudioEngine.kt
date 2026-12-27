package com.example.audio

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
import kotlin.math.PI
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

private class SessionEffectRack(val sessionId: Int, var packageName: String) {
    var dynamics: DynamicsProcessing? = null
    var equalizer: Equalizer? = null
    var envReverb: EnvironmentalReverb? = null
    var presetReverb: PresetReverb? = null
    var virtualizer: Virtualizer? = null
    var bassBoost: BassBoost? = null

    private val attachNotes = mutableListOf<String>()

    fun attach(): List<String> {
        attachNotes.clear()
        val attached = mutableListOf<String>()

        // 1. DynamicsProcessing (API 28+) — TRUE Left/Right 16D orbital panner + Pre-EQ
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamics = runCatching {
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2, // stereo channels: 0 = Left, 1 = Right
                    true, 5, // pre-EQ with 5 bands
                    false, 0, // MBC off for clean low-latency dynamics
                    false, 0, // post-EQ off
                    true, // soft limiter on so loud reverb never clips
                ).build()
                DynamicsProcessing(EFFECT_PRIORITY, sessionId, config).also {
                    attached.add("16D Pan")
                    attachNotes.add("DP:OK")
                }
            }.onFailure { e ->
                attachNotes.add("DP:${e.javaClass.simpleName}")
            }.getOrNull()
        }

        // 2. Equalizer — universal Room/Stadium tonal voicing across almost all Android phones
        equalizer = runCatching {
            Equalizer(EFFECT_PRIORITY, sessionId).also {
                attached.add("EQ")
                attachNotes.add("EQ:OK(${it.numberOfBands}b)")
            }
        }.onFailure { e ->
            attachNotes.add("EQ:${e.javaClass.simpleName}")
        }.getOrNull()

        // 3. EnvironmentalReverb — Room, Stadium, Decay Time, Pre-Delay, Diffusion
        envReverb = runCatching {
            EnvironmentalReverb(EFFECT_PRIORITY, sessionId).also {
                attached.add("EnvReverb")
                attachNotes.add("EnvRev:OK")
            }
        }.onFailure { e ->
            attachNotes.add("EnvRev:${e.javaClass.simpleName}")
        }.getOrNull()

        // 4. PresetReverb — reliable companion/fallback whenever EnvReverb rejects setters
        presetReverb = runCatching {
            PresetReverb(EFFECT_PRIORITY, sessionId).also {
                attached.add("PresetRev")
                attachNotes.add("PreRev:OK")
            }
        }.onFailure { e ->
            attachNotes.add("PreRev:${e.javaClass.simpleName}")
        }.getOrNull()

        // 5. Virtualizer — spatial width modulated dynamically with 16D orbit
        virtualizer = runCatching {
            Virtualizer(EFFECT_PRIORITY, sessionId).also {
                attached.add("Virtualizer")
                attachNotes.add("Virt:OK")
            }
        }.onFailure { e ->
            attachNotes.add("Virt:${e.javaClass.simpleName}")
        }.getOrNull()

        // 6. BassBoost — low-end depth punch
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
        if (dynamics != null) add("16D Pan")
        if (equalizer != null) add("EQ")
        if (envReverb != null) add("EnvRev")
        if (presetReverb != null) add("PreRev")
        if (virtualizer != null) add("Virt")
        if (bassBoost != null) add("Bass")
    }

    fun summaryLog(): String = attachNotes.joinToString(" • ")

    fun applyParams(params: AudioDspParams, orbitAngleRad: Float) {
        val active = params.engineEnabled
        val depth = if (params.orbitEnabled) params.orbitDepth else 0f
        val panSin = sin(orbitAngleRad.toDouble()).toFloat() * depth // -1 (L) .. +1 (R)
        val frontBackCos = cos(orbitAngleRad.toDouble()).toFloat() * depth // +1 front .. -1 rear
        val orbitWave = 0.5f + 0.5f * panSin

        // 1. TRUE 16D Left/Right Orbit Pan + Air EQ via DynamicsProcessing (API 28+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamics?.let { dp ->
                runCatching {
                    dp.enabled = active
                    if (active) {
                        // Swing up to +/- 14 dB between L and R channels for unmistakable 16D orbit!
                        val panSwingDb = 11.5f * depth
                        val distanceDropDb = ((1f - frontBackCos) * 0.5f) * 3.2f
                        val gainLeftDb = (-panSin * panSwingDb - distanceDropDb).coerceIn(-18f, 6f)
                        val gainRightDb = (panSin * panSwingDb - distanceDropDb).coerceIn(-18f, 6f)

                        dp.setInputGainbyChannel(0, gainLeftDb)
                        dp.setInputGainbyChannel(1, gainRightDb)

                        // Shape 5-band Pre-EQ to match Room vs Stadium warmth & air
                        val bassDb = params.bassBoost * 6.5f + params.roomLevel * 1.5f
                        val midScoopDb = -params.stadiumMix * 2.5f
                        val airDb = (params.hfDampingRatio - 0.7f) * 4.0f + params.stadiumMix * 2.5f
                        val bandFreqs = floatArrayOf(65f, 220f, 800f, 3200f, 10000f)
                        val bandGains = floatArrayOf(
                            bassDb.coerceIn(-6f, 8f),
                            (params.roomLevel * 3.0f - params.stadiumMix * 1.5f).coerceIn(-6f, 6f),
                            midScoopDb.coerceIn(-6f, 6f),
                            (airDb * 0.75f).coerceIn(-6f, 7f),
                            airDb.coerceIn(-6f, 8f),
                        )
                        val preEq = DynamicsProcessing.Eq(true, true, 5)
                        for (b in 0 until 5) {
                            preEq.getBand(b).apply {
                                isEnabled = true
                                cutoffFrequency = bandFreqs[b]
                                gain = bandGains[b]
                            }
                        }
                        dp.setPreEqAllChannelsTo(preEq)
                    }
                }
            }
        }

        // 2. Universal 5-Band Equalizer (works on almost all devices even when DP/EnvReverb blocked)
        equalizer?.let { eq ->
            runCatching {
                val range = eq.bandLevelRange
                val minMb = range[0].toInt()
                val maxMb = range[1].toInt()
                val count = eq.numberOfBands.toInt()
                if (active && count > 0) {
                    val bassTarget = (params.bassBoost * 0.85f + params.roomLevel * 0.2f).coerceIn(0f, 1f)
                    val airTarget = (params.stadiumMix * 0.55f + (params.hfDampingRatio / 2f) * 0.45f).coerceIn(0f, 1f)
                    for (b in 0 until count) {
                        val pos = if (count > 1) b.toFloat() / (count - 1) else 0.5f
                        val gainNorm = when {
                            pos < 0.25f -> bassTarget * 0.78f
                            pos < 0.5f -> (params.roomLevel * 0.28f - params.stadiumMix * 0.22f)
                            pos < 0.75f -> (params.echoMix * 0.22f)
                            else -> airTarget * 0.70f
                        }.coerceIn(-0.45f, 0.85f)
                        val mb = (gainNorm * maxMb).toInt().coerceIn(minMb, maxMb).toShort()
                        runCatching { eq.setBandLevel(b.toShort(), mb) }
                    }
                }
                eq.enabled = active
            }
        }

        // 3. EnvironmentalReverb — set each property individually BEFORE enabling so 1 bad HAL setter can't abort the rest
        var envReverbActuallyEnabled = false
        envReverb?.let { er ->
            if (active) {
                val roomMb = ((-4500f) + params.roomLevel * 4500f).toInt().coerceIn(-9000, 0).toShort()
                val roomHfMb = ((-3000f) + params.hfDampingRatio.coerceIn(0.1f, 2f) * 1400f)
                    .toInt().coerceIn(-9000, 0).toShort()
                val decayMs = params.decayTimeMs.toInt().coerceIn(100, 20000)
                val decayHfRatio = (params.hfDampingRatio * 1000f).toInt().coerceIn(100, 2000).toShort()
                val reflectionsMb = ((-3500f) + params.earlyReflections * 4000f)
                    .toInt().coerceIn(-9000, 1000).toShort()
                val reflectionsDelayMs = (params.echoDelayMs * 0.25f).toInt().coerceIn(0, 300)
                val reverbBaseMb = -3200f + params.stadiumMix * 4800f
                val echoLiftMb = if (params.echoEnabled) params.echoMix * 450f else 0f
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
                er.enabled = active
                envReverbActuallyEnabled = er.enabled
            }
        }

        // 4. PresetReverb — active whenever EnvReverb isn't enabled on this device HAL
        presetReverb?.let { pr ->
            val usePreset = active && !envReverbActuallyEnabled
            runCatching {
                if (usePreset) {
                    pr.preset = params.space.presetReverbId
                }
                pr.enabled = usePreset
            }
        }

        // 5. Virtualizer — spatial width + orbit shimmer
        virtualizer?.let { virt ->
            runCatching {
                if (active) {
                    runCatching { virt.forceVirtualizationMode(Virtualizer.VIRTUALIZATION_MODE_AUTO) }
                    if (virt.strengthSupported) {
                        val modStrength = (params.spatialWidth * 720f + orbitWave * depth * 280f)
                            .toInt().coerceIn(0, 1000).toShort()
                        virt.setStrength(modStrength)
                    }
                }
                virt.enabled = active
            }
        }

        // 6. BassBoost
        bassBoost?.let { bb ->
            runCatching {
                if (active && bb.strengthSupported) {
                    bb.setStrength((params.bassBoost * 1000f).toInt().coerceIn(0, 1000).toShort())
                }
                bb.enabled = active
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
 * third-party app audio sessions (both via broadcast intents and ADB `dumpsys audio`),
 * the smooth 16D orbital modulator loop, and the local real-time AuditionSynthEngine.
 */
object GlobalAudioEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var orbitJob: Job? = null

    private val _params = MutableStateFlow(BuiltInPresets.ALL[1].params)
    val params: StateFlow<AudioDspParams> = _params.asStateFlow()

    private val _orbitAngleRad = MutableStateFlow(0.6f)
    val orbitAngleRad: StateFlow<Float> = _orbitAngleRad.asStateFlow()

    private val _runtime = MutableStateFlow(EngineRuntimeSnapshot())
    val runtime: StateFlow<EngineRuntimeSnapshot> = _runtime.asStateFlow()

    private var sessionZeroRack: SessionEffectRack? = null
    private val appSessionRacks = LinkedHashMap<Int, SessionEffectRack>()
    private var lastAdbScanStatus: String = "Waiting for service start"

    val auditionSynth = AuditionSynthEngine(
        getParams = { _params.value },
        getOrbitAngleRad = { _orbitAngleRad.value },
    )

    init {
        startOrbitLoop()
    }

    fun setServiceRunning(running: Boolean) {
        if (running) {
            ensureSessionZeroAttached()
            applyAllRacks()
        } else {
            releaseAllRacks()
        }
        publishRuntimeSnapshot(running)
    }

    fun updateParams(newParams: AudioDspParams) {
        _params.value = newParams
        if (newParams.engineEnabled && sessionZeroRack == null) {
            ensureSessionZeroAttached()
        }
        applyAllRacks()
        publishRuntimeSnapshot(_runtime.value.serviceRunning)
    }

    fun updateAdbScanStatus(status: String) {
        lastAdbScanStatus = status
        publishRuntimeSnapshot(_runtime.value.serviceRunning)
    }

    fun syncDiscoveredSessions(discovered: List<DiscoveredAudioSession>) {
        if (!_params.value.engineEnabled && !_runtime.value.serviceRunning) return
        var changed = false
        discovered.forEach { s ->
            if (s.sessionId > 0) {
                val existing = appSessionRacks[s.sessionId]
                if (existing == null) {
                    val rack = SessionEffectRack(s.sessionId, s.packageName)
                    rack.attach()
                    rack.applyParams(_params.value, _orbitAngleRad.value)
                    appSessionRacks[s.sessionId] = rack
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
        val existing = appSessionRacks[sessionId]
        if (existing != null) {
            existing.applyParams(_params.value, _orbitAngleRad.value)
            return
        }
        val rack = SessionEffectRack(sessionId, packageName)
        rack.attach()
        rack.applyParams(_params.value, _orbitAngleRad.value)
        appSessionRacks[sessionId] = rack
        publishRuntimeSnapshot(_runtime.value.serviceRunning)
    }

    fun detachExternalSession(sessionId: Int) {
        appSessionRacks.remove(sessionId)?.release()
        publishRuntimeSnapshot(_runtime.value.serviceRunning)
    }

    private fun ensureSessionZeroAttached() {
        if (sessionZeroRack != null) return
        val rack = SessionEffectRack(sessionId = 0, packageName = "Global Mix (All Apps)")
        rack.attach()
        sessionZeroRack = rack
        publishRuntimeSnapshot(_runtime.value.serviceRunning)
    }

    private fun applyAllRacks() {
        val p = _params.value
        val angle = _orbitAngleRad.value
        sessionZeroRack?.applyParams(p, angle)
        appSessionRacks.values.forEach { it.applyParams(p, angle) }
    }

    private fun releaseAllRacks() {
        sessionZeroRack?.release()
        sessionZeroRack = null
        appSessionRacks.values.forEach { it.release() }
        appSessionRacks.clear()
        publishRuntimeSnapshot(false)
    }

    private fun publishRuntimeSnapshot(serviceRunning: Boolean) {
        val zero = sessionZeroRack
        val sessions = buildList {
            if (zero != null) {
                add(
                    ActiveSessionInfo(
                        sessionId = 0,
                        packageName = "Global Mix (All Apps)",
                        attachedEffects = zero.attachedNames(),
                    )
                )
            }
            appSessionRacks.values.forEach { rack ->
                add(
                    ActiveSessionInfo(
                        sessionId = rack.sessionId,
                        packageName = rack.packageName.ifBlank { "External Audio App" },
                        attachedEffects = rack.attachedNames(),
                    )
                )
            }
        }

        val p = _params.value
        val totalAttachedCount = (zero?.attachedNames()?.size ?: 0)
        val statusNote = when {
            !p.engineEnabled -> "Standby — Engine Paused"
            zero == null -> "Waiting for audio session attachment"
            totalAttachedCount > 0 ->
                "Live: $totalAttachedCount DSP module(s) on Global Mix + ${appSessionRacks.size} app session(s)"
            else -> "Session 0 restricted on this ROM — grant DUMP via ADB & play music"
        }

        _runtime.value = EngineRuntimeSnapshot(
            serviceRunning = serviceRunning,
            sessionZeroAttached = totalAttachedCount > 0,
            dynamicsAvailable = zero?.dynamics != null,
            equalizerAvailable = zero?.equalizer != null,
            envReverbAvailable = zero?.envReverb != null,
            virtualizerAvailable = zero?.virtualizer != null,
            bassBoostAvailable = zero?.bassBoost != null,
            presetReverbAvailable = zero?.presetReverb != null,
            adbScanStatus = lastAdbScanStatus,
            diagnosticLog = zero?.summaryLog().orEmpty(),
            statusNote = statusNote,
            activeSessions = sessions,
        )
    }

    private fun startOrbitLoop() {
        orbitJob?.cancel()
        var phase = 0.0
        var lastApplyTimeMs = 0L
        orbitJob = scope.launch {
            while (isActive) {
                val p = _params.value
                val shouldAnimate = p.orbitEnabled && (p.engineEnabled || auditionSynth.isPlaying.value)
                if (p.orbitMode == OrbitMode.MANUAL) {
                    _orbitAngleRad.value = Math.toRadians(p.manualAngleDeg.toDouble()).toFloat()
                } else if (shouldAnimate) {
                    phase += 0.033 * (2.0 * PI * p.orbitSpeedHz.coerceIn(0.05f, 2.0f))
                    val rawAngle = when (p.orbitMode) {
                        OrbitMode.CIRCULAR -> phase
                        OrbitMode.FIGURE_EIGHT -> sin(phase) * PI
                        OrbitMode.STADIUM_SWEEP -> sin(phase * 0.85) * (PI * 0.68)
                        OrbitMode.MANUAL -> Math.toRadians(p.manualAngleDeg.toDouble())
                    }
                    _orbitAngleRad.value = rawAngle.toFloat()

                    val now = System.currentTimeMillis()
                    if (p.engineEnabled && now - lastApplyTimeMs > 65L) {
                        applyAllRacks()
                        lastApplyTimeMs = now
                    }
                }
                delay(33L)
            }
        }
    }
}
