package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.HexaUiState
import com.example.ui.components.StudioSectionCard
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.StudioSliderRow
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StadiumViolet
import java.io.File

@Composable
fun ThemeScreen(
    state: HexaUiState,
    onPickWallpaper: () -> Unit,
    onResetWallpaper: () -> Unit,
    onWallpaperDimChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasCustom = state.customWallpaperPath.isNotBlank() &&
        File(state.customWallpaperPath).exists()
    val previewModel: Any = if (hasCustom) {
        File(state.customWallpaperPath)
    } else {
        R.drawable.img_midnight_aurora_wallpaper_1798437449631
    }
    val fallbackPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_midnight_aurora_wallpaper_1798437449631)
    } else null

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
            ) {
                Text(
                    text = "Look & Feel",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Custom wallpaper & Velvet Glass tint",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            StudioSectionCard(
                modifier = Modifier.widthIn(max = 640.dp),
                accentBorder = ElectricCyan,
            ) {
                StudioSectionHeader(
                    icon = Icons.Rounded.Wallpaper,
                    title = "Background Wallpaper",
                    subtitle = if (hasCustom) "Custom gallery wallpaper active" else "Default Midnight Aurora liquid glass",
                    accentColor = ElectricCyan,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(width = 68.dp, height = 92.dp),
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
                                    text = "Use Default Aurora",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = StadiumViolet,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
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
    }
}
