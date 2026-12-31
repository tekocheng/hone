package com.dev.togi.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

// Sumi-jade palette (WCAG AA verified >= 6.74:1 buttons, >= 8.12:1 muted copy).
private val TogiLightColors = lightColorScheme(
    primary = Color(0xFF1B6660),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2EBE8),
    onPrimaryContainer = Color(0xFF0C2B28),
    secondary = Color(0xFF435855),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF3F5F2),
    onBackground = Color(0xFF111513),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111513),
    surfaceVariant = Color(0xFFE5EAE6),
    onSurfaceVariant = Color(0xFF47524E),
    surfaceContainerHigh = Color(0xFFEAEEEC),
    outline = Color(0xFF687570),
    outlineVariant = Color(0xFFD1D8D4),
    error = Color(0xFFB53D32),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DDD9),
    onErrorContainer = Color(0xFF41120E),
)

private val TogiDarkColors = darkColorScheme(
    primary = Color(0xFF74CBC3),
    onPrimary = Color(0xFF0B1615),
    primaryContainer = Color(0xFF193E3B),
    onPrimaryContainer = Color(0xFFCDEBE8),
    secondary = Color(0xFFA6BCB9),
    onSecondary = Color(0xFF12201E),
    background = Color(0xFF0E1110),
    onBackground = Color(0xFFEEF1EE),
    surface = Color(0xFF161A19),
    onSurface = Color(0xFFEEF1EE),
    surfaceVariant = Color(0xFF212826),
    onSurfaceVariant = Color(0xFFA9B5B0),
    surfaceContainerHigh = Color(0xFF1F2523),
    outline = Color(0xFF7B8A84),
    outlineVariant = Color(0xFF2D3633),
    error = Color(0xFFF0B4AE),
    onError = Color(0xFF5D1812),
    errorContainer = Color(0xFF531E1A),
    onErrorContainer = Color(0xFFF9DDD9),
)

private val TogiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun TogiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> TogiDarkColors
        else -> TogiLightColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = TogiShapes,
        content = content,
    )
}
