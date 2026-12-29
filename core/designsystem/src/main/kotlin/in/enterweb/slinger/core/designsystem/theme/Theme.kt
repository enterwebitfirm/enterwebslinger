package `in`.enterweb.slinger.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val NocDarkColorScheme = darkColorScheme(
    primary = StatusTelemetryCyan,
    onPrimary = Color(0xFF070B12),
    surface = NocSurface,
    onSurface = NocTextPrimary,
    background = Color(0xFF070B12),
    onBackground = NocTextPrimary,
    surfaceVariant = NocElevatedCard,
    onSurfaceVariant = NocTextSecondary,
    outline = NocHairlineBorder,
    error = StatusCriticalRed,
)

private val DaylightLightColorScheme = lightColorScheme(
    primary = DaylightTelemetryCyan,
    onPrimary = Color.White,
    surface = Color.White,
    onSurface = DaylightTextPrimary,
    background = DaylightBaseStart,
    onBackground = DaylightTextPrimary,
    surfaceVariant = DaylightBaseEnd,
    onSurfaceVariant = DaylightTextSecondary,
    outline = DaylightHairlineBorder,
    error = DaylightCriticalRed,
)

val LocalGlassBlurEnabled = staticCompositionLocalOf { true }
val LocalThemeMode = staticCompositionLocalOf { ThemeMode.DARK }

@Composable
fun SlingerTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    blurIntensity: GlassBlurIntensity = GlassBlurIntensity.FULL_GLASS,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (isDark) NocDarkColorScheme else DaylightLightColorScheme
    val glassColors = if (isDark) DarkGlassColors else LightGlassColors
    val blurEnabled = blurIntensity == GlassBlurIntensity.FULL_GLASS

    CompositionLocalProvider(
        LocalSlingerGlassColors provides glassColors,
        LocalGlassBlurEnabled provides blurEnabled,
        LocalThemeMode provides themeMode,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SlingerTypography,
            content = content,
        )
    }
}

@Composable
fun EnterwebSlingerTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    blurIntensity: GlassBlurIntensity = GlassBlurIntensity.FULL_GLASS,
    content: @Composable () -> Unit,
) {
    SlingerTheme(
        themeMode = themeMode,
        blurIntensity = blurIntensity,
        content = content
    )
}

