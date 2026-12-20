package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BepLightColorScheme =
  lightColorScheme(
    primary = BepTeal,
    onPrimary = BepWhite,
    primaryContainer = BepTealTint,
    onPrimaryContainer = BepTealDark,
    secondary = BepNavy,
    onSecondary = BepWhite,
    secondaryContainer = BepSurfaceSubtle,
    onSecondaryContainer = BepNavy,
    tertiary = BepTealBright,
    onTertiary = BepNavyDark,
    background = BepWhite,
    onBackground = BepTextPrimary,
    surface = BepWhite,
    onSurface = BepTextPrimary,
    surfaceVariant = BepSurfaceSubtle,
    onSurfaceVariant = BepTextSecondary,
    outline = BepBorder,
    error = BepErrorRed,
    onError = BepWhite,
    errorContainer = BepErrorTint,
    onErrorContainer = BepErrorRed,
  )

private val BepShapes =
  Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
  )

@Composable
fun BanglaExamPreparationTheme(content: @Composable () -> Unit) {
  // Always keep the brand navy/teal light scheme matching banglaexampreparation.in
  MaterialTheme(
    colorScheme = BepLightColorScheme,
    typography = Typography,
    shapes = BepShapes,
    content = content,
  )
}
