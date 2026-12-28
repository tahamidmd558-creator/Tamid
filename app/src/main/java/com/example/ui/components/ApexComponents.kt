package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.TrackBiome
import com.example.ui.theme.ApexAmber
import com.example.ui.theme.ApexCyan
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonGlass
import com.example.ui.theme.TextSecondary

@DrawableRes
fun trackBannerDrawable(biome: TrackBiome): Int = when (biome) {
    TrackBiome.RED_CANYON -> R.drawable.img_track_canyon_1798460477206
    TrackBiome.ALPINE_SNOW -> R.drawable.img_track_alpine_1798460476050
    TrackBiome.NEON_HARBOR -> R.drawable.img_track_neon_1798460477556
    TrackBiome.COASTAL_CLIFF -> R.drawable.img_hero_race_1798460475319
    TrackBiome.VOLCANIC_RIDGE -> R.drawable.img_track_canyon_1798460477206
    TrackBiome.EMERALD_VALLEY -> R.drawable.img_track_alpine_1798460476050
}

@Composable
fun AsyncDrawableBanner(
    @DrawableRes resId: Int,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(resId) else null
    AsyncImage(
        model = resId,
        contentDescription = contentDescription,
        placeholder = previewPainter,
        error = previewPainter,
        modifier = modifier,
        contentScale = ContentScale.Crop
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = CarbonBorder,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        color = CarbonGlass,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 4.dp
    ) {
        content()
    }
}

@Composable
fun StatBarRow(
    label: String,
    value01: Float,
    valueText: String,
    accent: Color = ApexCyan,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(CarbonElevated)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(value01.coerceIn(0.05f, 1f))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.65f), accent)))
            )
        }
    }
}

@Composable
fun HudPill(
    label: String,
    color: Color = ApexCyan,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

fun formatRaceTimeMs(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val mins = (safe / 60000L)
    val secs = (safe % 60000L) / 1000L
    val tenths = (safe % 1000L) / 10L
    return "%d:%02d.%02d".format(mins, secs, tenths)
}

fun parseHexColor(hex: String, fallback: Color = ApexCyan): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (_: Exception) {
    fallback
}

fun formatCredits(amount: Long): String = when {
    amount >= 1_000_000L -> "%.1fM".format(amount / 1_000_000.0)
    amount >= 10_000L -> "%,d".format(amount)
    else -> "%,d".format(amount)
}

@Composable
fun BrandDotRow() {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(ApexCyan))
        Box(Modifier.width(18.dp).height(4.dp).clip(CircleShape).background(ApexAmber))
    }
}
