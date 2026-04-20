package com.joey.tracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color

private val LightScheme = lightColorScheme(
    primary = Color(0xFF111111),
    onPrimary = Color(0xFFF8F8F8),
    primaryContainer = Color(0xFFE9E9E9),
    onPrimaryContainer = Color(0xFF111111),
    secondary = Color(0xFF2A2A2A),
    onSecondary = Color(0xFFF8F8F8),
    secondaryContainer = Color(0xFFF0F0F0),
    onSecondaryContainer = Color(0xFF111111),
    background = Color(0xFFF7F7F5),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFECECE9),
    onSurfaceVariant = Color(0xFF5E5E59),
    outline = Color(0xFF8A8A84),
    outlineVariant = Color(0xFFD8D8D3),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFF5F5F2),
    onPrimary = Color(0xFF0D0D0C),
    primaryContainer = Color(0xFF272725),
    onPrimaryContainer = Color(0xFFF5F5F2),
    secondary = Color(0xFFE8E8E3),
    onSecondary = Color(0xFF0D0D0C),
    secondaryContainer = Color(0xFF1B1B1A),
    onSecondaryContainer = Color(0xFFF5F5F2),
    background = Color(0xFF090909),
    onBackground = Color(0xFFF5F5F2),
    surface = Color(0xFF111110),
    onSurface = Color(0xFFF5F5F2),
    surfaceVariant = Color(0xFF1D1D1B),
    onSurfaceVariant = Color(0xFFADADA7),
    outline = Color(0xFF7B7B74),
    outlineVariant = Color(0xFF2B2B29),
)

@Composable
fun SlateTrackerTheme(
    content: @Composable () -> Unit,
) {
    val useDarkTheme = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (useDarkTheme) DarkScheme else LightScheme,
        content = content,
    )
}
