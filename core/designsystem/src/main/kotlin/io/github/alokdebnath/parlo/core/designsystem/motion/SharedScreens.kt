package io.github.alokdebnath.parlo.core.designsystem.motion

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale

/** The app's screen-to-screen shared transition scope; null where screens don't share elements. */
val LocalSharedScreens = compositionLocalOf<SharedTransitionScope?> { null }

/** The enter/exit scope of the screen this is drawn in; set by the app's navigation. */
val LocalScreenVisibility = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Lets this element fly to the element with the same [key] on the next screen (a caller's
 * picture from a call row to the call's details) instead of the two screens just sliding. The
 * bounds move and scale while the two versions cross-fade, so they may differ in size or style.
 * Does nothing where no shared scope is set up.
 */
@Composable
fun Modifier.sharedTextAcrossScreens(key: Any): Modifier {
    val shared = LocalSharedScreens.current ?: return this
    val visibility = LocalScreenVisibility.current ?: return this
    return with(shared) {
        this@sharedTextAcrossScreens.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = visibility,
            boundsTransform = ScreenBounds,
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Fit, Alignment.CenterStart),
        )
    }
}

/**
 * Like [sharedTextAcrossScreens] for a container whose two versions differ in shape and content
 * (a round search button that becomes the search field): the box itself resizes, clipped to
 * [shape], while what's inside cross-fades.
 */
@Composable
fun Modifier.sharedContainerAcrossScreens(key: Any, shape: Shape): Modifier {
    val shared = LocalSharedScreens.current ?: return this
    val visibility = LocalScreenVisibility.current ?: return this
    return with(shared) {
        this@sharedContainerAcrossScreens.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = visibility,
            boundsTransform = ScreenBounds,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

private val ScreenBounds = BoundsTransform { _, _ -> ParloMotion.standard() }

/** Keys for elements shared between screens. */
object SharedKeys {
    fun avatar(id: String) = "avatar:$id"

    const val SEARCH = "search"
}
