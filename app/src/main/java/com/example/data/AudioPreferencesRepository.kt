package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.Binaural16DParams
import com.example.audio.LosslessParams
import com.example.audio.MotionPattern
import com.example.audio.ReverbParams
import com.example.audio.ReverbPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.audioPrefsDataStore by preferencesDataStore(name = "live_16d_prefs")

data class StoredAudioSettings(
    val binaural: Binaural16DParams = Binaural16DParams(),
    val reverb: ReverbParams = ReverbParams(),
    val lossless: LosslessParams = LosslessParams(),
    val wallpaperUri: String = "",
    val wallpaperDim: Float = 0.40f
)

class AudioPreferencesRepository(private val context: Context) {

    private object Keys {
        val BINAURAL_ENABLED = booleanPreferencesKey("binaural_enabled")
        val MOTION_PATTERN = stringPreferencesKey("motion_pattern")
        val SPEED_HZ = floatPreferencesKey("speed_hz")
        val DEPTH = floatPreferencesKey("depth")
        val HEAD_SHADOW = floatPreferencesKey("head_shadow")
        val EXTERNALIZATION = floatPreferencesKey("externalization")
        val ELEVATION = floatPreferencesKey("elevation")
        val BASS_WARMTH = floatPreferencesKey("bass_warmth")
        val STEREO_WIDTH = floatPreferencesKey("stereo_width")
        val LIVE_BLEND = floatPreferencesKey("live_blend")

        val REVERB_ENABLED = booleanPreferencesKey("reverb_enabled")
        val REVERB_PRESET = stringPreferencesKey("reverb_preset")
        val REVERB_MIX = floatPreferencesKey("reverb_mix")
        val REVERB_SIZE = floatPreferencesKey("reverb_size")
        val REVERB_TONE = floatPreferencesKey("reverb_tone")
        val REVERB_PREDELAY = floatPreferencesKey("reverb_predelay")
        val REVERB_WIDTH = floatPreferencesKey("reverb_width")
        val REVERB_LOWCUT = floatPreferencesKey("reverb_lowcut")
        val REVERB_DIFFUSION = floatPreferencesKey("reverb_diffusion")
        val REVERB_MODULATION = floatPreferencesKey("reverb_modulation")

        val LOSSLESS_ENABLED = booleanPreferencesKey("lossless_enabled")
        val LOSSLESS_CLARITY = floatPreferencesKey("lossless_clarity")
        val LOSSLESS_AIR = floatPreferencesKey("lossless_air")
        val LOSSLESS_BASS = floatPreferencesKey("lossless_bass")
        val LOSSLESS_WIDTH = floatPreferencesKey("lossless_width")

        val WALLPAPER_URI = stringPreferencesKey("wallpaper_uri")
        val WALLPAPER_DIM = floatPreferencesKey("wallpaper_dim")
        val PREFS_VERSION = intPreferencesKey("prefs_version")
    }

    private val currentPrefsVersion = 2

    val settingsFlow: Flow<StoredAudioSettings> = context.audioPrefsDataStore.data.map { prefs ->
        val storedVersion = prefs[Keys.PREFS_VERSION] ?: 1
        val defB = Binaural16DParams()
        val defR = ReverbParams()
        val defL = LosslessParams()
        if (storedVersion < currentPrefsVersion) {
            return@map StoredAudioSettings(
                binaural = defB,
                reverb = defR,
                lossless = defL,
                wallpaperUri = prefs[Keys.WALLPAPER_URI] ?: "",
                wallpaperDim = prefs[Keys.WALLPAPER_DIM] ?: 0.40f
            )
        }
        val patternName = prefs[Keys.MOTION_PATTERN] ?: defB.pattern.name
        val pattern = MotionPattern.entries.firstOrNull { it.name == patternName } ?: defB.pattern
        val presetName = prefs[Keys.REVERB_PRESET] ?: defR.preset.name
        val preset = ReverbPreset.entries.firstOrNull { it.name == presetName } ?: defR.preset

        StoredAudioSettings(
            binaural = Binaural16DParams(
                enabled = prefs[Keys.BINAURAL_ENABLED] ?: defB.enabled,
                pattern = pattern,
                speedHz = prefs[Keys.SPEED_HZ] ?: defB.speedHz,
                depth = prefs[Keys.DEPTH] ?: defB.depth,
                headShadow = prefs[Keys.HEAD_SHADOW] ?: defB.headShadow,
                externalization = prefs[Keys.EXTERNALIZATION] ?: defB.externalization,
                elevationRange = prefs[Keys.ELEVATION] ?: defB.elevationRange,
                bassWarmth = prefs[Keys.BASS_WARMTH] ?: defB.bassWarmth,
                stereoWidth = prefs[Keys.STEREO_WIDTH] ?: defB.stereoWidth,
                liveBlend = prefs[Keys.LIVE_BLEND] ?: defB.liveBlend
            ),
            reverb = ReverbParams(
                enabled = prefs[Keys.REVERB_ENABLED] ?: defR.enabled,
                preset = preset,
                mix = prefs[Keys.REVERB_MIX] ?: defR.mix,
                roomSize = prefs[Keys.REVERB_SIZE] ?: defR.roomSize,
                tone = prefs[Keys.REVERB_TONE] ?: defR.tone,
                preDelayMs = prefs[Keys.REVERB_PREDELAY] ?: defR.preDelayMs,
                stereoWidth = prefs[Keys.REVERB_WIDTH] ?: defR.stereoWidth,
                lowCutHz = prefs[Keys.REVERB_LOWCUT] ?: defR.lowCutHz,
                diffusion = prefs[Keys.REVERB_DIFFUSION] ?: defR.diffusion,
                modulation = prefs[Keys.REVERB_MODULATION] ?: defR.modulation
            ),
            lossless = LosslessParams(
                enabled = prefs[Keys.LOSSLESS_ENABLED] ?: defL.enabled,
                clarity = prefs[Keys.LOSSLESS_CLARITY] ?: defL.clarity,
                airSparkle = prefs[Keys.LOSSLESS_AIR] ?: defL.airSparkle,
                bassTightness = prefs[Keys.LOSSLESS_BASS] ?: defL.bassTightness,
                wideDetail = prefs[Keys.LOSSLESS_WIDTH] ?: defL.wideDetail
            ),
            wallpaperUri = prefs[Keys.WALLPAPER_URI] ?: "",
            wallpaperDim = prefs[Keys.WALLPAPER_DIM] ?: 0.40f
        )
    }

    suspend fun saveBinaural(b: Binaural16DParams) {
        context.audioPrefsDataStore.edit { p ->
            p[Keys.BINAURAL_ENABLED] = b.enabled
            p[Keys.MOTION_PATTERN] = b.pattern.name
            p[Keys.SPEED_HZ] = b.speedHz
            p[Keys.DEPTH] = b.depth
            p[Keys.HEAD_SHADOW] = b.headShadow
            p[Keys.EXTERNALIZATION] = b.externalization
            p[Keys.ELEVATION] = b.elevationRange
            p[Keys.BASS_WARMTH] = b.bassWarmth
            p[Keys.STEREO_WIDTH] = b.stereoWidth
            p[Keys.LIVE_BLEND] = b.liveBlend
            p[Keys.PREFS_VERSION] = currentPrefsVersion
        }
    }

    suspend fun saveReverb(r: ReverbParams) {
        context.audioPrefsDataStore.edit { p ->
            p[Keys.REVERB_ENABLED] = r.enabled
            p[Keys.REVERB_PRESET] = r.preset.name
            p[Keys.REVERB_MIX] = r.mix
            p[Keys.REVERB_SIZE] = r.roomSize
            p[Keys.REVERB_TONE] = r.tone
            p[Keys.REVERB_PREDELAY] = r.preDelayMs
            p[Keys.REVERB_WIDTH] = r.stereoWidth
            p[Keys.REVERB_LOWCUT] = r.lowCutHz
            p[Keys.REVERB_DIFFUSION] = r.diffusion
            p[Keys.REVERB_MODULATION] = r.modulation
            p[Keys.PREFS_VERSION] = currentPrefsVersion
        }
    }

    suspend fun saveLossless(l: LosslessParams) {
        context.audioPrefsDataStore.edit { p ->
            p[Keys.LOSSLESS_ENABLED] = l.enabled
            p[Keys.LOSSLESS_CLARITY] = l.clarity
            p[Keys.LOSSLESS_AIR] = l.airSparkle
            p[Keys.LOSSLESS_BASS] = l.bassTightness
            p[Keys.LOSSLESS_WIDTH] = l.wideDetail
            p[Keys.PREFS_VERSION] = currentPrefsVersion
        }
    }

    suspend fun saveWallpaper(uri: String, dim: Float) {
        context.audioPrefsDataStore.edit { p ->
            p[Keys.WALLPAPER_URI] = uri
            p[Keys.WALLPAPER_DIM] = dim
        }
    }
}
