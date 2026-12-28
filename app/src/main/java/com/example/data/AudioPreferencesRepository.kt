package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.Binaural16DParams
import com.example.audio.LosslessParams
import com.example.audio.MotionPattern
import com.example.audio.ReverbParams
import com.example.audio.ReverbPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.hexaDataStore: DataStore<Preferences> by preferencesDataStore(name = "hexa16d_prefs")

data class StoredAppState(
    val customWallpaperPath: String = "",
    val wallpaperDim: Float = 0.48f,
    val binauralParams: Binaural16DParams = Binaural16DParams(),
    val reverbParams: ReverbParams = ReverbParams(),
    val losslessParams: LosslessParams = LosslessParams(),
)

class AudioPreferencesRepository(private val context: Context) {

    private object Keys {
        val CUSTOM_WALLPAPER_PATH = stringPreferencesKey("custom_wallpaper_path")
        val WALLPAPER_DIM = floatPreferencesKey("wallpaper_dim")

        val BINAURAL_ENABLED = booleanPreferencesKey("binaural_enabled")
        val BINAURAL_PATTERN = stringPreferencesKey("binaural_pattern")
        val BINAURAL_SPEED = floatPreferencesKey("binaural_speed_hz")
        val BINAURAL_DEPTH = floatPreferencesKey("binaural_depth")
        val BINAURAL_HEAD_SHADOW = floatPreferencesKey("binaural_head_shadow")
        val BINAURAL_EXT = floatPreferencesKey("binaural_externalization")
        val BINAURAL_ELEV = floatPreferencesKey("binaural_elevation_range")
        val BINAURAL_BASS = floatPreferencesKey("binaural_bass_warmth")
        val BINAURAL_WIDTH = floatPreferencesKey("binaural_stereo_width")
        val BINAURAL_GAIN = floatPreferencesKey("binaural_output_gain")

        val REVERB_ENABLED = booleanPreferencesKey("reverb_enabled")
        val REVERB_PRESET = stringPreferencesKey("reverb_preset")
        val REVERB_MIX = floatPreferencesKey("reverb_mix")
        val REVERB_SIZE = floatPreferencesKey("reverb_room_size")
        val REVERB_TONE = floatPreferencesKey("reverb_tone")
        val REVERB_PREDELAY = floatPreferencesKey("reverb_predelay_ms")
        val REVERB_WIDTH = floatPreferencesKey("reverb_stereo_width")
        val REVERB_LOWCUT = floatPreferencesKey("reverb_low_cut_hz")
        val REVERB_DIFFUSION = floatPreferencesKey("reverb_diffusion")
        val REVERB_MOD = floatPreferencesKey("reverb_modulation")

        val LOSSLESS_ENABLED = booleanPreferencesKey("lossless_enabled")
        val LOSSLESS_CLARITY = floatPreferencesKey("lossless_clarity")
        val LOSSLESS_AIR = floatPreferencesKey("lossless_air")
        val LOSSLESS_BASS = floatPreferencesKey("lossless_bass")
        val LOSSLESS_WIDTH = floatPreferencesKey("lossless_width")
    }

    val stateFlow: Flow<StoredAppState> = context.hexaDataStore.data.map { prefs ->
        val patternName = prefs[Keys.BINAURAL_PATTERN] ?: MotionPattern.ORBIT_360.name
        val pattern = runCatching { MotionPattern.valueOf(patternName) }
            .getOrDefault(MotionPattern.ORBIT_360)

        val reverbPresetName = prefs[Keys.REVERB_PRESET] ?: ReverbPreset.HALL.name
        val reverbPreset = runCatching { ReverbPreset.valueOf(reverbPresetName) }
            .getOrDefault(ReverbPreset.HALL)

        StoredAppState(
            customWallpaperPath = prefs[Keys.CUSTOM_WALLPAPER_PATH] ?: "",
            wallpaperDim = prefs[Keys.WALLPAPER_DIM] ?: 0.48f,
            binauralParams = Binaural16DParams(
                enabled = prefs[Keys.BINAURAL_ENABLED] ?: true,
                pattern = pattern,
                speedHz = prefs[Keys.BINAURAL_SPEED] ?: 0.12f,
                depth = prefs[Keys.BINAURAL_DEPTH] ?: 0.96f,
                headShadow = prefs[Keys.BINAURAL_HEAD_SHADOW] ?: 0.90f,
                externalization = prefs[Keys.BINAURAL_EXT] ?: 0.42f,
                elevationRange = prefs[Keys.BINAURAL_ELEV] ?: 0.65f,
                bassWarmth = prefs[Keys.BINAURAL_BASS] ?: 0.48f,
                stereoWidth = prefs[Keys.BINAURAL_WIDTH] ?: 0.86f,
                outputGain = prefs[Keys.BINAURAL_GAIN] ?: 1.06f,
            ),
            reverbParams = ReverbParams(
                enabled = prefs[Keys.REVERB_ENABLED] ?: false,
                preset = reverbPreset,
                mix = prefs[Keys.REVERB_MIX] ?: 0.34f,
                roomSize = prefs[Keys.REVERB_SIZE] ?: 0.72f,
                tone = prefs[Keys.REVERB_TONE] ?: 0.56f,
                preDelayMs = prefs[Keys.REVERB_PREDELAY] ?: 24f,
                stereoWidth = prefs[Keys.REVERB_WIDTH] ?: 0.92f,
                lowCutHz = prefs[Keys.REVERB_LOWCUT] ?: 160f,
                diffusion = prefs[Keys.REVERB_DIFFUSION] ?: 0.82f,
                modulation = prefs[Keys.REVERB_MOD] ?: 0.30f,
            ),
            losslessParams = LosslessParams(
                enabled = prefs[Keys.LOSSLESS_ENABLED] ?: false,
                clarity = prefs[Keys.LOSSLESS_CLARITY] ?: 0.60f,
                airSparkle = prefs[Keys.LOSSLESS_AIR] ?: 0.55f,
                bassTightness = prefs[Keys.LOSSLESS_BASS] ?: 0.50f,
                wideDetail = prefs[Keys.LOSSLESS_WIDTH] ?: 0.45f,
            ),
        )
    }

    suspend fun getSnapshot(): StoredAppState = stateFlow.first()

    suspend fun setCustomWallpaperPath(path: String) {
        context.hexaDataStore.edit { it[Keys.CUSTOM_WALLPAPER_PATH] = path }
    }

    suspend fun setWallpaperDim(dim: Float) {
        context.hexaDataStore.edit { it[Keys.WALLPAPER_DIM] = dim.coerceIn(0.15f, 0.85f) }
    }

    suspend fun saveBinauralParams(params: Binaural16DParams) {
        context.hexaDataStore.edit { prefs ->
            prefs[Keys.BINAURAL_ENABLED] = params.enabled
            prefs[Keys.BINAURAL_PATTERN] = params.pattern.name
            prefs[Keys.BINAURAL_SPEED] = params.speedHz
            prefs[Keys.BINAURAL_DEPTH] = params.depth
            prefs[Keys.BINAURAL_HEAD_SHADOW] = params.headShadow
            prefs[Keys.BINAURAL_EXT] = params.externalization
            prefs[Keys.BINAURAL_ELEV] = params.elevationRange
            prefs[Keys.BINAURAL_BASS] = params.bassWarmth
            prefs[Keys.BINAURAL_WIDTH] = params.stereoWidth
            prefs[Keys.BINAURAL_GAIN] = params.outputGain
        }
    }

    suspend fun saveReverbParams(params: ReverbParams) {
        context.hexaDataStore.edit { prefs ->
            prefs[Keys.REVERB_ENABLED] = params.enabled
            prefs[Keys.REVERB_PRESET] = params.preset.name
            prefs[Keys.REVERB_MIX] = params.mix
            prefs[Keys.REVERB_SIZE] = params.roomSize
            prefs[Keys.REVERB_TONE] = params.tone
            prefs[Keys.REVERB_PREDELAY] = params.preDelayMs
            prefs[Keys.REVERB_WIDTH] = params.stereoWidth
            prefs[Keys.REVERB_LOWCUT] = params.lowCutHz
            prefs[Keys.REVERB_DIFFUSION] = params.diffusion
            prefs[Keys.REVERB_MOD] = params.modulation
        }
    }

    suspend fun saveLosslessParams(params: LosslessParams) {
        context.hexaDataStore.edit { prefs ->
            prefs[Keys.LOSSLESS_ENABLED] = params.enabled
            prefs[Keys.LOSSLESS_CLARITY] = params.clarity
            prefs[Keys.LOSSLESS_AIR] = params.airSparkle
            prefs[Keys.LOSSLESS_BASS] = params.bassTightness
            prefs[Keys.LOSSLESS_WIDTH] = params.wideDetail
        }
    }
}
