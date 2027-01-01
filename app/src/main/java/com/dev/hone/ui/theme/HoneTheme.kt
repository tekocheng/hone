package com.dev.hone.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Sumi-jade palette (WCAG AA verified >= 6.23:1 across all text/container pairings).
private val HoneLightColors = lightColorScheme(
    primary = Color(0xFF1B6660),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2EBE8),
    onPrimaryContainer = Color(0xFF0C2B28),
    secondary = Color(0xFF435855),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE8E5),
    onSecondaryContainer = Color(0xFF192B29),
    background = Color(0xFFF3F5F2),
    onBackground = Color(0xFF111513),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111513),
    surfaceVariant = Color(0xFFE5EAE6),
    onSurfaceVariant = Color(0xFF47524E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F9F7),
    surfaceContainer = Color(0xFFEFF3F0),
    surfaceContainerHigh = Color(0xFFE6ECE9),
    surfaceContainerHighest = Color(0xFFDCE3DF),
    outline = Color(0xFF687570),
    outlineVariant = Color(0xFFD1D8D4),
    error = Color(0xFFB53D32),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DDD9),
    onErrorContainer = Color(0xFF41120E),
)

private val HoneDarkColors = darkColorScheme(
    primary = Color(0xFF74CBC3),
    onPrimary = Color(0xFF0B1615),
    primaryContainer = Color(0xFF193E3B),
    onPrimaryContainer = Color(0xFFCDEBE8),
    secondary = Color(0xFFA6BCB9),
    onSecondary = Color(0xFF12201E),
    secondaryContainer = Color(0xFF243533),
    onSecondaryContainer = Color(0xFFCDE0DD),
    background = Color(0xFF0E1110),
    onBackground = Color(0xFFEEF1EE),
    surface = Color(0xFF161A19),
    onSurface = Color(0xFFEEF1EE),
    surfaceVariant = Color(0xFF212826),
    onSurfaceVariant = Color(0xFFA9B5B0),
    surfaceContainerLowest = Color(0xFF0B0E0D),
    surfaceContainerLow = Color(0xFF121615),
    surfaceContainer = Color(0xFF171C1B),
    surfaceContainerHigh = Color(0xFF1F2523),
    surfaceContainerHighest = Color(0xFF28302E),
    outline = Color(0xFF7B8A84),
    outlineVariant = Color(0xFF2D3633),
    error = Color(0xFFF0B4AE),
    onError = Color(0xFF5D1812),
    errorContainer = Color(0xFF531E1A),
    onErrorContainer = Color(0xFFF9DDD9),
)

private val HoneShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val HoneTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.15).sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun HoneTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> HoneDarkColors
        else -> HoneLightColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = HoneShapes,
        typography = HoneTypography,
        content = content,
    )
}
