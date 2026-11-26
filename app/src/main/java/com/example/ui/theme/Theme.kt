package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AniStreamDarkColorScheme = darkColorScheme(
    primary = LavenderPrimary,
    onPrimary = DarkInk,
    primaryContainer = LavenderDeep,
    onPrimaryContainer = TextPrimary,
    secondary = SakuraPink,
    onSecondary = DarkInk,
    secondaryContainer = ObsidianSurface3,
    onSecondaryContainer = LavenderLight,
    tertiary = AmberGold,
    onTertiary = DarkInk,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurface2,
    onSurfaceVariant = TextMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurface2,
    surfaceContainerHigh = ObsidianSurface3,
    outline = ObsidianBorderStrong,
    outlineVariant = ObsidianBorder,
    error = RoseDanger,
    onError = DarkInk
)

val AniStreamShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AniStreamTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AniStreamDarkColorScheme,
        typography = AniStreamTypography,
        shapes = AniStreamShapes,
        content = content
    )
}
