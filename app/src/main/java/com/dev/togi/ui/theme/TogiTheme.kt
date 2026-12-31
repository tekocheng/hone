package com.dev.togi.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Forged steel-teal accent (contrast verified >= 6.2:1 on buttons, >= 7.8:1 for muted body text).
private val TogiLightColors = lightColorScheme(
    primary = Color(0xFF1F6B66),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5EBE8),
    onPrimaryContainer = Color(0xFF0D2E2C),
    secondary = Color(0xFF4A5C5A),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF4F5F3),
    onBackground = Color(0xFF141715),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141715),
    surfaceVariant = Color(0xFFE7EAE6),
    onSurfaceVariant = Color(0xFF4A5450),
    surfaceContainerHigh = Color(0xFFECEFED),
    outline = Color(0xFF6B7772),
    outlineVariant = Color(0xFFD0D6D2),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val TogiDarkColors = darkColorScheme(
    primary = Color(0xFF6CC4BD),
    onPrimary = Color(0xFF0D1716),
    primaryContainer = Color(0xFF1D4340),
    onPrimaryContainer = Color(0xFFCDEBE8),
    secondary = Color(0xFFAABCB9),
    onSecondary = Color(0xFF13201F),
    background = Color(0xFF101211),
    onBackground = Color(0xFFECEFEB),
    surface = Color(0xFF181B19),
    onSurface = Color(0xFFECEFEB),
    surfaceVariant = Color(0xFF232826),
    onSurfaceVariant = Color(0xFFA7B3AE),
    surfaceContainerHigh = Color(0xFF212624),
    outline = Color(0xFF7B8883),
    outlineVariant = Color(0xFF313835),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF5A1D19),
    onErrorContainer = Color(0xFFF9DEDC),
)

@Composable
fun TogiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) TogiDarkColors else TogiLightColors,
        content = content,
    )
}
