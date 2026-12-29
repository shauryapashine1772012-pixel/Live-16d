package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.AmberSilk
import com.example.ui.theme.CyanPearl
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassSurfaceBottom
import com.example.ui.theme.GlassSurfaceMid
import com.example.ui.theme.GlassSurfaceTop
import com.example.ui.theme.Obsidian
import com.example.ui.theme.Orchid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

enum class GlassAccent { NONE, CYAN, VIOLET, AMBER, EMERALD }

@Composable
fun LiquidGlassBackdrop(
    customWallpaperUri: String,
    wallpaperDim: Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Obsidian)
    ) {
        when {
            customWallpaperUri == "preset:velvet" -> Image(
                painter = painterResource(id = R.drawable.velvet_dusk),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            customWallpaperUri.isNotBlank() && customWallpaperUri != "preset:aurora" -> AsyncImage(
                model = customWallpaperUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            else -> Image(
                painter = painterResource(id = R.drawable.midnight_aurora),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Adjustable dim + soft obsidian vignette for crisp contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Obsidian.copy(alpha = (wallpaperDim * 0.85f).coerceIn(0.1f, 0.9f)),
                            Obsidian.copy(alpha = wallpaperDim.coerceIn(0.15f, 0.88f)),
                            Obsidian.copy(alpha = (wallpaperDim + 0.14f).coerceIn(0.2f, 0.94f))
                        )
                    )
                )
        )

        content()
    }
}

@Composable
fun StudioSectionCard(
    accent: GlassAccent = GlassAccent.NONE,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val accentColor = when (accent) {
        GlassAccent.CYAN -> CyanPearl
        GlassAccent.VIOLET -> Orchid
        GlassAccent.AMBER -> AmberSilk
        GlassAccent.EMERALD -> EmeraldLive
        GlassAccent.NONE -> Color.Transparent
    }
    val borderColor = if (accent == GlassAccent.NONE) GlassBorderLight else accentColor.copy(alpha = 0.42f)
    val topTint = if (accent == GlassAccent.NONE) GlassSurfaceTop else accentColor.copy(alpha = 0.14f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(topTint, GlassSurfaceMid, GlassSurfaceBottom)
                )
            )
            .border(1.dp, borderColor, RoundedCornerShape(26.dp))
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun StudioSectionHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(accentColor.copy(alpha = 0.16f))
                .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun StudioSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accentColor: Color,
    contentDescriptionText: String
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = Modifier.semantics { contentDescription = contentDescriptionText },
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = accentColor.copy(alpha = 0.72f),
            checkedBorderColor = accentColor,
            uncheckedThumbColor = TextSecondary,
            uncheckedTrackColor = Color.White.copy(alpha = 0.10f),
            uncheckedBorderColor = Color.White.copy(alpha = 0.24f)
        )
    )
}

@Composable
fun StudioSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    accentColor: Color,
    enabled: Boolean = true,
    helperText: String? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = if (enabled) TextPrimary else TextTertiary
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) accentColor else TextTertiary
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = accentColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.15f),
                disabledThumbColor = TextTertiary,
                disabledActiveTrackColor = accentColor.copy(alpha = 0.35f),
                disabledInactiveTrackColor = Color.White.copy(alpha = 0.08f)
            )
        )
        if (!helperText.isNullOrBlank()) {
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                color = TextTertiary,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        } else {
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
fun StatusIndicator(
    label: String,
    active: Boolean,
    activeColor: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (active) activeColor.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.07f),
        border = BorderStroke(
            1.dp,
            if (active) activeColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.18f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (active) activeColor else TextSecondary.copy(alpha = 0.6f))
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) activeColor else TextSecondary
            )
        }
    }
}
