package com.brow.browser.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Flagship Carbon-Obsidian OLED Neutral System (Apple / Linear / Arc inspired)
val BgObsidian = Color(0xFF09090B)       // Deep OLED carbon canvas
val SurfaceSlate = Color(0xFF111114)     // Primary chrome, sheets & containers
val SurfaceElevated = Color(0xFF18181D)  // Elevated cards, inputs & pills
val SurfaceHover = Color(0xFF222229)     // Subtle interactive surface
val SurfaceBorder = Color(0xFF26262E)    // Precision 1dp hairline border

// Semantic Accents — used sparingly for high-signal states only
val AccentPrimary = Color(0xFF4F8CFF)    // Refined Sapphire Blue (primary actions & focus)
val AccentGold = Color(0xFFF59E0B)       // Saved star & transitional progress
val AccentGreen = Color(0xFF10B981)      // Verified security (VPN Protected / BT Connected)
val AccentRed = Color(0xFFEF4444)        // Destructive actions & errors

// Backwards-compatible aliases mapped to the cohesive flagship palette
val AccentOrange = AccentPrimary
val AccentCyan = AccentPrimary

// Crisp Typography Hierarchy
val TextPrimary = Color(0xFFF4F4F6)      // High-contrast soft white
val TextSecondary = Color(0xFF9E9EA8)    // Calm zinc metadata
val TextTertiary = Color(0xFF6E6E7A)     // Subtle hints & placeholders

private val BrowDarkColors = darkColorScheme(
    primary = AccentPrimary,
    secondary = AccentPrimary,
    tertiary = AccentGreen,
    background = BgObsidian,
    surface = SurfaceSlate,
    surfaceVariant = SurfaceElevated,
    outline = SurfaceBorder,
    outlineVariant = SurfaceBorder,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    error = AccentRed
)

// Never hardcode `color` in Typography TextStyles — leave it Color.Unspecified so
// Material 3's LocalContentColor (from Surface, Button, Tab, Dialog, etc.) always flows through.
private val BrowTypography = Typography(
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.1.sp
    )
)

@Composable
fun BrowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BrowDarkColors,
        typography = BrowTypography,
        content = content
    )
}
