package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource

/**
 * Frosted glass: content marked with [glassSource] shows through, blurred, behind anything drawn
 * with [glass]. Screens get the shared state from [LocalGlassState].
 */
val LocalGlassState = staticCompositionLocalOf<HazeState?> { null }

/** Marks content that glass surfaces blur. */
@Composable
fun Modifier.glassSource(): Modifier = LocalGlassState.current?.let { hazeSource(it) } ?: this

/** Draws this surface as frosted glass over [glassSource] content. */
@Composable
fun Modifier.glass(): Modifier {
    val state = LocalGlassState.current ?: return this
    val tint = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    val style = remember(tint) {
        HazeBlurStyle {
            blurRadius(24.dp)
            colorEffects(listOf(HazeColorEffect.tint(tint)))
        }
    }
    return hazeBlur(input = HazeInput.Sources(state), style = style)
}
