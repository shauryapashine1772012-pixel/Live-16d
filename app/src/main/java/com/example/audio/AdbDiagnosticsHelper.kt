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
    val items: List<AdbPermissionItem> = emptyList(),
    val combinedAdbScript: String = ""
) {
    val grantedCount: Int get() = items.count { it.granted }
    val totalCount: Int get() = items.size
    val allRequiredGranted: Boolean get() = items.filter { it.requiredForLiveApps }.all { it.granted }
}

/**
 * Inspects real Android permission, AppOps, battery exemption, and AudioPlaybackCapture
 * states so users can diagnose Live Apps issues and copy exact package-scoped ADB commands.
 */
object AdbDiagnosticsHelper {

    fun inspect(context: Context): AdbDiagnosticsReport {
        val pkg = context.packageName
        val api = Build.VERSION.SDK_INT
        val captureSupported = api >= Build.VERSION_CODES.Q

        val recordGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val notifGranted = if (api >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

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
                detail = if (captureSupported) "Android ${Build.VERSION.RELEASE} (API $api) supports Live Apps" else "Requires Android 10+ (API 29+)",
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
                detail = if (projectMediaGranted) "Allowed — MediaProjection auto-permitted" else "Prompt/Restricted — allow via ADB to skip popups",
                granted = projectMediaGranted,
                requiredForLiveApps = false,
                adbCommand = "adb shell cmd appops set $pkg PROJECT_MEDIA allow"
            ),
            AdbPermissionItem(
                id = "notifications",
                title = "POST_NOTIFICATIONS",
                detail = if (notifGranted) "Granted — background controls visible" else "Denied — needed for notification Pause/Stop",
                granted = notifGranted,
                requiredForLiveApps = false,
                adbCommand = "adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS"
            ),
            AdbPermissionItem(
                id = "battery",
                title = "Unrestricted Battery",
                detail = if (batteryUnrestricted) "Whitelisted — won't stop in background" else "Optimized — whitelist to stop background lag/kills",
                granted = batteryUnrestricted,
                requiredForLiveApps = false,
                adbCommand = "adb shell dumpsys deviceidle whitelist +$pkg"
            ),
            AdbPermissionItem(
                id = "secure_settings",
                title = "WRITE_SECURE_SETTINGS (Optional)",
                detail = if (writeSecureGranted) "Granted via ADB" else "Optional advanced ADB flag",
                granted = writeSecureGranted,
                requiredForLiveApps = false,
                adbCommand = "adb shell pm grant $pkg android.permission.WRITE_SECURE_SETTINGS"
            )
        )

        val script = buildString {
            appendLine("adb shell pm grant $pkg android.permission.RECORD_AUDIO")
            appendLine("adb shell cmd appops set $pkg PROJECT_MEDIA allow")
            appendLine("adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS")
            appendLine("adb shell dumpsys deviceidle whitelist +$pkg")
            append("adb shell cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow")
        }

        return AdbDiagnosticsReport(
            packageName = pkg,
            androidVersion = Build.VERSION.RELEASE ?: "?",
            apiLevel = api,
            captureSupported = captureSupported,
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
