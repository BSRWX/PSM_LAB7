package com.example.lab7

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkPurpleColorScheme = darkColorScheme(
    primary = Color(0xFFBB86FC),
    onPrimary = Color(0xFF1F0042),
    primaryContainer = Color(0xFF4A148C),
    onPrimaryContainer = Color(0xFFF3E5F5),
    secondary = Color(0xFFCE93D8),
    onSecondary = Color(0xFF2D0A38),
    background = Color(0xFF0E0B16),
    onBackground = Color(0xFFF3E5F5),
    surface = Color(0xFF161124),
    onSurface = Color(0xFFF3E5F5),
    surfaceVariant = Color(0xFF241B38),
    onSurfaceVariant = Color(0xFFD1C4E9),
    outline = Color(0xFF7E57C2),
    error = Color(0xFFFF6E8D),
    onError = Color(0xFF3E0013)
)

@Composable
fun WeatherDarkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPurpleColorScheme,
        content = content
    )
}