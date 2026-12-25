package com.pocketspace.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val EmeraldPrimary = Color(0xFF057A55)
val EmeraldDark = Color(0xFF22C55E)
val SlateCanvasLight = Color(0xFFF4F5F7)
val SlateSurfaceLight = Color(0xFFFFFFFF)
val SlateCanvasDark = Color(0xFF0D1117)
val SlateSurfaceDark = Color(0xFF161B22)

private val LightColors = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    secondary = Color(0xFF0F766E),
    background = SlateCanvasLight,
    onBackground = Color(0xFF111827),
    surface = SlateSurfaceLight,
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFEFF1F4),
    onSurfaceVariant = Color(0xFF4B5563),
    outline = Color(0xFFE5E7EB)
)

private val DarkColors = darkColorScheme(
    primary = EmeraldDark,
    onPrimary = Color(0xFF052E16),
    secondary = Color(0xFF14B8A6),
    background = SlateCanvasDark,
    onBackground = Color(0xFFF1F5F9),
    surface = SlateSurfaceDark,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF21262D),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF30363D)
)

@Composable
fun PocketSpaceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
