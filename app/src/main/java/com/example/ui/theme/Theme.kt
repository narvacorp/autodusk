package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val NightGuardOledColorScheme = darkColorScheme(
    primary = LunarIndigo,
    onPrimary = OnLunarIndigo,
    primaryContainer = LunarIndigoContainer,
    onPrimaryContainer = TextPrimary,
    secondary = NocturnalAmber,
    onSecondary = OnNocturnalAmber,
    secondaryContainer = NocturnalAmberContainer,
    onSecondaryContainer = NocturnalAmber,
    tertiary = EmeraldOk,
    background = OledBlack,
    onBackground = TextPrimary,
    surface = SurfaceNight,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = SurfaceNight,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceHigh,
    outline = CardStroke,
    outlineVariant = CardStroke,
    error = CoralMissing,
    errorContainer = CoralMissingContainer,
    onErrorContainer = CoralMissing
)

private val NightGuardShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun NightGuardTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NightGuardOledColorScheme,
        typography = NightGuardTypography,
        shapes = NightGuardShapes,
        content = content
    )
}
