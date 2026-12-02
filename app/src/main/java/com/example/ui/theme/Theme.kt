package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val BloodAndBriarColorScheme =
  darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = MoonlightText,
    secondary = EmberSecondary,
    onSecondary = AbyssBackground,
    tertiary = SpectralTertiary,
    onTertiary = AbyssBackground,
    background = AbyssBackground,
    onBackground = MoonlightText,
    surface = GrimoireSurface,
    onSurface = MoonlightText,
    surfaceVariant = GrimoireSurfaceVariant,
    onSurfaceVariant = LavenderMuted,
  )

@Composable
fun BloodAndBriarTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = BloodAndBriarColorScheme,
    typography = AppTypography,
    content = content,
  )
}
