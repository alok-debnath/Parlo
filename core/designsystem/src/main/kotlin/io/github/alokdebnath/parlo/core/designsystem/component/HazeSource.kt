package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * The content that frosted surfaces such as [ParloMenu] blur. Null when no screen marked its
 * content with [HazeSourceHost]; those surfaces then draw an opaque card.
 */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/**
 * Marks [content] as what pop-ups opened inside it blur behind themselves. Wrap a screen's root,
 * never a surface that draws the pop-up itself.
 */
@Composable
fun HazeSourceHost(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val state = rememberHazeState()
    CompositionLocalProvider(LocalHazeState provides state) {
        Box(modifier.hazeSource(state), content = content)
    }
}

/**
 * Provides a blur state without marking anything, for a root whose floating bars sit inside it:
 * mark only the content behind them with [frostSource], so a bar never blurs itself.
 */
@Composable
fun HazeStateHost(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val state = rememberHazeState()
    CompositionLocalProvider(LocalHazeState provides state) {
        Box(modifier, content = content)
    }
}

/** Marks this as what frosted surfaces under the nearest [HazeStateHost] blur. */
@Composable
fun Modifier.frostSource(): Modifier = LocalHazeState.current?.let { hazeSource(it) } ?: this

/**
 * A floating surface (a menu, the tab bar, a bottom bar): the screen behind it blurred under a
 * tint of [color], or [color] opaque when there is no [LocalHazeState], the phone can't blur
 * (before Android 12) or blur is off ([LocalBlurEnabled]). Turning blur on or off crossfades
 * between the two. The surface must not be inside the content marked with [frostSource].
 */
@Composable
fun rememberFrostedSurface(color: Color, surface: FrostedSurface = FrostedSurface.Popup): Modifier {
    val state = LocalHazeState.current
    if (state == null || !DeviceCanBlur) return Modifier.background(color)
    val frost = animateFrost()
    if (frost == 0f) return Modifier.background(color)
    val dark = color.luminance() < 0.5f
    val tint = color.copy(
        alpha = when (surface) {
            FrostedSurface.Popup -> if (dark) 0.7f else 0.78f
            FrostedSurface.Bar -> if (dark) 0.88f else 0.9f
        },
    )
    val style = remember(tint) {
        HazeBlurStyle {
            blurRadius(FROST_BLUR)
            noiseFactor(0f)
            colorEffects(listOf(HazeColorEffect.tint(tint)))
        }
    }
    // Half-resolution input: under a blur this strong and a tint this thick it looks the same,
    // and the tab bar is redrawn on every frame the page under it scrolls.
    return Modifier.hazeBlur(
        input = HazeInput.Sources(state),
        style = style,
        performanceMode = HazePerformanceMode.Performance,
    ).then(
        // While blur turns off (or on) the solid colour fades in over (or out from) the glass.
        if (frost < 1f) Modifier.background(color.copy(alpha = color.alpha * (1f - frost))) else Modifier,
    )
}

/**
 * How much of a frosted surface's own colour covers the blur. A pop-up floats over content, so
 * more shows through; a bar often sits over empty page, where a thin tint would read as a black
 * hole, so it keeps most of its colour and only a hint of what scrolls under it.
 */
enum class FrostedSurface { Popup, Bar }

private val FROST_BLUR = 28.dp
