package com.joey.tracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightScheme = lightColorScheme(
    primary = Color(0xFF315C43),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E8D7),
    onPrimaryContainer = Color(0xFF102217),
    secondary = Color(0xFF8C5A22),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF6DEC1),
    onSecondaryContainer = Color(0xFF2D1802),
    background = Color(0xFFF4F1EA),
    onBackground = Color(0xFF1A1C18),
    surface = Color(0xFFFFFBF5),
    onSurface = Color(0xFF1A1C18),
    onSurfaceVariant = Color(0xFF5B6158),
    outline = Color(0xFF73796F),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFA7D0AF),
    onPrimary = Color(0xFF173523),
    primaryContainer = Color(0xFF244A34),
    onPrimaryContainer = Color(0xFFD3E8D7),
    secondary = Color(0xFFE3BE93),
    onSecondary = Color(0xFF452A0B),
    secondaryContainer = Color(0xFF633F15),
    onSecondaryContainer = Color(0xFFF6DEC1),
    background = Color(0xFF111411),
    onBackground = Color(0xFFE3E3DC),
    surface = Color(0xFF171A17),
    onSurface = Color(0xFFE3E3DC),
    onSurfaceVariant = Color(0xFFC1C8BC),
    outline = Color(0xFF8B9388),
)

@Composable
fun SlateTrackerTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = LightScheme,
        content = content,
    )
}
