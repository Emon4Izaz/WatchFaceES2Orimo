package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = VoltLime,
    onPrimary = OnVoltLime,
    primaryContainer = VoltLimeContainer,
    onPrimaryContainer = VoltLime,
    secondary = SignalCyan,
    onSecondary = OnSignalCyan,
    secondaryContainer = SignalCyanContainer,
    onSecondaryContainer = SignalCyan,
    tertiary = TelemetryAmber,
    onTertiary = ObsidianVoid,
    tertiaryContainer = TelemetryAmberContainer,
    onTertiaryContainer = TelemetryAmber,
    error = FaultCoral,
    onError = ObsidianVoid,
    errorContainer = FaultCoralContainer,
    onErrorContainer = FaultCoral,
    background = ObsidianVoid,
    onBackground = InkPrimary,
    surface = ObsidianBase,
    onSurface = InkPrimary,
    surfaceVariant = SlateSurface,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianBase,
    surfaceContainer = SlateSurface,
    surfaceContainerHigh = SlateSurfaceElevated,
    surfaceContainerHighest = SlateSurfaceHigh,
    outline = HairlineStroke,
    outlineVariant = HairlineSubtle
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun Es2StudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = AppTypography,
        shapes = StudioShapes,
        content = content
    )
}
