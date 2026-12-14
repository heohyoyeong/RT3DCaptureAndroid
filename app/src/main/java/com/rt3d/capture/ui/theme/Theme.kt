package com.rt3d.capture.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0A0D12)
val SurfaceDark = Color(0xFF131922)
val SurfaceVariantDark = Color(0xFF1C2532)
val AccentTeal = Color(0xFF00D4AA)
val RecordRed = Color(0xFFFF3B5C)
val WarningAmber = Color(0xFFFFB020)
val TextPrimary = Color(0xFFF2F5F9)
val TextSecondary = Color(0xFF9AA5B5)

private val DarkColorScheme = darkColorScheme(
    primary = AccentTeal,
    onPrimary = Color(0xFF00201A),
    secondary = Color(0xFF4BA3FF),
    onSecondary = Color(0xFF001B38),
    tertiary = WarningAmber,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondary,
    error = RecordRed,
    onError = Color.White
)

@Composable
fun RT3DCaptureTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}
