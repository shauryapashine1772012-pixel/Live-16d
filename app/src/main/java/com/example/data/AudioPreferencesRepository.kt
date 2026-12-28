package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.AcousticSpace
import com.example.audio.AudioDspParams
import com.example.audio.AudioPreset
import com.example.audio.OrbitMode
import com.example.audio.ReverbBackend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.hexaDataStore: DataStore<Preferences> by preferencesDataStore(name = "hexa16d_prefs")

data class StoredAppState(
    val params: AudioDspParams,
    val activePresetId: String,
    val customPresets: List<AudioPreset>,
    val autoStartOnBoot: Boolean,
    val keepAliveEnabled: Boolean,
    val customWallpaperPath: String = "",
    val wallpaperDim: Float = 0.48f,
)

class AudioPreferencesRepository(private val context: Context) {

    private object Keys {
        val ENGINE_ENABLED = booleanPreferencesKey("engine_enabled")
        val SPACE = stringPreferencesKey("space")
        val REVERB_BACKEND = stringPreferencesKey("reverb_backend")
        val ORBIT_ENABLED = booleanPreferencesKey("orbit_enabled")
        val ORBIT_MODE = stringPreferencesKey("orbit_mode")
        val ORBIT_SPEED = floatPreferencesKey("orbit_speed")
        val ORBIT_DEPTH = floatPreferencesKey("orbit_depth")
        val SPLIT_BAND_ENABLED = booleanPreferencesKey("split_band_enabled")
        val SPLIT_BAND_SEPARATION = floatPreferencesKey("split_band_separation")
        val SPATIAL_WIDTH = floatPreferencesKey("spatial_width")
        val BASS_BOOST = floatPreferencesKey("bass_boost")
        val ROOM_LEVEL = floatPreferencesKey("room_level")
        val ROOM_DENSITY = floatPreferencesKey("room_density")
        val DIFFUSION = floatPreferencesKey("diffusion")
        val EARLY_REFLECTIONS = floatPreferencesKey("early_reflections")
        val STADIUM_MIX = floatPreferencesKey("stadium_mix")
        val PRE_DELAY_MS = floatPreferencesKey("pre_delay_ms")
        val HF_DAMPING = floatPreferencesKey("hf_damping")
        val ECHO_ENABLED = booleanPreferencesKey("echo_enabled")
        val ECHO_DELAY_MS = floatPreferencesKey("echo_delay_ms")
        val ECHO_FEEDBACK = floatPreferencesKey("echo_feedback")
        val ECHO_MIX = floatPreferencesKey("echo_mix")
        val ECHO_PING_PONG = floatPreferencesKey("echo_ping_pong")
        val DECAY_TIME_MS = floatPreferencesKey("decay_time_ms")

        val ACTIVE_PRESET_ID = stringPreferencesKey("active_preset_id")
        val CUSTOM_PRESETS_JSON = stringPreferencesKey("custom_presets_json")
        val AUTO_START_BOOT = booleanPreferencesKey("auto_start_boot")
        val KEEP_ALIVE = booleanPreferencesKey("keep_alive")
        val CUSTOM_WALLPAPER_PATH = stringPreferencesKey("custom_wallpaper_path")
        val WALLPAPER_DIM = floatPreferencesKey("wallpaper_dim")
    }

    private fun parseAcousticSpace(raw: String?): AcousticSpace = when (raw) {
        "ROOM" -> AcousticSpace.MEDIUM
        "STUDIO" -> AcousticSpace.SMALL
        "CUSTOM_IRS", null, "" -> AcousticSpace.HALL
        else -> runCatching { AcousticSpace.valueOf(raw) }.getOrDefault(AcousticSpace.HALL)
    }

    private fun parseReverbBackend(raw: String?): ReverbBackend =
        raw?.let { runCatching { ReverbBackend.valueOf(it) }.getOrNull() } ?: ReverbBackend.AUTO

    val stateFlow: Flow<StoredAppState> = context.hexaDataStore.data.map { prefs ->
        val params = AudioDspParams(
            engineEnabled = prefs[Keys.ENGINE_ENABLED] ?: false,
            space = parseAcousticSpace(prefs[Keys.SPACE]),
            reverbBackend = parseReverbBackend(prefs[Keys.REVERB_BACKEND]),
            orbitEnabled = prefs[Keys.ORBIT_ENABLED] ?: true,
            orbitMode = prefs[Keys.ORBIT_MODE]?.let { runCatching { OrbitMode.valueOf(it) }.getOrNull() }
                ?: OrbitMode.CIRCULAR,
            orbitSpeedHz = prefs[Keys.ORBIT_SPEED] ?: 0.28f,
            orbitDepth = prefs[Keys.ORBIT_DEPTH] ?: 0.94f,
            splitBandEnabled = prefs[Keys.SPLIT_BAND_ENABLED] ?: true,
            splitBandSeparation = prefs[Keys.SPLIT_BAND_SEPARATION] ?: 0.90f,
            spatialWidth = prefs[Keys.SPATIAL_WIDTH] ?: 0.90f,
            bassBoost = prefs[Keys.BASS_BOOST] ?: 0.48f,
            roomLevel = prefs[Keys.ROOM_LEVEL] ?: 0.66f,
            roomDensity = prefs[Keys.ROOM_DENSITY] ?: 0.84f,
            diffusion = prefs[Keys.DIFFUSION] ?: 0.90f,
            earlyReflections = prefs[Keys.EARLY_REFLECTIONS] ?: 0.68f,
            stadiumMix = prefs[Keys.STADIUM_MIX] ?: 0.84f,
            preDelayMs = prefs[Keys.PRE_DELAY_MS] ?: 44f,
            hfDampingRatio = prefs[Keys.HF_DAMPING] ?: 0.82f,
            echoEnabled = prefs[Keys.ECHO_ENABLED] ?: true,
            echoDelayMs = prefs[Keys.ECHO_DELAY_MS] ?: 390f,
            echoFeedback = prefs[Keys.ECHO_FEEDBACK] ?: 0.42f,
            echoMix = prefs[Keys.ECHO_MIX] ?: 0.36f,
            echoPingPong = prefs[Keys.ECHO_PING_PONG] ?: 0.80f,
            decayTimeMs = prefs[Keys.DECAY_TIME_MS] ?: 4200f,
        )
        StoredAppState(
            params = params,
            activePresetId = prefs[Keys.ACTIVE_PRESET_ID] ?: "preset_viral_16d_deewane",
            customPresets = decodePresets(prefs[Keys.CUSTOM_PRESETS_JSON]),
            autoStartOnBoot = prefs[Keys.AUTO_START_BOOT] ?: false,
            keepAliveEnabled = prefs[Keys.KEEP_ALIVE] ?: true,
            customWallpaperPath = prefs[Keys.CUSTOM_WALLPAPER_PATH] ?: "",
            wallpaperDim = prefs[Keys.WALLPAPER_DIM] ?: 0.48f,
        )
    }

    suspend fun getSnapshot(): StoredAppState = stateFlow.first()

    suspend fun saveParams(params: AudioDspParams, activePresetId: String) {
        context.hexaDataStore.edit { prefs ->
            prefs[Keys.ENGINE_ENABLED] = params.engineEnabled
            prefs[Keys.SPACE] = params.space.name
            prefs[Keys.REVERB_BACKEND] = params.reverbBackend.name
            prefs[Keys.ORBIT_ENABLED] = params.orbitEnabled
            prefs[Keys.ORBIT_MODE] = params.orbitMode.name
            prefs[Keys.ORBIT_SPEED] = params.orbitSpeedHz
            prefs[Keys.ORBIT_DEPTH] = params.orbitDepth
            prefs[Keys.SPLIT_BAND_ENABLED] = params.splitBandEnabled
            prefs[Keys.SPLIT_BAND_SEPARATION] = params.splitBandSeparation
            prefs[Keys.SPATIAL_WIDTH] = params.spatialWidth
            prefs[Keys.BASS_BOOST] = params.bassBoost
            prefs[Keys.ROOM_LEVEL] = params.roomLevel
            prefs[Keys.ROOM_DENSITY] = params.roomDensity
            prefs[Keys.DIFFUSION] = params.diffusion
            prefs[Keys.EARLY_REFLECTIONS] = params.earlyReflections
            prefs[Keys.STADIUM_MIX] = params.stadiumMix
            prefs[Keys.PRE_DELAY_MS] = params.preDelayMs
            prefs[Keys.HF_DAMPING] = params.hfDampingRatio
            prefs[Keys.ECHO_ENABLED] = params.echoEnabled
            prefs[Keys.ECHO_DELAY_MS] = params.echoDelayMs
            prefs[Keys.ECHO_FEEDBACK] = params.echoFeedback
            prefs[Keys.ECHO_MIX] = params.echoMix
            prefs[Keys.ECHO_PING_PONG] = params.echoPingPong
            prefs[Keys.DECAY_TIME_MS] = params.decayTimeMs
            prefs[Keys.ACTIVE_PRESET_ID] = activePresetId
        }
    }

    suspend fun saveCustomPresets(presets: List<AudioPreset>) {
        context.hexaDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_PRESETS_JSON] = encodePresets(presets)
        }
    }

    suspend fun setAutoStartOnBoot(enabled: Boolean) {
        context.hexaDataStore.edit { it[Keys.AUTO_START_BOOT] = enabled }
    }

    suspend fun setKeepAliveEnabled(enabled: Boolean) {
        context.hexaDataStore.edit { it[Keys.KEEP_ALIVE] = enabled }
    }

    suspend fun setCustomWallpaperPath(path: String) {
        context.hexaDataStore.edit { it[Keys.CUSTOM_WALLPAPER_PATH] = path }
    }

    suspend fun setWallpaperDim(dim: Float) {
        context.hexaDataStore.edit { it[Keys.WALLPAPER_DIM] = dim.coerceIn(0.15f, 0.85f) }
    }

    private fun encodePresets(presets: List<AudioPreset>): String {
        val arr = JSONArray()
        presets.forEach { preset ->
            val p = preset.params
            val paramsObj = JSONObject().apply {
                put("space", p.space.name)
                put("reverbBackend", p.reverbBackend.name)
                put("orbitEnabled", p.orbitEnabled)
                put("orbitMode", p.orbitMode.name)
                put("orbitSpeedHz", p.orbitSpeedHz.toDouble())
                put("orbitDepth", p.orbitDepth.toDouble())
                put("splitBandEnabled", p.splitBandEnabled)
                put("splitBandSeparation", p.splitBandSeparation.toDouble())
                put("spatialWidth", p.spatialWidth.toDouble())
                put("bassBoost", p.bassBoost.toDouble())
                put("roomLevel", p.roomLevel.toDouble())
                put("roomDensity", p.roomDensity.toDouble())
                put("diffusion", p.diffusion.toDouble())
                put("earlyReflections", p.earlyReflections.toDouble())
                put("stadiumMix", p.stadiumMix.toDouble())
                put("preDelayMs", p.preDelayMs.toDouble())
                put("hfDampingRatio", p.hfDampingRatio.toDouble())
                put("echoEnabled", p.echoEnabled)
                put("echoDelayMs", p.echoDelayMs.toDouble())
                put("echoFeedback", p.echoFeedback.toDouble())
                put("echoMix", p.echoMix.toDouble())
                put("echoPingPong", p.echoPingPong.toDouble())
                put("decayTimeMs", p.decayTimeMs.toDouble())
            }
            arr.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("subtitle", preset.subtitle)
                    put("params", paramsObj)
                }
            )
        }
        return arr.toString()
    }

    private fun decodePresets(raw: String?): List<AudioPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val pObj = obj.getJSONObject("params")
                    val params = AudioDspParams(
                        space = parseAcousticSpace(pObj.optString("space", "HALL")),
                        reverbBackend = parseReverbBackend(pObj.optString("reverbBackend", "AUTO")),
                        orbitEnabled = pObj.optBoolean("orbitEnabled", true),
                        orbitMode = runCatching { OrbitMode.valueOf(pObj.optString("orbitMode", "CIRCULAR")) }
                            .getOrDefault(OrbitMode.CIRCULAR),
                        orbitSpeedHz = pObj.optDouble("orbitSpeedHz", 0.28).toFloat(),
                        orbitDepth = pObj.optDouble("orbitDepth", 0.94).toFloat(),
                        splitBandEnabled = pObj.optBoolean("splitBandEnabled", true),
                        splitBandSeparation = pObj.optDouble("splitBandSeparation", 0.90).toFloat(),
                        spatialWidth = pObj.optDouble("spatialWidth", 0.90).toFloat(),
                        bassBoost = pObj.optDouble("bassBoost", 0.48).toFloat(),
                        roomLevel = pObj.optDouble("roomLevel", 0.66).toFloat(),
                        roomDensity = pObj.optDouble("roomDensity", 0.84).toFloat(),
                        diffusion = pObj.optDouble("diffusion", 0.90).toFloat(),
                        earlyReflections = pObj.optDouble("earlyReflections", 0.68).toFloat(),
                        stadiumMix = pObj.optDouble("stadiumMix", 0.84).toFloat(),
                        preDelayMs = pObj.optDouble("preDelayMs", 44.0).toFloat(),
                        hfDampingRatio = pObj.optDouble("hfDampingRatio", 0.82).toFloat(),
                        echoEnabled = pObj.optBoolean("echoEnabled", true),
                        echoDelayMs = pObj.optDouble("echoDelayMs", 390.0).toFloat(),
                        echoFeedback = pObj.optDouble("echoFeedback", 0.42).toFloat(),
                        echoMix = pObj.optDouble("echoMix", 0.36).toFloat(),
                        echoPingPong = pObj.optDouble("echoPingPong", 0.80).toFloat(),
                        decayTimeMs = pObj.optDouble("decayTimeMs", 4200.0).toFloat(),
                    )
                    add(
                        AudioPreset(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            subtitle = obj.optString("subtitle", "Custom acoustic profile"),
                            params = params,
                            isCustom = true,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
