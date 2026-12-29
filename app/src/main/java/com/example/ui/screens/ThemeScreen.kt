package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.GlassAccent
import com.example.ui.components.StudioSectionCard
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.StudioSliderRow
import com.example.ui.theme.CyanPearl
import com.example.ui.theme.Orchid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun ThemeScreen(
    customWallpaperUri: String,
    wallpaperDim: Float,
    onPickWallpaper: () -> Unit,
    onSelectPresetWallpaper: (String) -> Unit,
    onResetWallpaper: () -> Unit,
    onWallpaperDimChange: (Float) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val hasCustom = customWallpaperUri.isNotBlank() && customWallpaperUri != "preset:aurora"

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(horizontal = 2.dp)) {
                    Text(
                        text = "Look & Feel",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "Custom wallpaper & Velvet Glass tint",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            item {
                StudioSectionCard(accent = GlassAccent.CYAN) {
                    StudioSectionHeader(
                        icon = Icons.Rounded.Image,
                        title = "Background Wallpaper",
                        subtitle = if (hasCustom) "Custom wallpaper active" else "Default Midnight Aurora liquid glass",
                        accentColor = CyanPearl
                    )

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 72.dp, height = 96.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, CyanPearl.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        ) {
                            when {
                                customWallpaperUri == "preset:velvet" -> Image(
                                    painter = painterResource(id = R.drawable.velvet_dusk),
                                    contentDescription = "Current wallpaper preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                hasCustom -> AsyncImage(
                                    model = customWallpaperUri,
                                    contentDescription = "Current wallpaper preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                else -> Image(
                                    painter = painterResource(id = R.drawable.midnight_aurora),
                                    contentDescription = "Current wallpaper preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onPickWallpaper,
                                border = BorderStroke(1.dp, CyanPearl.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("choose_wallpaper_button")
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, tint = CyanPearl, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Choose Wallpaper", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            }
                            if (hasCustom) {
                                OutlinedButton(
                                    onClick = onResetWallpaper,
                                    border = BorderStroke(1.dp, Orchid.copy(alpha = 0.55f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("reset_wallpaper_button")
                                ) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = Orchid, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Use Default Aurora", color = Orchid, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PresetWallpaperCard(
                            title = "Midnight Aurora",
                            drawableRes = R.drawable.midnight_aurora,
                            selected = customWallpaperUri.isBlank() || customWallpaperUri == "preset:aurora",
                            onClick = { onSelectPresetWallpaper("preset:aurora") },
                            modifier = Modifier.weight(1f).testTag("preset_aurora")
                        )
                        PresetWallpaperCard(
                            title = "Velvet Dusk",
                            drawableRes = R.drawable.velvet_dusk,
                            selected = customWallpaperUri == "preset:velvet",
                            onClick = { onSelectPresetWallpaper("preset:velvet") },
                            modifier = Modifier.weight(1f).testTag("preset_velvet")
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    StudioSliderRow(
                        label = "Wallpaper Dim",
                        valueText = "${(wallpaperDim * 100).roundToInt()}%",
                        value = wallpaperDim,
                        valueRange = 0.15f..0.85f,
                        onValueChange = onWallpaperDimChange,
                        accentColor = CyanPearl
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetWallpaperCard(
    title: String,
    drawableRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) CyanPearl else Color.White.copy(alpha = 0.18f)
        ),
        modifier = modifier.height(82.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = drawableRes),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
            )
        }
    }
}
