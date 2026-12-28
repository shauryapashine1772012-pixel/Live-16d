package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DiscoveredAudioSession(
    val sessionId: Int,
    val packageName: String,
    val isActive: Boolean,
)

data class SessionScanResult(
    val sessions: List<DiscoveredAudioSession>,
    val statusText: String,
)

/**
 * Discovers active third-party app audio session IDs (YouTube, Spotify, Instagram,
 * Chrome, games, etc.) using `dumpsys audio` when android.permission.DUMP is granted
 * via ADB — allowing system-wide attachment even for apps that never broadcast
 * ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.
 */
object AdbSessionScanner {

    private val sessionRegex = Regex("""session(?:\s*id|Id)?[:=\s]+(\d+)""", RegexOption.IGNORE_CASE)
    private val pkgRegex = Regex("""(?:pkg|package)[:=\s]+([a-zA-Z0-9._]+)""", RegexOption.IGNORE_CASE)
    private val startedRegex = Regex("""state[:=\s]+started""", RegexOption.IGNORE_CASE)
    private val flingerTrackRegex = Regex("""\b(\d+)\s+(\d+)\s+(\d+)\s+(?:yes|no|active|idle)""", RegexOption.IGNORE_CASE)

    suspend fun scanActiveSessions(context: Context): SessionScanResult = withContext(Dispatchers.IO) {
        val ownPkg = context.packageName
        val hasDump = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.DUMP,
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasDump) {
            return@withContext SessionScanResult(
                sessions = emptyList(),
                statusText = "Grant DUMP via ADB to scan YouTube/Spotify/all apps",
            )
        }

        val discovered = LinkedHashMap<Int, DiscoveredAudioSession>()

        // Primary: dumpsys audio (gives AudioPlaybackConfiguration with session IDs + packages)
        val dumpsysOut = runShellCommand("dumpsys", "audio")
        if (dumpsysOut.isNotBlank()) {
            val lines = dumpsysOut.lines()
            var currentPkg = "Playing App"
            var currentStarted = false

            for (line in lines) {
                pkgRegex.find(line)?.groupValues?.getOrNull(1)?.let { pkg ->
                    if (pkg.contains(".") && pkg != ownPkg) {
                        currentPkg = pkg
                    }
                }
                if (startedRegex.containsMatchIn(line)) {
                    currentStarted = true
                }
                val sessionMatch = sessionRegex.find(line)
                if (sessionMatch != null) {
                    val sid = sessionMatch.groupValues[1].toIntOrNull() ?: -1
                    val lineStarted = startedRegex.containsMatchIn(line) || currentStarted
                    val linePkg = pkgRegex.find(line)?.groupValues?.getOrNull(1)
                        ?.takeIf { it.contains(".") }
                        ?: currentPkg
                    if (sid > 0 && linePkg != ownPkg && !linePkg.contains("android.server")) {
                        discovered[sid] = DiscoveredAudioSession(
                            sessionId = sid,
                            packageName = friendlyPkgName(linePkg),
                            isActive = lineStarted,
                        )
                    }
                    if (line.contains("state:", ignoreCase = true)) {
                        currentStarted = false
                    }
                }
            }
        }

        // Fallback: dumpsys media.audio_flinger (Android 11 prints: Type Id Active Client Session Port ...)
        if (discovered.isEmpty()) {
            val flingerOut = runShellCommand("dumpsys", "media.audio_flinger")
            if (flingerOut.isNotBlank()) {
                val android11TrackRegex = Regex(
                    """^\s*[A-Z0-9]*\s+\d+\s+(yes|no)\s+\d+\s+(\d+)\s+\d+""",
                    RegexOption.IGNORE_CASE,
                )
                for (line in flingerOut.lines()) {
                    val m11 = android11TrackRegex.find(line)
                    if (m11 != null) {
                        val isActive = m11.groupValues[1].equals("yes", ignoreCase = true)
                        val sid = m11.groupValues[2].toIntOrNull() ?: -1
                        if (sid > 1) {
                            discovered[sid] = DiscoveredAudioSession(
                                sessionId = sid,
                                packageName = "Playing App Track",
                                isActive = isActive,
                            )
                        }
                    } else if (line.contains("session", ignoreCase = true)) {
                        val sid = sessionRegex.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: -1
                        if (sid > 1) {
                            discovered.putIfAbsent(
                                sid,
                                DiscoveredAudioSession(
                                    sessionId = sid,
                                    packageName = "AudioFlinger Track",
                                    isActive = line.contains("active", ignoreCase = true) || line.contains("yes", ignoreCase = true),
                                ),
                            )
                        }
                    } else if (flingerTrackRegex.containsMatchIn(line)) {
                        val match = flingerTrackRegex.find(line)
                        val sid = match?.groupValues?.getOrNull(3)?.toIntOrNull() ?: -1
                        if (sid > 1) {
                            discovered.putIfAbsent(
                                sid,
                                DiscoveredAudioSession(
                                    sessionId = sid,
                                    packageName = "Media Track",
                                    isActive = true,
                                ),
                            )
                        }
                    }
                }
            }
        }

        val audioManager = context.getSystemService(AudioManager::class.java)
        val musicActive = audioManager?.isMusicActive == true
        val activeConfigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { audioManager?.activePlaybackConfigurations?.size ?: 0 }.getOrDefault(0)
        } else {
            0
        }

        val list = discovered.values.toList()
        val status = when {
            list.isNotEmpty() -> "ADB DUMP active: found ${list.size} app session(s)"
            musicActive || activeConfigs > 0 -> "Audio playing (configs: $activeConfigs) — attached to Global Mix #0"
            else -> "ADB DUMP ready — play music in any app to attach"
        }

        SessionScanResult(sessions = list, statusText = status)
    }

    private fun runShellCommand(vararg cmd: String): String {
        return runCatching {
            val process = ProcessBuilder(*cmd)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            output
        }.getOrDefault("")
    }

    private fun friendlyPkgName(pkg: String): String {
        val lower = pkg.lowercase()
        return when {
            "youtube" in lower -> "YouTube"
            "spotify" in lower -> "Spotify"
            "instagram" in lower -> "Instagram"
            "music" in lower -> "Music Player"
            "chrome" in lower -> "Chrome"
            "vlc" in lower -> "VLC"
            "jiosaavn" in lower -> "JioSaavn"
            "gaana" in lower -> "Gaana"
            "wynk" in lower -> "Wynk"
            "netflix" in lower -> "Netflix"
            "telegram" in lower -> "Telegram"
            "whatsapp" in lower -> "WhatsApp"
            else -> pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }
}
