package com.brow.browser.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================================================================
// Flagship Carbon-Obsidian OLED Neutral System (Apple / Linear / Arc inspired)
// ============================================================================
val BgObsidian = Color(0xFF09090B)            // Deep OLED carbon canvas
val SurfaceSlate = Color(0xFF111114)          // Primary chrome, sheets & dialogs
val SurfaceElevated = Color(0xFF18181D)       // Elevated cards, inputs & controls
val SurfaceHover = Color(0xFF22222A)          // Pressed / interactive container fill
val SurfaceBorder = Color(0xFF272730)         // Precision 1dp hairline border
val SurfaceBorderSubtle = Color(0xFF1E1E26)   // Ultra-quiet divider / card hairline

// Overlay Scrims — unified translucent blacks for media & sheets
val ScrimLight = Color(0x66000000)            // 40%
val ScrimMedium = Color(0xA6000000)           // 65%
val ScrimHeavy = Color(0xD9000000)            // 85%

// ============================================================================
// Semantic Accents — distinct, high-signal, never collided
// ============================================================================
val AccentPrimary = Color(0xFF4F8CFF)         // Refined Sapphire Blue (focus, active links, info)
val AccentGreen = Color(0xFF10B981)           // Emerald (VPN protected, verified, active media)
val AccentGold = Color(0xFFF59E0B)            // Warm Amber (saved star, pinned-on-open, archive)
val AccentRed = Color(0xFFEF4444)             // Crimson (destructive, errors, muted indicator)
val AccentOrange = Color(0xFFF97316)          // Vibrant Tangerine (trim/export modification signal)
val AccentCyan = Color(0xFF22D3EE)            // Crisp Cyan (stream/HLS & audio accent)

// ============================================================================
// Crisp WCAG-AA Typography Hierarchy
// ============================================================================
val TextPrimary = Color(0xFFF4F4F6)           // High-contrast soft white
val TextSecondary = Color(0xFFA1A1AC)         // Calm zinc metadata
val TextTertiary = Color(0xFF7E7E8B)          // Legible subtle hints (≥4.5:1 on BgObsidian/Slate)

// ============================================================================
// Standardized Spacing & Radii Tokens
// ============================================================================
object BrowSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
}

object BrowRadius {
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val sheet = 24.dp
}

val BrowShapes = Shapes(
    extraSmall = RoundedCornerShape(BrowRadius.sm),
    small = RoundedCornerShape(BrowRadius.sm),
    medium = RoundedCornerShape(BrowRadius.md),
    large = RoundedCornerShape(BrowRadius.lg),
    extraLarge = RoundedCornerShape(BrowRadius.xl)
)

val PillShape = CircleShape

private val BrowDarkColors = darkColorScheme(
    primary = AccentPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1A2942),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = SurfaceElevated,
    onSecondary = TextPrimary,
    secondaryContainer = SurfaceHover,
    onSecondaryContainer = TextPrimary,
    tertiary = AccentGreen,
    onTertiary = BgObsidian,
    tertiaryContainer = Color(0xFF0E2C23),
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = BgObsidian,
    onBackground = TextPrimary,
    surface = SurfaceSlate,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = BgObsidian,
    surfaceContainerLow = SurfaceSlate,
    surfaceContainer = SurfaceSlate,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceHover,
    outline = SurfaceBorder,
    outlineVariant = SurfaceBorderSubtle,
    error = AccentRed,
    onError = Color.White,
    errorContainer = Color(0xFF3B1518),
    onErrorContainer = Color(0xFFFECACA),
    scrim = ScrimMedium
)

// Never hardcode `color` in Typography TextStyles — leave it Color.Unspecified so
// Material 3's LocalContentColor (from Surface, Button, Tab, Dialog, etc.) always flows through.
private val BrowTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp
    )
)

@Composable
fun BrowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BrowDarkColors,
        typography = BrowTypography,
        shapes = BrowShapes,
        content = content
    )
}
