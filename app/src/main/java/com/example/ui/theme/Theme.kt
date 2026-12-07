package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
  primary = BrandPrimaryDark,
  onPrimary = OnBrandPrimaryDark,
  primaryContainer = BrandPrimaryContainerDark,
  onPrimaryContainer = OnBrandPrimaryContainerDark,
  secondary = BrandSecondaryDark,
  onSecondary = OnBrandSecondaryDark,
  secondaryContainer = BrandSecondaryContainerDark,
  onSecondaryContainer = OnBrandSecondaryContainerDark,
  tertiary = BrandTertiaryDark,
  onTertiary = OnBrandTertiaryDark,
  tertiaryContainer = BrandTertiaryContainerDark,
  onTertiaryContainer = OnBrandTertiaryContainerDark,
  background = BackgroundDark,
  onBackground = OnBackgroundDark,
  surface = SurfaceDark,
  onSurface = OnSurfaceDark,
  surfaceVariant = SurfaceVariantDark,
  onSurfaceVariant = OnSurfaceVariantDark,
  outline = OutlineDark
)

private val LightColorScheme = lightColorScheme(
  primary = BrandPrimaryLight,
  onPrimary = OnBrandPrimaryLight,
  primaryContainer = BrandPrimaryContainerLight,
  onPrimaryContainer = OnBrandPrimaryContainerLight,
  secondary = BrandSecondaryLight,
  onSecondary = OnBrandSecondaryLight,
  secondaryContainer = BrandSecondaryContainerLight,
  onSecondaryContainer = OnBrandSecondaryContainerLight,
  tertiary = BrandTertiaryLight,
  onTertiary = OnBrandTertiaryLight,
  tertiaryContainer = BrandTertiaryContainerLight,
  onTertiaryContainer = OnBrandTertiaryContainerLight,
  background = BackgroundLight,
  onBackground = OnBackgroundLight,
  surface = SurfaceLight,
  onSurface = OnSurfaceLight,
  surfaceVariant = SurfaceVariantLight,
  onSurfaceVariant = OnSurfaceVariantLight,
  outline = OutlineLight
)

val AppShapes = Shapes(
  extraSmall = RoundedCornerShape(8.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    shapes = AppShapes,
    content = content
  )
}
