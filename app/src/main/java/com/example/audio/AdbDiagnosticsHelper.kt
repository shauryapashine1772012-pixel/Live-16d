package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat

object AdbDiagnosticsHelper {

    fun collect(
        context: Context,
        engineSnapshot: EngineRuntimeSnapshot,
    ): SystemDiagnostics {
        val pkg = context.packageName
        val modifyAudio = hasPermission(context, Manifest.permission.MODIFY_AUDIO_SETTINGS)
        val postNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
        val dumpGranted = hasPermission(context, Manifest.permission.DUMP)
        val secureSettingsGranted = hasPermission(context, Manifest.permission.WRITE_SECURE_SETTINGS)
        val recordAudioGranted = hasPermission(context, Manifest.permission.RECORD_AUDIO)
        val pm = context.getSystemService(PowerManager::class.java)
        val ignoringBattery = pm?.isIgnoringBatteryOptimizations(pkg) ?: false

        val queriedEffects = runCatching {
            AudioEffect.queryEffects()?.map { descriptor ->
                HardwareEffectInfo(
                    name = descriptor.name.ifBlank { "System DSP" },
                    type = friendlyEffectType(descriptor.type.toString()),
                    implementor = descriptor.implementor.ifBlank { "Android AudioFlinger" },
                )
            } ?: emptyList()
        }.getOrDefault(emptyList())

        val permissions = listOf(
            PermissionStatusItem(
                id = "modify_audio",
                title = "Modify Audio Settings",
                permissionName = Manifest.permission.MODIFY_AUDIO_SETTINGS,
                description = "Required to attach reverb, virtualizer, and bass effects to audio output.",
                isGranted = modifyAudio,
            ),
            PermissionStatusItem(
                id = "record_audio",
                title = "True IRS Audio Capture",
                permissionName = Manifest.permission.RECORD_AUDIO,
                description = "Required by Android 10+ for real-time internal playback capture (True IRS).",
                isGranted = recordAudioGranted,
            ),
            PermissionStatusItem(
                id = "notifications",
                title = "Persistent Notification",
                permissionName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Manifest.permission.POST_NOTIFICATIONS
                } else {
                    "POST_NOTIFICATIONS (auto)"
                },
                description = "Keeps the foreground 16D engine control alive across other apps.",
                isGranted = postNotif,
            ),
            PermissionStatusItem(
                id = "battery",
                title = "Unrestricted Background",
                permissionName = "Ignoring Battery Doze",
                description = "Prevents Android from pausing the spatializer when the screen sleeps.",
                isGranted = ignoringBattery,
                adbCommand = "adb shell dumpsys deviceidle whitelist +$pkg",
                isAdbPermission = true,
            ),
            PermissionStatusItem(
                id = "dump",
                title = "Audio Session Dump",
                permissionName = "android.permission.DUMP",
                description = "ADB-grantable diagnostic access for inspecting active audio routing.",
                isGranted = dumpGranted,
                adbCommand = "adb shell pm grant $pkg android.permission.DUMP",
                isAdbPermission = true,
            ),
            PermissionStatusItem(
                id = "secure_settings",
                title = "Secure System Settings",
                permissionName = "android.permission.WRITE_SECURE_SETTINGS",
                description = "Optional ADB grant used by power-user audio tools for system policy checks.",
                isGranted = secureSettingsGranted,
                adbCommand = "adb shell pm grant $pkg android.permission.WRITE_SECURE_SETTINGS",
                isAdbPermission = true,
            ),
        )

        val adbCommands = listOf(
            AdbCommandItem(
                id = "cmd_dump",
                title = "Grant DUMP Permission",
                description = "Enables enhanced system audio session & policy diagnostics.",
                command = "adb shell pm grant $pkg android.permission.DUMP",
                verifiedGranted = dumpGranted,
            ),
            AdbCommandItem(
                id = "cmd_secure",
                title = "Grant WRITE_SECURE_SETTINGS",
                description = "Allows extended power-user audio configuration checks.",
                command = "adb shell pm grant $pkg android.permission.WRITE_SECURE_SETTINGS",
                verifiedGranted = secureSettingsGranted,
            ),
            AdbCommandItem(
                id = "cmd_doze",
                title = "Whitelist From Doze",
                description = "Keeps the 16D foreground service active continuously.",
                command = "adb shell dumpsys deviceidle whitelist +$pkg",
                verifiedGranted = ignoringBattery,
            ),
            AdbCommandItem(
                id = "cmd_bg",
                title = "Allow Background Execution",
                description = "Permits uninterrupted processing while switching apps.",
                command = "adb shell cmd appops set $pkg RUN_IN_BACKGROUND allow",
                verifiedGranted = null,
            ),
        )

        return SystemDiagnostics(
            packageName = pkg,
            modifyAudioGranted = modifyAudio,
            postNotificationsGranted = postNotif,
            dumpPermissionGranted = dumpGranted,
            writeSecureSettingsGranted = secureSettingsGranted,
            ignoringBatteryOptimizations = ignoringBattery,
            foregroundServiceRunning = engineSnapshot.serviceRunning,
            dynamicsAvailable = engineSnapshot.dynamicsAvailable,
            equalizerAvailable = engineSnapshot.equalizerAvailable,
            envReverbAvailable = engineSnapshot.envReverbAvailable,
            virtualizerAvailable = engineSnapshot.virtualizerAvailable,
            bassBoostAvailable = engineSnapshot.bassBoostAvailable,
            presetReverbAvailable = engineSnapshot.presetReverbAvailable,
            sessionZeroAttached = engineSnapshot.sessionZeroAttached,
            adbScanStatus = engineSnapshot.adbScanStatus,
            diagnosticLog = engineSnapshot.diagnosticLog,
            engineStatusNote = engineSnapshot.statusNote,
            permissions = permissions,
            adbCommands = adbCommands,
            hardwareEffects = queriedEffects.take(16),
            activeSessions = engineSnapshot.activeSessions,
        )
    }

    private fun hasPermission(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun friendlyEffectType(uuid: String): String = when (uuid.lowercase()) {
        AudioEffect.EFFECT_TYPE_ENV_REVERB.toString().lowercase() -> "Environmental Reverb"
        AudioEffect.EFFECT_TYPE_PRESET_REVERB.toString().lowercase() -> "Preset Reverb"
        AudioEffect.EFFECT_TYPE_VIRTUALIZER.toString().lowercase() -> "Virtualizer"
        AudioEffect.EFFECT_TYPE_BASS_BOOST.toString().lowercase() -> "Bass Boost"
        AudioEffect.EFFECT_TYPE_EQUALIZER.toString().lowercase() -> "Equalizer"
        AudioEffect.EFFECT_TYPE_LOUDNESS_ENHANCER.toString().lowercase() -> "Loudness Enhancer"
        AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING.toString().lowercase() -> "Dynamics Processing"
        else -> "DSP Effect"
    }
}
