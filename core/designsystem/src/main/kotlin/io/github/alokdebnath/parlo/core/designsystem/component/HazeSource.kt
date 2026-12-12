package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import dev.chrisbanes.haze.HazeState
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
