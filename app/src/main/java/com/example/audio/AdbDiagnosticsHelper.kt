package com.example.audio

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import androidx.core.content.ContextCompat

data class AdbPermissionItem(
    val id: String,
    val title: String,
    val detail: String,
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
    val items: List<AdbPermissionItem> = emptyList(),
    val combinedAdbScript: String = ""
) {
    val grantedCount: Int get() = items.count { it.granted }
    val totalCount: Int get() = items.size
    val allRequiredGranted: Boolean get() = items.filter { it.requiredForLiveApps }.all { it.granted }
}

/**
 * ADB & AppOps diagnostics scoped strictly to Android 11 and below (API <= 30).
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
                adbSupported = false,
                items = emptyList(),
                combinedAdbScript = ""
            )
        }

        val recordGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val projectMediaGranted = checkAppOp(context, "android:project_media")

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryUnrestricted = pm?.isIgnoringBatteryOptimizations(pkg) ?: false

        val writeSecureGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED

        val items = listOf(
            AdbPermissionItem(
                id = "capture_api",
                title = "AudioPlaybackCapture API",
                detail = if (captureSupported) "Android ${Build.VERSION.RELEASE} (API $api) supports Live Apps" else "Requires Android 10–11 (API 29–30)",
                granted = captureSupported,
                requiredForLiveApps = true,
                adbCommand = null
            ),
            AdbPermissionItem(
                id = "record_audio",
                title = "RECORD_AUDIO Permission",
                detail = if (recordGranted) "Granted — live audio capture allowed" else "Denied — needed to capture app playback",
                granted = recordGranted,
                requiredForLiveApps = true,
                adbCommand = "adb shell pm grant $pkg android.permission.RECORD_AUDIO"
            ),
            AdbPermissionItem(
                id = "project_media",
                title = "PROJECT_MEDIA (AppOps)",
                detail = if (projectMediaGranted) "Allowed — MediaProjection permitted" else "Prompt/Restricted — allow via ADB for smooth capture",
                granted = projectMediaGranted,
                requiredForLiveApps = false,
                adbCommand = "adb shell cmd appops set $pkg PROJECT_MEDIA allow"
            ),
            AdbPermissionItem(
                id = "battery",
                title = "Unrestricted Battery",
                detail = if (batteryUnrestricted) "Whitelisted — won't stop in background" else "Optimized — whitelist to prevent background kills",
                granted = batteryUnrestricted,
                requiredForLiveApps = false,
                adbCommand = "adb shell dumpsys deviceidle whitelist +$pkg"
            ),
            AdbPermissionItem(
                id = "secure_settings",
                title = "WRITE_SECURE_SETTINGS (Optional)",
                detail = if (writeSecureGranted) "Granted via ADB" else "Optional advanced flag for Android 11 & below",
                granted = writeSecureGranted,
                requiredForLiveApps = false,
                adbCommand = "adb shell pm grant $pkg android.permission.WRITE_SECURE_SETTINGS"
            )
        )

        val script = buildString {
            appendLine("adb shell pm grant $pkg android.permission.RECORD_AUDIO")
            appendLine("adb shell cmd appops set $pkg PROJECT_MEDIA allow")
            appendLine("adb shell dumpsys deviceidle whitelist +$pkg")
            append("adb shell cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow")
        }

        return AdbDiagnosticsReport(
            packageName = pkg,
            androidVersion = Build.VERSION.RELEASE ?: "?",
            apiLevel = api,
            captureSupported = captureSupported,
            adbSupported = true,
            items = items,
            combinedAdbScript = script
        )
    }

    private fun checkAppOp(context: Context, op: String): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(op, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(op, Process.myUid(), context.packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }
}
