package com.smlist.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Monochrome design tokens from docs/DESIGN.md and docs/LOGO.md. No colour anywhere.
object SmsListColors {
    val Ink = Color(0xFF111111)
    val Paper = Color(0xFFF2F2F2)
    val White = Color(0xFFFFFFFF)
    val LightCanvas = Color(0xFFF7F7F7)
    val LightAccentTint = Color(0xFFF0F0F0)
    val LightSecondaryText = Color(0xFF555555)
    val LightOutline = Color(0xFFD8D8D8)

    val DarkBackground = Color(0xFF131313)
    val DarkSurface = Color(0xFF1F1F1F)
    val DarkSurfaceVariant = Color(0xFF2A2A2A)
    val DarkSecondaryText = Color(0xFFB0B0B0)
    val DarkOutline = Color(0xFF383838)
}

private val LightColorScheme = lightColorScheme(
    primary = SmsListColors.Ink,
    onPrimary = SmsListColors.White,
    secondary = SmsListColors.Ink,
    onSecondary = SmsListColors.White,
    background = SmsListColors.LightCanvas,
    onBackground = SmsListColors.Ink,
    surface = SmsListColors.White,
    onSurface = SmsListColors.Ink,
    surfaceVariant = SmsListColors.LightAccentTint,
    onSurfaceVariant = SmsListColors.LightSecondaryText,
    outline = SmsListColors.LightOutline,
    error = SmsListColors.Ink,
    onError = SmsListColors.White,
)

private val DarkColorScheme = darkColorScheme(
    primary = SmsListColors.Paper,
    onPrimary = SmsListColors.Ink,
    secondary = SmsListColors.Paper,
    onSecondary = SmsListColors.Ink,
    background = SmsListColors.DarkBackground,
    onBackground = SmsListColors.Paper,
    surface = SmsListColors.DarkSurface,
    onSurface = SmsListColors.Paper,
    surfaceVariant = SmsListColors.DarkSurfaceVariant,
    onSurfaceVariant = SmsListColors.DarkSecondaryText,
    outline = SmsListColors.DarkOutline,
    error = SmsListColors.Paper,
    onError = SmsListColors.Ink,
)

@Composable
fun SmsListTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        content = content,
    )
}
