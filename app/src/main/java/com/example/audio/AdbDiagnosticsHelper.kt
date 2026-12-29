package com.example.audio

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat

data class AdbPermissionItem(
    val id: String,
    val title: String,
    val detail: String,
    val statusBadge: String,
    val granted: Boolean,
    val requiredForLiveApps: Boolean,
    val adbCommand: String?
)

data class AdbDiagnosticsReport(
    val packageName: String = "",
    val androidVersion: String = "",
    val apiLevel: Int = 0,
    val captureSupported: Boolean = false,
    val adbSupported: Boolean = false,
    val usbAdbEnabled: Boolean = false,
    val wifiAdbEnabled: Boolean = false,
    val recordAudioGranted: Boolean = false,
    val items: List<AdbPermissionItem> = emptyList(),
    val combinedAdbScript: String = "",
    val diagnosticLog: String = ""
) {
    val grantedCount: Int get() = items.count { it.granted }
    val totalCount: Int get() = items.size
    val allRequiredGranted: Boolean get() = items.filter { it.requiredForLiveApps }.all { it.granted }
}

/**
 * Real ADB, AppOps & audio capture diagnostics strictly scoped to Android 11 and below (API <= 30).
 * Hidden automatically on Android 12+ (API 31+).
 */
object AdbDiagnosticsHelper {

    fun inspect(context: Context): AdbDiagnosticsReport {
        val pkg = context.packageName
        val api = Build.VERSION.SDK_INT
        val captureSupported = api >= Build.VERSION_CODES.Q
        val adbSupported = api <= Build.VERSION_CODES.R

        if (!adbSupported) {
            return AdbDiagnosticsReport(
                packageName = pkg,
                androidVersion = Build.VERSION.RELEASE ?: "?",
                apiLevel = api,
                captureSupported = captureSupported,
                adbSupported = false
            )
        }

        val cr = context.contentResolver
        val usbAdb = try {
            Settings.Global.getInt(cr, Settings.Global.ADB_ENABLED, 0) == 1
        } catch (_: Exception) {
            false
        }
        val wifiAdb = if (api == Build.VERSION_CODES.R) {
            try {
                Settings.Global.getInt(cr, "adb_wifi_enabled", 0) == 1
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }

        val recordGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val projectMediaMode = readAppOpMode(context, "android:project_media")
        val projectMediaAllowed = projectMediaMode == AppOpsManager.MODE_ALLOWED
        val projectMediaDetail = when (projectMediaMode) {
            AppOpsManager.MODE_ALLOWED -> "Allowed — MediaProjection skips extra blocks"
            AppOpsManager.MODE_DEFAULT -> "Ask each time — run ADB command to permanently allow"
            AppOpsManager.MODE_IGNORED, AppOpsManager.MODE_ERRORED -> "Blocked by ROM — run ADB command below to fix"
            else -> "Unknown ($projectMediaMode) — run ADB command to allow"
        }
        val projectMediaBadge = when (projectMediaMode) {
            AppOpsManager.MODE_ALLOWED -> "ON"
            AppOpsManager.MODE_DEFAULT -> "ASK"
            else -> "OFF"
        }

        val bgMode = readAppOpMode(context, "android:run_any_in_background")
        val bgAllowed = bgMode == AppOpsManager.MODE_ALLOWED || bgMode == AppOpsManager.MODE_DEFAULT
        val bgDetail = when (bgMode) {
            AppOpsManager.MODE_ALLOWED -> "Allowed — engine stays alive in background"
            AppOpsManager.MODE_DEFAULT -> "Default — allow via ADB on MIUI/ColorOS/OneUI"
            else -> "Restricted — may stop capture when screen turns off"
        }

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryUnrestricted = pm?.isIgnoringBatteryOptimizations(pkg) ?: false

        val minBuf48 = AudioRecord.getMinBufferSize(
            48_000,
            AudioFormat.CHANNEL_IN_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val minBuf44 = AudioRecord.getMinBufferSize(
            44_100,
            AudioFormat.CHANNEL_IN_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        val items = listOf(
            AdbPermissionItem(
                id = "adb_debug",
                title = if (api == Build.VERSION_CODES.R) "ADB Debugging (USB / Wi-Fi)" else "USB Debugging (ADB)",
                detail = when {
                    usbAdb && wifiAdb -> "USB & Wireless ADB are both ON"
                    usbAdb -> "USB Debugging ON — ready for PC / Termux ADB"
                    wifiAdb -> "Wireless Debugging ON — ready for LADB / Shizuku"
                    else -> "Off — tap Dev Options below to enable Debugging"
                },
                statusBadge = if (usbAdb || wifiAdb) "ON" else "OFF",
                granted = usbAdb || wifiAdb,
                requiredForLiveApps = false,
                adbCommand = null
            ),
            AdbPermissionItem(
                id = "capture_api",
                title = "AudioPlaybackCapture API",
                detail = if (captureSupported) {
                    "Android ${Build.VERSION.RELEASE} (API $api) supports Live Apps capture"
                } else {
                    "Requires Android 10 or 11 (API 29–30)"
                },
                statusBadge = if (captureSupported) "ON" else "N/A",
                granted = captureSupported,
                requiredForLiveApps = true,
                adbCommand = null
            ),
            AdbPermissionItem(
                id = "record_audio",
                title = "RECORD_AUDIO Permission",
                detail = if (recordGranted) {
                    "Granted — Live Apps capture allowed"
                } else {
                    "Missing — tap Grant below or run ADB command"
                },
                statusBadge = if (recordGranted) "ON" else "REQ",
                granted = recordGranted,
                requiredForLiveApps = true,
                adbCommand = "adb shell pm grant $pkg android.permission.RECORD_AUDIO"
            ),
            AdbPermissionItem(
                id = "project_media",
                title = "PROJECT_MEDIA (AppOps)",
                detail = projectMediaDetail,
                statusBadge = projectMediaBadge,
                granted = projectMediaAllowed,
                requiredForLiveApps = false,
                adbCommand = "adb shell appops set $pkg PROJECT_MEDIA allow"
            ),
            AdbPermissionItem(
                id = "bg_run",
                title = "RUN_ANY_IN_BACKGROUND",
                detail = bgDetail,
                statusBadge = if (bgAllowed) "ON" else "OPT",
                granted = bgAllowed,
                requiredForLiveApps = false,
                adbCommand = "adb shell appops set $pkg RUN_ANY_IN_BACKGROUND allow"
            ),
            AdbPermissionItem(
                id = "battery",
                title = "Unrestricted Battery",
                detail = if (batteryUnrestricted) {
                    "Whitelisted — won't kill 16D in background"
                } else {
                    "Optimized — tap Battery below or run ADB command"
                },
                statusBadge = if (batteryUnrestricted) "ON" else "OPT",
                granted = batteryUnrestricted,
                requiredForLiveApps = false,
                adbCommand = "adb shell dumpsys deviceidle whitelist +$pkg"
            )
        )

        val script = buildString {
            appendLine("adb shell pm grant $pkg android.permission.RECORD_AUDIO")
            appendLine("adb shell appops set $pkg PROJECT_MEDIA allow")
            appendLine("adb shell appops set $pkg RUN_ANY_IN_BACKGROUND allow")
            append("adb shell dumpsys deviceidle whitelist +$pkg")
        }

        val log = buildString {
            appendLine("device  : ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / API $api)")
            appendLine("pkg     : $pkg")
            appendLine("adb     : usb=${if (usbAdb) "ON" else "OFF"}  wifi=${if (wifiAdb) "ON" else "OFF"}")
            appendLine("audio   : RECORD_AUDIO=${if (recordGranted) "GRANTED" else "DENIED"}  48k=${if (minBuf48 > 0) "${minBuf48}B" else "ERR"}  44.1k=${if (minBuf44 > 0) "${minBuf44}B" else "ERR"}")
            append("appops  : PROJECT_MEDIA=${opLabel(projectMediaMode)}  BG=${opLabel(bgMode)}  BAT=${if (batteryUnrestricted) "UNRESTRICTED" else "OPTIMIZED"}")
        }

        return AdbDiagnosticsReport(
            packageName = pkg,
            androidVersion = Build.VERSION.RELEASE ?: "?",
            apiLevel = api,
            captureSupported = captureSupported,
            adbSupported = true,
            usbAdbEnabled = usbAdb,
            wifiAdbEnabled = wifiAdb,
            recordAudioGranted = recordGranted,
            items = items,
            combinedAdbScript = script,
            diagnosticLog = log
        )
    }

    private fun readAppOpMode(context: Context, op: String): Int {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return -1
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(op, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(op, Process.myUid(), context.packageName)
            }
        } catch (_: Exception) {
            -1
        }
    }

    private fun opLabel(mode: Int): String = when (mode) {
        AppOpsManager.MODE_ALLOWED -> "ALLOWED"
        AppOpsManager.MODE_IGNORED -> "IGNORED"
        AppOpsManager.MODE_ERRORED -> "ERRORED"
        AppOpsManager.MODE_DEFAULT -> "DEFAULT"
        else -> "UNKNOWN($mode)"
    }
}
