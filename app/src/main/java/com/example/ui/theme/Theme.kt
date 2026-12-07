package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SubLishDarkColorScheme =
  darkColorScheme(
    primary = ElectricBlue,
    onPrimary = TextPrimary,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = ElectricCyan,
    onSecondary = DeepNavyBg,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = ElectricCyan,
    tertiary = SuccessEmerald,
    background = DeepNavyBg,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = DarkSlateCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = NavySurface,
    surfaceContainer = DarkSlateCard,
    surfaceContainerHigh = DarkSlateElevated,
    outline = SubtleBorderNavy,
    error = ErrorCoral,
    onError = TextPrimary,
    errorContainer = ErrorContainerDark,
    onErrorContainer = ErrorCoral,
  )

private val SubLishShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
  )

@Composable
fun SubLishTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = SubLishDarkColorScheme,
    typography = SubLishTypography,
    shapes = SubLishShapes,
    content = content,
  )
}
