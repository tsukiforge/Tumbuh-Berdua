package com.Tumbuhbersama.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = SageDeep,
    onPrimary = CreamElevated,
    primaryContainer = SageSurface,
    onPrimaryContainer = InkPrimary,
    secondary = BlushRose,
    onSecondary = CreamElevated,
    secondaryContainer = BlushLight,
    onSecondaryContainer = InkPrimary,
    tertiary = TrunkBrown,
    onTertiary = CreamElevated,
    background = CreamPaper,
    onBackground = InkPrimary,
    surface = CreamElevated,
    onSurface = InkPrimary,
    surfaceVariant = CreamMuted,
    onSurfaceVariant = InkSecondary,
    outline = CreamOutline,
    outlineVariant = CreamOutline.copy(alpha = 0.6f),
    error = BlushDeep,
    onError = CreamElevated,
)

private val DarkColorScheme = darkColorScheme(
    primary = NightSage,
    onPrimary = NightMossBg,
    primaryContainer = NightMossElevated,
    onPrimaryContainer = NightInk,
    secondary = NightBlush,
    onSecondary = NightMossBg,
    secondaryContainer = Color(0xFF473134),
    onSecondaryContainer = NightInk,
    tertiary = Color(0xFFC4A18D),
    onTertiary = NightMossBg,
    background = NightMossBg,
    onBackground = NightInk,
    surface = NightMossSurface,
    onSurface = NightInk,
    surfaceVariant = NightMossElevated,
    onSurfaceVariant = NightInkMuted,
    outline = NightOutline,
    outlineVariant = NightOutline.copy(alpha = 0.6f),
    error = NightBlush,
    onError = NightMossBg,
)

private val BotanicaShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun TumbuhBerduaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = BotanicaShapes,
        content = content,
    )
}
