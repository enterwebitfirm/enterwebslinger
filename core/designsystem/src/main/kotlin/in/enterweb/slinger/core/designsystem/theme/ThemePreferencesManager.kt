package `in`.enterweb.slinger.core.designsystem.theme

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

enum class GlassBlurIntensity {
    FULL_GLASS,
    REDUCED_TRANSPARENCY
}

interface ThemePreferencesRepository {
    val themeMode: StateFlow<ThemeMode>
    val blurIntensity: StateFlow<GlassBlurIntensity>
    fun setThemeMode(mode: ThemeMode)
    fun setBlurIntensity(intensity: GlassBlurIntensity)
    fun toggleQuickTheme()
}

@Singleton
class ThemePreferencesManager @Inject constructor(
    @ApplicationContext private val context: Context
) : ThemePreferencesRepository {
    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences("slinger_theme_prefs", Context.MODE_PRIVATE)
    }

    private val _themeMode = MutableStateFlow(loadThemeMode())
    override val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _blurIntensity = MutableStateFlow(loadBlurIntensity())
    override val blurIntensity: StateFlow<GlassBlurIntensity> = _blurIntensity.asStateFlow()

    private fun loadThemeMode(): ThemeMode {
        val name = prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name)
        return try {
            ThemeMode.valueOf(name ?: ThemeMode.DARK.name)
        } catch (_: Exception) {
            ThemeMode.DARK
        }
    }

    private fun loadBlurIntensity(): GlassBlurIntensity {
        val name = prefs.getString(KEY_BLUR_INTENSITY, GlassBlurIntensity.FULL_GLASS.name)
        return try {
            GlassBlurIntensity.valueOf(name ?: GlassBlurIntensity.FULL_GLASS.name)
        } catch (_: Exception) {
            GlassBlurIntensity.FULL_GLASS
        }
    }

    override fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    override fun setBlurIntensity(intensity: GlassBlurIntensity) {
        prefs.edit().putString(KEY_BLUR_INTENSITY, intensity.name).apply()
        _blurIntensity.value = intensity
    }

    override fun toggleQuickTheme() {
        val current = _themeMode.value
        val next = when (current) {
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.SYSTEM -> ThemeMode.LIGHT
        }
        setThemeMode(next)
    }

    companion object {
        private const val KEY_THEME_MODE = "key_theme_mode"
        private const val KEY_BLUR_INTENSITY = "key_blur_intensity"
    }
}
