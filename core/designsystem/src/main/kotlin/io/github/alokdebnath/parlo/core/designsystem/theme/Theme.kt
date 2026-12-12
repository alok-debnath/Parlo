package io.github.alokdebnath.parlo.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext

/** Which palette Parlo uses. */
enum class ThemeStyle {
    /** Monochrome with a red accent. */
    Classic,

    /** Colours taken from the wallpaper (Android 12+); falls back to Classic below that. */
    Adaptive,
}

/** Light, dark, or following the system. */
enum class DarkMode { System, Light, Dark }

/**
 * Parlo's theme: Geist for text, and either the monochrome Classic palette or wallpaper colours.
 */
@Composable
fun ParloTheme(
    style: ThemeStyle = ThemeStyle.Classic,
    darkMode: DarkMode = DarkMode.System,
    content: @Composable () -> Unit,
) {
    val dark = when (darkMode) {
        DarkMode.System -> isSystemInDarkTheme()
        DarkMode.Light -> false
        DarkMode.Dark -> true
    }
    val adaptive = style == ThemeStyle.Adaptive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        adaptive && dark -> dynamicDarkColorScheme(LocalContext.current)
        adaptive -> dynamicLightColorScheme(LocalContext.current)
        dark -> ClassicDark
        else -> ClassicLight
    }
    CompositionLocalProvider(LocalParloTypography provides ParloExtraTypography()) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ParloMaterialTypography,
            shapes = ParloShapes,
            content = content,
        )
    }
}

/** Parlo's own additions to the theme, next to `MaterialTheme`. */
object ParloThemeExtras {
    val typography: ParloExtraTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalParloTypography.current
}
