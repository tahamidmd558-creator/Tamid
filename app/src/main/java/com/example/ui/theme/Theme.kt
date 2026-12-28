package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ApexDarkColorScheme = darkColorScheme(
    primary = ApexCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = ApexCyanDeep,
    onPrimaryContainer = TextPrimary,
    secondary = ApexAmber,
    onSecondary = ObsidianVoid,
    secondaryContainer = ApexAmberContainer,
    onSecondaryContainer = ApexAmberLight,
    tertiary = ApexViolet,
    onTertiary = TextPrimary,
    background = MidnightAsphalt,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonElevated,
    onSurfaceVariant = TextSecondary,
    outline = CarbonBorder,
    outlineVariant = TextMuted.copy(alpha = 0.35f),
    error = ApexCrimson,
    onError = TextPrimary,
    errorContainer = ApexCrimsonContainer,
    onErrorContainer = TextPrimary
)

val ApexShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ApexVelocityTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ApexDarkColorScheme,
        typography = Typography,
        shapes = ApexShapes,
        content = content
    )
}
