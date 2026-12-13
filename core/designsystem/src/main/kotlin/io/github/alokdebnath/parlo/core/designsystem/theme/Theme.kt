package io.github.alokdebnath.parlo.core.designsystem.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.alokdebnath.parlo.core.designsystem.component.EdgeColors
import io.github.alokdebnath.parlo.core.designsystem.component.LocalEdgeColors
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
    // The system bars' icons follow Parlo's own light or dark choice, not the system's, so they
    // stay visible when the app is set to Light on a dark phone (or the other way round).
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(
        LocalParloTypography provides ParloExtraTypography(),
        LocalEdgeColors provides if (dark) EdgeColors.Dark else EdgeColors.Light,
    ) {
        MaterialTheme(
            colorScheme = animated(colorScheme),
            typography = ParloMaterialTypography,
            shapes = ParloShapes,
            content = content,
        )
    }
}

/**
 * The scheme with every colour gliding to its new value, so switching light and dark or the
 * accent source fades the whole app instead of snapping it.
 */
@Composable
private fun animated(target: ColorScheme): ColorScheme {
    // Short on purpose: light and dark colours cross a low-contrast middle on the way, so the
    // switch should pass through it quickly rather than linger.
    @Composable
    fun Color.glide(label: String): Color = animateColorAsState(this, tween(THEME_FADE_MILLIS), label = label).value
    return target.copy(
        primary = target.primary.glide("primary"),
        onPrimary = target.onPrimary.glide("onPrimary"),
        primaryContainer = target.primaryContainer.glide("primaryContainer"),
        onPrimaryContainer = target.onPrimaryContainer.glide("onPrimaryContainer"),
        inversePrimary = target.inversePrimary.glide("inversePrimary"),
        secondary = target.secondary.glide("secondary"),
        onSecondary = target.onSecondary.glide("onSecondary"),
        secondaryContainer = target.secondaryContainer.glide("secondaryContainer"),
        onSecondaryContainer = target.onSecondaryContainer.glide("onSecondaryContainer"),
        background = target.background.glide("background"),
        onBackground = target.onBackground.glide("onBackground"),
        surface = target.surface.glide("surface"),
        onSurface = target.onSurface.glide("onSurface"),
        surfaceVariant = target.surfaceVariant.glide("surfaceVariant"),
        onSurfaceVariant = target.onSurfaceVariant.glide("onSurfaceVariant"),
        surfaceContainerLowest = target.surfaceContainerLowest.glide("surfaceContainerLowest"),
        surfaceContainerLow = target.surfaceContainerLow.glide("surfaceContainerLow"),
        surfaceContainer = target.surfaceContainer.glide("surfaceContainer"),
        surfaceContainerHigh = target.surfaceContainerHigh.glide("surfaceContainerHigh"),
        surfaceContainerHighest = target.surfaceContainerHighest.glide("surfaceContainerHighest"),
        inverseSurface = target.inverseSurface.glide("inverseSurface"),
        inverseOnSurface = target.inverseOnSurface.glide("inverseOnSurface"),
        outline = target.outline.glide("outline"),
        outlineVariant = target.outlineVariant.glide("outlineVariant"),
        error = target.error.glide("error"),
        onError = target.onError.glide("onError"),
        errorContainer = target.errorContainer.glide("errorContainer"),
        onErrorContainer = target.onErrorContainer.glide("onErrorContainer"),
        tertiary = target.tertiary.glide("tertiary"),
        onTertiary = target.onTertiary.glide("onTertiary"),
        tertiaryContainer = target.tertiaryContainer.glide("tertiaryContainer"),
        onTertiaryContainer = target.onTertiaryContainer.glide("onTertiaryContainer"),
        surfaceBright = target.surfaceBright.glide("surfaceBright"),
        surfaceDim = target.surfaceDim.glide("surfaceDim"),
        surfaceTint = target.surfaceTint.glide("surfaceTint"),
        scrim = target.scrim.glide("scrim"),
    )
}

private const val THEME_FADE_MILLIS = 220

/** Parlo's own additions to the theme, next to `MaterialTheme`. */
object ParloThemeExtras {
    val typography: ParloExtraTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalParloTypography.current
}

private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}
