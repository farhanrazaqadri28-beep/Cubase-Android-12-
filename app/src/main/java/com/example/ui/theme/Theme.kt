package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme =
  darkColorScheme(
    primary = CubaseBlue,
    onPrimary = TextPrimary,
    primaryContainer = CubaseBlueDark,
    onPrimaryContainer = TextPrimary,
    secondary = StudioCyan,
    onSecondary = ObsidianVoid,
    secondaryContainer = ConsoleElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = StudioAmber,
    onTertiary = ObsidianVoid,
    tertiaryContainer = StudioAmberDark,
    onTertiaryContainer = StudioAmber,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = RackSurface,
    onSurface = TextPrimary,
    surfaceVariant = ConsoleSurface,
    onSurfaceVariant = TextSecondary,
    outline = HairlineBorder,
    outlineVariant = SubtleDivider,
    error = RecordCrimson,
    onError = TextPrimary,
  )

private val StudioShapes =
  Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
  )

@Composable
fun DigitalStudioTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = StudioDarkColorScheme,
    typography = StudioTypography,
    shapes = StudioShapes,
    content = content,
  )
}
