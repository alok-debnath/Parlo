package io.github.alokdebnath.parlo.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import androidx.navigation3.ui.NavDisplay

/**
 * How screens move. Opening a screen pushes it in from the right while the old one drifts a
 * little to the left behind it, as on iOS; going back (including the predictive back gesture)
 * reverses that. Switching tabs is a quick cross-fade, because tabs are siblings, not a stack.
 */
internal object ScreenTransitions {
    private val slide = spring<IntOffset>(dampingRatio = 1f, stiffness = 420f)

    val push: ContentTransform =
        (slideInHorizontally(slide) { it } + fadeIn(tween(120))) togetherWith
            (slideOutHorizontally(slide) { -it / 4 } + fadeOut(tween(300), targetAlpha = 0.6f))

    /** The leaving screen stays on top while it slides away. */
    val pop: ContentTransform = ContentTransform(
        targetContentEnter = slideInHorizontally(slide) { -it / 4 } + fadeIn(tween(200), initialAlpha = 0.6f),
        initialContentExit = slideOutHorizontally(slide) { it },
        targetContentZIndex = -1f,
    )

    private val fade: ContentTransform =
        (fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.985f)) togetherWith fadeOut(tween(120))

    /**
     * Metadata for the tab screens: switching tabs cross-fades. Going back to a tab from a
     * screen opened on top of it still uses [pop].
     */
    val tab: Map<String, Any> = NavDisplay.transitionSpec { fade }
}
