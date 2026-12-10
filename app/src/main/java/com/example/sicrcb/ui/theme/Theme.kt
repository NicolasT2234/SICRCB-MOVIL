package com.example.sicrcb.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = EditorialAccent,
    onPrimary = Color.White,
    secondary = EditorialInkSecondary,
    background = EditorialBackground,
    surface = EditorialSurface,
    onBackground = EditorialInk,
    onSurface = EditorialInk,
    outline = EditorialBorder,
    error = EditorialDanger
)

private val LightColorScheme = lightColorScheme(
    primary = EditorialAccent,
    onPrimary = Color.White,
    secondary = EditorialInkSecondary,
    onSecondary = Color.White,
    background = EditorialBackground,
    onBackground = EditorialInk,
    surface = EditorialSurface,
    onSurface = EditorialInk,
    surfaceVariant = EditorialSurfaceMuted,
    onSurfaceVariant = EditorialInkSecondary,
    outline = EditorialBorder,
    error = EditorialDanger,
    onError = Color.White
)

@Composable
fun SICRCBTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme && !dynamicColor) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
