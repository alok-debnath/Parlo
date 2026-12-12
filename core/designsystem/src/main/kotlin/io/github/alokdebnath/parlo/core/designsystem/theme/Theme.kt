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
import io.github.alokdebnath.parlo.core.model.DarkMode
import io.github.alokdebnath.parlo.core.model.ThemeStyle

/**
 * Parlo's theme: Geist for text, and the device's Material You colours (the system's own palette
 * style, tonal or expressive, comes with them), or Parlo's muted palette where those aren't
 * available or the user prefers it.
 */
@Composable
fun ParloTheme(
    style: ThemeStyle = ThemeStyle.Adaptive,
    darkMode: DarkMode = DarkMode.System,
    content: @Composable () -> Unit,
) {
    val dark = when (darkMode) {
        DarkMode.System -> isSystemInDarkTheme()
        DarkMode.Light -> false
        DarkMode.Dark -> true
    }
    val adaptive = style == ThemeStyle.Adaptive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val base = if (dark) ParloDark else ParloLight
    val colorScheme = if (adaptive) {
        val device = if (dark) {
            dynamicDarkColorScheme(LocalContext.current)
        } else {
            dynamicLightColorScheme(LocalContext.current)
        }
        // Only the accents come from the device; pages, cards and text keep Parlo's neutral
        // greys, so the app stays calm whatever the wallpaper.
        base.copy(
            primary = device.primary,
            onPrimary = device.onPrimary,
            primaryContainer = device.primaryContainer,
            onPrimaryContainer = device.onPrimaryContainer,
            inversePrimary = device.inversePrimary,
            surfaceTint = device.surfaceTint,
        )
    } else {
        base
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
