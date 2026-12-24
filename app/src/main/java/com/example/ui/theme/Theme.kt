package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val HorizonDarkColorScheme = darkColorScheme(
    primary = BrandOrangeMid,
    onPrimary = TextOnOrange,
    primaryContainer = BrandOrangeEnd,
    onPrimaryContainer = TextPrimary,
    secondary = AccentEmerald,
    onSecondary = LauncherObsidian,
    secondaryContainer = AccentEmeraldPill,
    onSecondaryContainer = TextPrimary,
    tertiary = AccentLime,
    onTertiary = LauncherObsidian,
    background = LauncherObsidian,
    onBackground = TextPrimary,
    surface = LauncherSurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = LauncherGlassElevated,
    onSurfaceVariant = TextSecondary,
    outline = LauncherGlassBorder,
    outlineVariant = LauncherGlassSubtleBorder,
    error = StatusOfflineRed,
    onError = TextPrimary,
)

private val HorizonShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun HorizonLauncherTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = HorizonDarkColorScheme,
        typography = LauncherTypography,
        shapes = HorizonShapes,
        content = content,
    )
}
