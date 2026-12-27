package com.example.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.EnvironmentalReverb
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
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
    val envReverbAvailable: Boolean = false,
    val virtualizerAvailable: Boolean = false,
    val bassBoostAvailable: Boolean = false,
    val presetReverbAvailable: Boolean = false,
    val statusNote: String = "Standby",
    val activeSessions: List<ActiveSessionInfo> = emptyList(),
)

private class SessionEffectRack(val sessionId: Int, val packageName: String) {
    var envReverb: EnvironmentalReverb? = null
    var presetReverb: PresetReverb? = null
    var virtualizer: Virtualizer? = null
    var bassBoost: BassBoost? = null

    fun attach(): List<String> {
        val attached = mutableListOf<String>()
        envReverb = runCatching {
            EnvironmentalReverb(0, sessionId).also { attached.add("EnvironmentalReverb") }
        }.getOrNull()

        presetReverb = runCatching {
            PresetReverb(0, sessionId).also { attached.add("PresetReverb") }
        }.getOrNull()

        virtualizer = runCatching {
            Virtualizer(0, sessionId).also { attached.add("Virtualizer") }
        }.getOrNull()

        bassBoost = runCatching {
            BassBoost(0, sessionId).also { attached.add("BassBoost") }
        }.getOrNull()

        return attached
    }

    fun applyParams(params: AudioDspParams, orbitAngleRad: Float) {
        val active = params.engineEnabled
        val depth = if (params.orbitEnabled) params.orbitDepth else 0f
        val orbitWave = 0.5f + 0.5f * sin(orbitAngleRad.toDouble()).toFloat()
        val frontBack = 0.5f + 0.5f * cos(orbitAngleRad.toDouble()).toFloat()

        // EnvironmentalReverb: true room, stadium, decay, reflections, diffusion & density
        envReverb?.let { er ->
            runCatching {
                er.enabled = active
                if (active) {
                    val roomMb = ((-6000f) + params.roomLevel * 6000f).toInt().coerceIn(-9000, 0).toShort()
                    val roomHfMb = ((-4000f) + params.hfDampingRatio.coerceIn(0.1f, 2f) * 1800f)
                        .toInt().coerceIn(-9000, 0).toShort()
                    val decayMs = params.decayTimeMs.toInt().coerceIn(100, 20000)
                    val decayHfRatio = (params.hfDampingRatio * 1000f).toInt().coerceIn(100, 2000).toShort()
                    val reflectionsMb = ((-4500f) + params.earlyReflections * 5000f)
                        .toInt().coerceIn(-9000, 1000).toShort()
                    val reflectionsDelayMs = (params.echoDelayMs * 0.25f)
                        .toInt().coerceIn(0, 300)
                    val reverbBaseMb = -4500f + params.stadiumMix * 6200f
                    val echoLiftMb = if (params.echoEnabled) params.echoMix * 600f else 0f
                    val orbitShiftMb = (frontBack - 0.5f) * 400f * depth
                    val reverbLevelMb = (reverbBaseMb + echoLiftMb + orbitShiftMb)
                        .toInt().coerceIn(-9000, 2000).toShort()
                    val reverbDelayMs = params.preDelayMs.toInt().coerceIn(0, 100)
                    val diffusionPermille = (params.diffusion * 1000f).toInt().coerceIn(0, 1000).toShort()
                    val densityPermille = (params.roomDensity * 1000f).toInt().coerceIn(0, 1000).toShort()

                    er.roomLevel = roomMb
                    er.roomHFLevel = roomHfMb
                    er.decayTime = decayMs
                    er.decayHFRatio = decayHfRatio
                    er.reflectionsLevel = reflectionsMb
                    er.reflectionsDelay = reflectionsDelayMs
                    er.reverbLevel = reverbLevelMb
                    er.reverbDelay = reverbDelayMs
                    er.diffusion = diffusionPermille
                    er.density = densityPermille
                }
            }
        }

        // PresetReverb acts as fallback/companion space selector on devices with limited EnvReverb
        presetReverb?.let { pr ->
            runCatching {
                pr.enabled = active && envReverb == null
                if (active) {
                    pr.preset = params.space.presetReverbId
                }
            }
        }

        // Virtualizer: modulated dynamically by 16D orbital motion
        virtualizer?.let { virt ->
            runCatching {
                virt.enabled = active
                if (active && virt.strengthSupported) {
                    val modStrength = (params.spatialWidth * 780f + orbitWave * depth * 220f)
                        .toInt().coerceIn(0, 1000).toShort()
                    virt.setStrength(modStrength)
                }
            }
        }

        // BassBoost
        bassBoost?.let { bb ->
            runCatching {
                bb.enabled = active
                if (active && bb.strengthSupported) {
                    bb.setStrength((params.bassBoost * 1000f).toInt().coerceIn(0, 1000).toShort())
                }
            }
        }
    }

    fun release() {
        runCatching { envReverb?.enabled = false; envReverb?.release() }
        runCatching { presetReverb?.enabled = false; presetReverb?.release() }
        runCatching { virtualizer?.enabled = false; virtualizer?.release() }
        runCatching { bassBoost?.enabled = false; bassBoost?.release() }
        envReverb = null
        presetReverb = null
        virtualizer = null
        bassBoost = null
    }
}

/**
 * Coordinates Android's global audio output mix (session 0), dynamically captured
 * third-party app audio sessions, the 16D orbital modulator loop, and the local
 * real-time AuditionSynthEngine.
 */
object GlobalAudioEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var orbitJob: Job? = null

    private val _params = MutableStateFlow(BuiltInPresets.ALL[1].params) // Start showcasing Mega Stadium defaults
    val params: StateFlow<AudioDspParams> = _params.asStateFlow()

    private val _orbitAngleRad = MutableStateFlow(0.6f)
    val orbitAngleRad: StateFlow<Float> = _orbitAngleRad.asStateFlow()

    private val _runtime = MutableStateFlow(EngineRuntimeSnapshot())
    val runtime: StateFlow<EngineRuntimeSnapshot> = _runtime.asStateFlow()

    private var sessionZeroRack: SessionEffectRack? = null
    private val appSessionRacks = LinkedHashMap<Int, SessionEffectRack>()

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
        val rack = SessionEffectRack(sessionId = 0, packageName = "Global Output Mix (All Apps)")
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
                        attachedEffects = buildList {
                            if (zero.envReverb != null) add("EnvReverb")
                            if (zero.virtualizer != null) add("Virtualizer")
                            if (zero.bassBoost != null) add("BassBoost")
                            if (zero.presetReverb != null) add("PresetReverb")
                        },
                    )
                )
            }
            appSessionRacks.values.forEach { rack ->
                add(
                    ActiveSessionInfo(
                        sessionId = rack.sessionId,
                        packageName = rack.packageName.ifBlank { "External Audio App" },
                        attachedEffects = buildList {
                            if (rack.envReverb != null) add("EnvReverb")
                            if (rack.virtualizer != null) add("Virtualizer")
                            if (rack.bassBoost != null) add("BassBoost")
                            if (rack.presetReverb != null) add("PresetReverb")
                        },
                    )
                )
            }
        }

        val p = _params.value
        val statusNote = when {
            !p.engineEnabled -> "Standby — Engine Paused"
            zero == null -> "Waiting for audio session attachment"
            zero.envReverb != null -> "Live on Global Mix + ${appSessionRacks.size} app session(s)"
            zero.virtualizer != null || zero.presetReverb != null ->
                "Active (Device uses Virtualizer/PresetReverb fallback)"
            else -> "Hardware session 0 restricted — use Audition Synth or ADB diagnostics"
        }

        _runtime.value = EngineRuntimeSnapshot(
            serviceRunning = serviceRunning,
            sessionZeroAttached = zero != null && (zero.envReverb != null || zero.virtualizer != null || zero.presetReverb != null),
            envReverbAvailable = zero?.envReverb != null,
            virtualizerAvailable = zero?.virtualizer != null,
            bassBoostAvailable = zero?.bassBoost != null,
            presetReverbAvailable = zero?.presetReverb != null,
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
                    if (p.engineEnabled && now - lastApplyTimeMs > 120L) {
                        applyAllRacks()
                        lastApplyTimeMs = now
                    }
                }
                delay(33L)
            }
        }
    }
}
