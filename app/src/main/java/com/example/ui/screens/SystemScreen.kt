package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.AdbCommandItem
import com.example.audio.PermissionStatusItem
import com.example.ui.HexaUiState
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StudioSectionCard
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.StudioSliderRow
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.StadiumViolet
import com.example.ui.theme.WarmAmber

@Composable
fun SystemScreen(
    state: HexaUiState,
    onRefreshDiagnostics: () -> Unit,
    onCopyAdbCommand: (label: String, command: String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onToggleAutoStartBoot: (Boolean) -> Unit,
    onToggleKeepAlive: (Boolean) -> Unit,
    onStopService: () -> Unit,
    onPickWallpaper: () -> Unit,
    onResetWallpaper: () -> Unit,
    onWallpaperDimChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val diag = state.diagnostics

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "System & ADB",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Always-on engine & elevated permissions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = onRefreshDiagnostics,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("refresh_diagnostics_button"),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Scan", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Look & Feel — Custom Wallpaper Card
        item {
            val hasCustom = state.customWallpaperPath.isNotBlank() &&
                java.io.File(state.customWallpaperPath).exists()
            val previewModel: Any = if (hasCustom) {
                java.io.File(state.customWallpaperPath)
            } else {
                R.drawable.img_aesthetic_wallpaper_1798421395122
            }
            val fallbackPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_aesthetic_wallpaper_1798421395122)
            } else null

            StudioSectionCard(
                modifier = Modifier.widthIn(max = 640.dp),
                accentBorder = ElectricCyan,
            ) {
                StudioSectionHeader(
                    icon = Icons.Rounded.Wallpaper,
                    title = "Look & Feel",
                    subtitle = if (hasCustom) "Custom gallery wallpaper active" else "Default Velvet Dusk silk wallpaper",
                    accentColor = ElectricCyan,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(width = 62.dp, height = 84.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                    ) {
                        AsyncImage(
                            model = previewModel,
                            contentDescription = "Current wallpaper preview",
                            placeholder = fallbackPainter,
                            error = fallbackPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onPickWallpaper,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("choose_wallpaper_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Wallpaper,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Choose Wallpaper",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (hasCustom) {
                            OutlinedButton(
                                onClick = onResetWallpaper,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("reset_wallpaper_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, StadiumViolet.copy(alpha = 0.55f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = null,
                                    tint = StadiumViolet,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Use Default Silk",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = StadiumViolet,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                StudioSliderRow(
                    label = "Wallpaper Dim",
                    valueText = "${(state.wallpaperDim * 100).toInt()}%",
                    value = state.wallpaperDim,
                    valueRange = 0.15f..0.85f,
                    onValueChange = onWallpaperDimChange,
                    accentColor = ElectricCyan,
                    testTag = "slider_wallpaper_dim",
                )
            }
        }

        // Global Engine Runtime Card
        item {
            StudioSectionCard(
                modifier = Modifier.widthIn(max = 640.dp),
                accentBorder = if (diag.foregroundServiceRunning) EmeraldActive else null,
            ) {
                StudioSectionHeader(
                    icon = Icons.Rounded.Memory,
                    title = "Global Audio Mix Status",
                    subtitle = diag.engineStatusNote,
                    accentColor = if (diag.foregroundServiceRunning) EmeraldActive else ElectricCyan,
                    trailing = {
                        StatusPillBadge(
                            label = if (diag.foregroundServiceRunning) "RUNNING" else "STOPPED",
                            active = diag.foregroundServiceRunning,
                        )
                    },
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CapabilityChip(
                        label = "16D Pan",
                        available = diag.dynamicsAvailable,
                        modifier = Modifier.weight(1f),
                    )
                    CapabilityChip(
                        label = "Equalizer",
                        available = diag.equalizerAvailable,
                        modifier = Modifier.weight(1f),
                    )
                    CapabilityChip(
                        label = "EnvReverb",
                        available = diag.envReverbAvailable,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CapabilityChip(
                        label = "PresetRev",
                        available = diag.presetReverbAvailable,
                        modifier = Modifier.weight(1f),
                    )
                    CapabilityChip(
                        label = "Virtualizer",
                        available = diag.virtualizerAvailable,
                        modifier = Modifier.weight(1f),
                    )
                    CapabilityChip(
                        label = "BassBoost",
                        available = diag.bassBoostAvailable,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = androidx.compose.ui.graphics.Color(0x6614071A),
                    border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.16f)),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "ADB SCAN: ${diag.adbScanStatus}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                        )
                        if (diag.diagnosticLog.isNotBlank()) {
                            Text(
                                text = "DSP: ${diag.diagnosticLog}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (diag.activeSessions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "ATTACHED AUDIO SESSIONS (${diag.activeSessions.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    diag.activeSessions.forEach { session ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${session.packageName} (#${session.sessionId})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = session.attachedEffects.joinToString(", ").ifEmpty { "Pending" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (diag.foregroundServiceRunning) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onStopService,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("stop_service_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.55f)),
                    ) {
                        Icon(
                            Icons.Rounded.StopCircle,
                            contentDescription = null,
                            tint = CoralAlert,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Stop Background Service", color = CoralAlert)
                    }
                }
            }
        }

        // Always-On Service Settings
        item {
            StudioSectionCard(modifier = Modifier.widthIn(max = 640.dp)) {
                StudioSectionHeader(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Always-On Controls",
                    subtitle = "Keep 16D running while switching apps",
                    accentColor = ElectricCyan,
                )
                Spacer(modifier = Modifier.height(12.dp))
                ToggleSettingRow(
                    title = "Keep Persistent Notification",
                    subtitle = "Pause or resume reverb directly from the shade",
                    checked = state.keepAliveEnabled,
                    onCheckedChange = onToggleKeepAlive,
                    testTag = "switch_keep_alive",
                )
                Spacer(modifier = Modifier.height(8.dp))
                ToggleSettingRow(
                    title = "Auto-Start on Device Boot",
                    subtitle = "Resumes your global 16D engine after restart",
                    checked = state.autoStartOnBoot,
                    onCheckedChange = onToggleAutoStartBoot,
                    testTag = "switch_auto_boot",
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("battery_settings_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Battery", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !diag.postNotificationsGranted) {
                                onRequestNotificationPermission()
                            } else {
                                onOpenAppSettings()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("app_permissions_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !diag.postNotificationsGranted) {
                                "Allow Notif"
                            } else {
                                "App Info"
                            },
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }

        // Permission Matrix
        item {
            StudioSectionCard(modifier = Modifier.widthIn(max = 640.dp)) {
                StudioSectionHeader(
                    icon = Icons.Rounded.Security,
                    title = "Permission Diagnostics",
                    subtitle = "Live status checked against Android OS",
                    accentColor = StadiumViolet,
                )
                Spacer(modifier = Modifier.height(10.dp))
                diag.permissions.forEachIndexed { idx, perm ->
                    PermissionRow(perm)
                    if (idx < diag.permissions.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                }
            }
        }

        // ADB Command Deck
        item {
            StudioSectionCard(
                modifier = Modifier.widthIn(max = 640.dp),
                accentBorder = WarmAmber,
            ) {
                StudioSectionHeader(
                    icon = Icons.Rounded.Terminal,
                    title = "ADB Permission Commands",
                    subtitle = "Run from PC or Wireless Debugging, then tap Scan",
                    accentColor = WarmAmber,
                )
                Spacer(modifier = Modifier.height(12.dp))
                diag.adbCommands.forEachIndexed { idx, cmd ->
                    AdbCommandCard(
                        item = cmd,
                        onCopy = { onCopyAdbCommand(cmd.title, cmd.command) },
                    )
                    if (idx < diag.adbCommands.lastIndex) {
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }
        }

        // Hardware DSP Query Inspector
        if (diag.hardwareEffects.isNotEmpty()) {
            item {
                StudioSectionCard(modifier = Modifier.widthIn(max = 640.dp)) {
                    StudioSectionHeader(
                        icon = Icons.Rounded.Memory,
                        title = "Device DSP Modules",
                        subtitle = "${diag.hardwareEffects.size} effect descriptor(s) detected via AudioEffect.queryEffects()",
                        accentColor = ElectricCyan,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    diag.hardwareEffects.forEach { fx ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = fx.type,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = fx.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = fx.implementor,
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan.copy(alpha = 0.85f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityChip(
    label: String,
    available: Boolean,
    modifier: Modifier = Modifier,
) {
    val color = if (available) EmeraldActive else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = if (available) 0.16f else 0.08f),
        border = BorderStroke(
            1.dp,
            if (available) {
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(
                        androidx.compose.ui.graphics.Color.White.copy(alpha = 0.42f),
                        color.copy(alpha = 0.48f),
                    )
                )
            } else {
                androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f))
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (available) "READY" else "IDLE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = color,
            )
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = ElectricCyan,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun PermissionRow(perm: PermissionStatusItem) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (perm.isGranted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = if (perm.isGranted) EmeraldActive else WarmAmber,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = perm.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = perm.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        StatusPillBadge(
            label = if (perm.isGranted) "GRANTED" else if (perm.isAdbPermission) "ADB" else "NEEDED",
            active = perm.isGranted,
            activeColor = EmeraldActive,
        )
    }
}

@Composable
private fun AdbCommandCard(
    item: AdbCommandItem,
    onCopy: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = androidx.compose.ui.graphics.Color(0x5E16071C),
        border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.16f)),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.testTag("copy_${item.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy ${item.title} command",
                        tint = WarmAmber,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = item.command,
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                )
            }
        }
    }
}
