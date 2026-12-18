package com.visionai.smartcamera.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VisionDarkColorScheme = darkColorScheme(
    primary = HologramCyan,
    onPrimary = ObsidianBlack,
    primaryContainer = NavySurfaceElevated,
    onPrimaryContainer = HologramCyan,
    secondary = ElectricBlue,
    onSecondary = TextPrimary,
    secondaryContainer = DeepNavy,
    onSecondaryContainer = ElectricBlueBright,
    tertiary = NeonMint,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = DeepNavy,
    onSurface = TextPrimary,
    surfaceVariant = NavySurface,
    onSurfaceVariant = TextSecondary,
    outline = NavyOutline,
    outlineVariant = NavySurfaceElevated,
    error = AlertCrimson,
    onError = TextPrimary
)

val VisionShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VisionAITheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VisionDarkColorScheme,
        typography = VisionTypography,
        shapes = VisionShapes,
        content = content
    )
}
