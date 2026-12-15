package com.rt3d.capture.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF060A10)
val SurfaceDark = Color(0xFF0E1520)
val SurfaceElevated = Color(0xFF151F2E)
val SurfaceVariantDark = Color(0xFF1A2638)
val GlassDark = Color(0xCC0A111A)
val GlassBorder = Color(0x26FFFFFF)

val AccentTeal = Color(0xFF00E5B8)
val AccentCyan = Color(0xFF38BDF8)
val RecordRed = Color(0xFFFF3B5C)
val WarningAmber = Color(0xFFFFB020)
val AxisXColor = Color(0xFFFF6B81)
val AxisYColor = Color(0xFF00E5B8)
val AxisZColor = Color(0xFF38BDF8)

val TextPrimary = Color(0xFFF3F7FC)
val TextSecondary = Color(0xFF8FA0B5)

private val DarkColorScheme = darkColorScheme(
    primary = AccentTeal,
    onPrimary = Color(0xFF00211A),
    primaryContainer = Color(0xFF0A332C),
    onPrimaryContainer = AccentTeal,
    secondary = AccentCyan,
    onSecondary = Color(0xFF001E30),
    secondaryContainer = Color(0xFF0E293D),
    onSecondaryContainer = AccentCyan,
    tertiary = WarningAmber,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondary,
    outline = Color(0xFF28364A),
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
