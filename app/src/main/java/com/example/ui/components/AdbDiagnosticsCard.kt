package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AdbDiagnosticsReport
import com.example.ui.theme.AmberSilk
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanPearl
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.OnAmberSilk
import com.example.ui.theme.OnCyanPearl
import com.example.ui.theme.Orchid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AdbDiagnosticsCard(
    report: AdbDiagnosticsReport,
    onRefresh: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var copiedLabel by remember { mutableStateOf<String?>(null) }

    val copyText: (String, String) -> Unit = { label, text ->
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cb?.setPrimaryClip(ClipData.newPlainText(label, text))
        copiedLabel = label
    }

    StudioSectionCard(
        accent = if (report.allRequiredGranted) GlassAccent.EMERALD else GlassAccent.AMBER,
        modifier = modifier
    ) {
        StudioSectionHeader(
            icon = Icons.Rounded.Terminal,
            title = "ADB & Permissions",
            subtitle = "Android 11 & below · ${report.grantedCount}/${report.totalCount} active (API ${report.apiLevel})",
            accentColor = if (report.allRequiredGranted) EmeraldLive else AmberSilk,
            trailing = {
                IconButton(
                    onClick = {
                        copiedLabel = null
                        onRefresh()
                    },
                    modifier = Modifier.testTag("adb_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Recheck permissions and ADB status",
                        tint = CyanPearl,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        )

        Spacer(Modifier.height(10.dp))

        // Live hardware & ADB probe readout console
        if (report.diagnosticLog.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.44f))
                    .border(1.dp, CyanPearl.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "LIVE ADB & AUDIO PROBE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        ),
                        color = CyanPearl
                    )
                    Text(
                        text = if (report.usbAdbEnabled || report.wifiAdbEnabled) "ADB READY" else "ADB OFF",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        color = if (report.usbAdbEnabled || report.wifiAdbEnabled) EmeraldLive else AmberSilk
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = report.diagnosticLog,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        lineHeight = 13.5.sp
                    ),
                    color = TextPrimary.copy(alpha = 0.90f)
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        // Direct one-tap Grant Audio button when RECORD_AUDIO is missing
        if (!report.recordAudioGranted) {
            Button(
                onClick = onRequestAudioPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberSilk,
                    contentColor = OnAmberSilk
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("adb_grant_audio_button")
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Grant Audio Capture Permission", fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Spacer(Modifier.height(10.dp))
        }

        Text(
            text = "Run these exact ADB commands via PC, Termux, or LADB to permanently allow Live Apps & background capture on Android 11 and below.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            report.items.forEach { item ->
                val statusColor = when {
                    item.granted -> EmeraldLive
                    item.requiredForLiveApps -> CoralAlert
                    else -> AmberSilk
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(1.dp, statusColor.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (item.granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = if (item.granted) "Granted" else "Not granted",
                            tint = statusColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.detail,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                                color = TextSecondary,
                                maxLines = 2
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = statusColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = item.statusBadge,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (!item.adbCommand.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.36f))
                                .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.adbCommand,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.5.sp
                                ),
                                color = CyanPearl,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { copyText(item.title, item.adbCommand) },
                                modifier = Modifier.testTag("adb_copy_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy ADB command for ${item.title}",
                                    tint = if (copiedLabel == item.title) EmeraldLive else TextSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (copiedLabel != null) {
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(EmeraldLive)
                )
                Text(
                    text = "Copied: $copiedLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldLive
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Copy All + Share ADB Script buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { copyText("All ADB Commands", report.combinedAdbScript) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanPearl,
                    contentColor = OnCyanPearl
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.3f)
                    .height(48.dp)
                    .testTag("adb_copy_all_button")
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy All ADB", fontWeight = FontWeight.Bold, maxLines = 1)
            }

            OutlinedButton(
                onClick = {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Live 16D ADB Setup Commands")
                        putExtra(Intent.EXTRA_TEXT, report.combinedAdbScript)
                    }
                    context.startActivity(Intent.createChooser(share, "Share ADB Commands"))
                },
                border = BorderStroke(1.dp, Orchid.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(0.9f)
                    .height(48.dp)
                    .testTag("adb_share_button")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, tint = Orchid, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share", color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }

        Spacer(Modifier.height(8.dp))

        // Real Android system shortcuts: Dev Options, Battery & App Info
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                    } catch (_: Exception) {
                        context.startActivity(Intent(Settings.ACTION_SETTINGS))
                    }
                },
                border = BorderStroke(1.dp, CyanPearl.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.05f)
                    .heightIn(min = 48.dp)
                    .testTag("adb_dev_options_button")
            ) {
                Icon(Icons.Rounded.BugReport, contentDescription = null, tint = CyanPearl, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Dev Opt", color = TextPrimary, fontSize = 12.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    } catch (_: Exception) {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                        )
                    }
                },
                border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("adb_battery_settings_button")
            ) {
                Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Battery", color = TextPrimary, fontSize = 12.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                    )
                },
                border = BorderStroke(1.dp, AmberSilk.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("adb_app_settings_button")
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, tint = AmberSilk, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("App Info", color = TextPrimary, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}
