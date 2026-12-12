package io.github.alokdebnath.parlo.navigation

import androidx.activity.BackEventCompat
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import io.github.alokdebnath.parlo.core.designsystem.motion.LocalScreenVisibility

/**
 * How screens move: Android's own page transition. Opening a screen slides it in a short way
 * from the right as it fades in, while the old one slides a short way left and fades out; going
 * back (including the predictive back gesture) reverses it. Every screen draws its own opaque
 * background, so the two never show through each other. Switching tabs is a quick cross-fade,
 * because tabs are siblings, not a stack.
 */
internal object ScreenTransitions {
    private val easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    private val slide = tween<IntOffset>(DURATION, easing = easing)
    private fun fadeIn() = fadeIn(tween(DURATION / 2, delayMillis = DURATION / 6, easing = LinearEasing))
    private fun fadeOut() = fadeOut(tween(DURATION / 3, easing = LinearEasing))

    val push: ContentTransform =
        (slideInHorizontally(slide) { it / 10 } + fadeIn()) togetherWith
            (slideOutHorizontally(slide) { -it / 10 } + fadeOut())

    val pop: ContentTransform =
        (slideInHorizontally(slide) { -it / 10 } + fadeIn()) togetherWith
            (slideOutHorizontally(slide) { it / 10 } + fadeOut())

    /**
     * The predictive back gesture, as Android draws it between screens: while the finger moves,
     * the screen being left shrinks towards 90 % and drifts away from the edge it was swiped from,
     * a rounded card over the screen it returns to, which grows back into place. Letting go
     * finishes the motion and the card fades away; cancelling springs it back.
     */
    fun predictivePop(swipeEdge: Int): ContentTransform {
        // Swiping from the left edge pushes the card right, and from the right edge, left.
        val direction = if (swipeEdge == BackEventCompat.EDGE_RIGHT) -1 else 1
        val linear = tween<Float>(DURATION, easing = LinearEasing)
        val shift = tween<IntOffset>(DURATION, easing = LinearEasing)
        return ContentTransform(
            targetContentEnter = scaleIn(linear, initialScale = 0.95f) +
                fadeIn(tween(DURATION, easing = LinearEasing), initialAlpha = 0.6f),
            initialContentExit = scaleOut(linear, targetScale = 0.88f) +
                slideOutHorizontally(shift) { direction * it / 8 } +
                // Fades only in the last stretch, after the finger lets go.
                fadeOut(tween(DURATION / 4, delayMillis = DURATION * 3 / 4, easing = LinearEasing)),
            targetContentZIndex = -1f,
        )
    }

    private val fade: ContentTransform =
        fadeIn(tween(200, easing = LinearEasing)) togetherWith fadeOut(tween(120, easing = LinearEasing))

    /**
     * Metadata for the tab screens: switching tabs cross-fades. Going back to a tab from a
     * screen opened on top of it still uses [pop].
     */
    val tab: Map<String, Any> = NavDisplay.transitionSpec { fade }
}

private const val DURATION = 400

/**
 * Draws every screen on an opaque background, with corners that round while the screen moves,
 * so a screen shrinking under the back gesture reads as a card lifted off the one beneath.
 */
@Composable
internal fun <T : Any> rememberScreenCardDecorator(): NavEntryDecorator<T> = remember {
    NavEntryDecorator(
        decorate = { entry ->
            val screenScope = LocalNavAnimatedContentScope.current
            val transition = screenScope.transition
            val corner = transition.animateDp(
                transitionSpec = { tween(DURATION / 2, easing = LinearEasing) },
                label = "screen corner",
            ) { state -> if (state == EnterExitState.Visible) 0.dp else CARD_CORNER }
            val background = MaterialTheme.colorScheme.background
            Box(
                Modifier
                    .fillMaxSize()
                    // The corner is read while drawing, so a moving screen doesn't recompose
                    // every frame.
                    .graphicsLayer {
                        val radius = corner.value
                        clip = radius > 0.dp
                        shape = if (radius > 0.dp) RoundedCornerShape(radius) else RectangleShape
                    }
                    .background(background),
            ) {
                CompositionLocalProvider(LocalScreenVisibility provides screenScope) { entry.Content() }
            }
        },
    )
}

private val CARD_CORNER = 28.dp
