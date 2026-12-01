package com.modudock.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val LightScheme = lightColorScheme(
    primary = MdPink,
    onPrimary = Color.White,
    primaryContainer = MdPinkSoft,
    onPrimaryContainer = Color(0xFFB82358),
    secondary = MdIndigo,
    onSecondary = Color.White,
    tertiary = MdPurple,
    background = LightPalette.background,
    onBackground = LightPalette.textPrimary,
    surface = LightPalette.surface,
    onSurface = LightPalette.textPrimary,
    surfaceVariant = LightPalette.surfaceVariant,
    onSurfaceVariant = LightPalette.textSecondary,
    outline = LightPalette.outline,
    outlineVariant = LightPalette.divider,
    error = MdCrimson,
)

private val DarkScheme = darkColorScheme(
    primary = MdPink,
    onPrimary = Color.White,
    primaryContainer = Color(0x33FF6EA0),
    onPrimaryContainer = Color(0xFFFFA3C2),
    secondary = MdIndigo,
    onSecondary = Color.White,
    tertiary = MdPurple,
    background = DarkPalette.background,
    onBackground = DarkPalette.textPrimary,
    surface = DarkPalette.surface,
    onSurface = DarkPalette.textPrimary,
    surfaceVariant = DarkPalette.surfaceVariant,
    onSurfaceVariant = DarkPalette.textSecondary,
    outline = DarkPalette.outline,
    outlineVariant = DarkPalette.divider,
    error = Color(0xFFF66151),
)

@Composable
fun ModuDockTheme(mode: String, content: @Composable () -> Unit) {
    val dark = when (mode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }

    val palette = if (dark) DarkPalette else LightPalette

    CompositionLocalProvider(LocalMdPalette provides palette) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = MdTypography,
            content = content,
        )
    }
}
