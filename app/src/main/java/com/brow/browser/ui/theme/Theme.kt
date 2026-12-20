package com.brow.browser.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgObsidian = Color(0xFF0B0E14)
val SurfaceSlate = Color(0xFF151B26)
val SurfaceElevated = Color(0xFF1E2636)
val AccentOrange = Color(0xFFFF6B35)
val AccentCyan = Color(0xFF38BDF8)
val AccentGreen = Color(0xFF22C55E)
val AccentRed = Color(0xFFEF4444)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)

private val BrowDarkColors = darkColorScheme(
    primary = AccentOrange,
    secondary = AccentCyan,
    tertiary = AccentGreen,
    background = BgObsidian,
    surface = SurfaceSlate,
    surfaceVariant = SurfaceElevated,
    onPrimary = Color.White,
    onSecondary = BgObsidian,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    error = AccentRed
)

@Composable
fun BrowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BrowDarkColors,
        content = content
    )
}
