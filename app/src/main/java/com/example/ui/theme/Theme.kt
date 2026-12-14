package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TerminalDarkColorScheme = darkColorScheme(
    primary = QuantCyan,
    onPrimary = OnBrightAccent,
    primaryContainer = QuantCyanContainer,
    onPrimaryContainer = QuantCyanOnContainer,
    secondary = BullEmerald,
    onSecondary = OnBrightAccent,
    secondaryContainer = BullEmeraldContainer,
    onSecondaryContainer = BullEmeraldOnContainer,
    tertiary = AlertAmber,
    onTertiary = OnBrightAccent,
    tertiaryContainer = AlertAmberContainer,
    onTertiaryContainer = AlertAmberOnContainer,
    error = BearCrimson,
    onError = TextPrimary,
    errorContainer = BearCrimsonContainer,
    onErrorContainer = BearCrimsonOnContainer,
    background = ObsidianCanvas,
    onBackground = TextPrimary,
    surface = TerminalSurface,
    onSurface = TextPrimary,
    surfaceVariant = TerminalSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = TerminalSurface,
    surfaceContainer = TerminalSurfaceElevated,
    surfaceContainerHigh = TerminalSurfaceHighest,
    surfaceContainerHighest = TerminalSurfaceHighest,
    outline = TerminalBorder,
    outlineVariant = TerminalBorder.copy(alpha = 0.5f)
)

private val TerminalShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DayTraderTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TerminalDarkColorScheme,
        typography = Typography,
        shapes = TerminalShapes,
        content = content
    )
}
