package `in`.enterweb.slinger.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// ==============================================================================
// Legacy Compatibility NOC Dark Mode Tokens
// ==============================================================================
val NocBase = Color(0xFF0B0F14)
val NocSurface = Color(0xFF111822)
val NocElevatedCard = Color(0xFF1A2332)
val NocHairlineBorder = Color(0xFF273449)
val NocTextPrimary = Color(0xFFF8FAFC)
val NocTextSecondary = Color(0xFF94A3B8)

// Status Semantics (NOC Dark — calibrated for >= 4.5:1 on dark cards)
val StatusTelemetryCyan = Color(0xFF00E5FF)
val StatusHealthyEmerald = Color(0xFF10B981)
val StatusWarningAmber = Color(0xFFF59E0B)
val StatusCriticalRed = Color(0xFFF87171)

// ==============================================================================
// Daylight White (Light Mode) Tokens (WCAG AA+ >= 4.5:1 on light glass/white)
// ==============================================================================
val DaylightBaseStart = Color(0xFFF4F7FB)
val DaylightBaseEnd = Color(0xFFE8EFF8)
val DaylightSurfaceGlass = Color(0xB8FFFFFF) // rgba(255, 255, 255, 0.72)
val DaylightSurfaceElevated = Color(0xE6FFFFFF) // rgba(255, 255, 255, 0.90)
val DaylightHairlineBorder = Color(0x240F172A) // rgba(15, 23, 42, 0.14) — crisp in sunlight
val DaylightSpecularBorder = Color(0x66FFFFFF) // soft outer white specular highlight
val DaylightTextPrimary = Color(0xFF0F172A)
val DaylightTextSecondary = Color(0xFF475569)
val DaylightTextMuted = Color(0xFF526074)

// Daylight Semantic Accents (WCAG AA+ >= 4.5:1 across white, light glass, bg, and 15% tinted badges)
val DaylightTelemetryCyan = Color(0xFF035F92) // 6.87:1 white, 5.94:1 bgEnd, 4.80:1 15% tint
val DaylightHealthyEmerald = Color(0xFF065F46) // 7.68:1 white, 6.64:1 bgEnd, 5.71:1 15% tint
val DaylightWarningAmber = Color(0xFF92400E) // 7.09:1 white, 6.12:1 bgEnd, 5.30:1 15% tint
val DaylightCriticalRed = Color(0xFFB91C1C) // 6.47:1 white, 5.59:1 bgEnd, 4.85:1 15% tint

// ==============================================================================
// Comprehensive Glassmorphism Color Palette System
// ==============================================================================
@Immutable
data class SlingerGlassColors(
    val isDark: Boolean,
    val backgroundStart: Color,
    val backgroundEnd: Color,
    val surfaceGlass: Color,
    val surfaceGlassElevated: Color,
    val borderSpecular: Color,
    val borderHairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentCyan: Color,
    val accentEmerald: Color,
    val accentAmber: Color,
    val accentRed: Color,
    val accentPurple: Color,
    val onAccent: Color,
    val onCritical: Color,
    val cardGradientStart: Color,
    val cardGradientEnd: Color,
    val glassGlow: Color,
)

val DarkGlassColors = SlingerGlassColors(
    isDark = true,
    backgroundStart = Color(0xFF070B12),
    backgroundEnd = Color(0xFF0D1522),
    surfaceGlass = Color(0xAD111927), // rgba(17, 25, 39, 0.68)
    surfaceGlassElevated = Color(0xC71A2332), // rgba(26, 35, 50, 0.78)
    borderSpecular = Color(0x1FFFFFFF), // rgba(255, 255, 255, 0.12)
    borderHairline = Color(0xFF273449),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFCBD5E1),
    textMuted = Color(0xFF94A3B8),
    accentCyan = Color(0xFF00E5FF),
    accentEmerald = Color(0xFF10B981),
    accentAmber = Color(0xFFF59E0B),
    accentRed = Color(0xFFF87171),
    accentPurple = Color(0xFFC084FC),
    onAccent = Color(0xFF070B12),
    onCritical = Color(0xFF070B12),
    cardGradientStart = Color(0xCC111927),
    cardGradientEnd = Color(0x990D1522),
    glassGlow = Color(0x1A00E5FF),
)

val LightGlassColors = SlingerGlassColors(
    isDark = false,
    backgroundStart = DaylightBaseStart,
    backgroundEnd = DaylightBaseEnd,
    surfaceGlass = DaylightSurfaceGlass,
    surfaceGlassElevated = DaylightSurfaceElevated,
    borderSpecular = DaylightSpecularBorder,
    borderHairline = DaylightHairlineBorder,
    textPrimary = DaylightTextPrimary,
    textSecondary = DaylightTextSecondary,
    textMuted = DaylightTextMuted,
    accentCyan = DaylightTelemetryCyan,
    accentEmerald = DaylightHealthyEmerald,
    accentAmber = DaylightWarningAmber,
    accentRed = DaylightCriticalRed,
    accentPurple = Color(0xFF6D28D9),
    onAccent = Color.White,
    onCritical = Color.White,
    cardGradientStart = Color(0xF2FFFFFF),
    cardGradientEnd = Color(0xD9EDF2F7),
    glassGlow = Color(0x1A0369A1),
)

val LocalSlingerGlassColors = staticCompositionLocalOf { DarkGlassColors }
