package io.github.alokdebnath.parlo.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import io.github.alokdebnath.parlo.core.designsystem.motion.LocalScreenVisibility

/**
 * How screens move: Android's own page transition, with the values its framework uses
 * (`activity_open_*` and `activity_close_*` in Android 15). Opening a screen slides it 96dp in
 * from the right while it fades in over the first frames; the screen beneath slides 96dp left
 * and stays solid. Going back with a button reverses it: the screen left slides 96dp right on
 * top and fades out quickly, uncovering the one beneath as it slides back into place. Both run
 * 450 ms on Material's emphasized curve. The back gesture moves the screens itself, as Android
 * does between activities (see [CrossActivityBack]). Every screen draws its own opaque
 * background, so only the moment of fading ever shows one through the other. Switching tabs is
 * a quick cross-fade, because tabs are siblings, not a stack.
 */
internal object ScreenTransitions {
    /** How far the screens slide; turn it into pixels with the screen's density. */
    val SHIFT = 96.dp

    private val slide = tween<IntOffset>(DURATION, easing = CrossActivityBackMotion.emphasizedEasing)

    /** Opening a screen; [shift] is [SHIFT] in pixels. */
    fun push(shift: Int): ContentTransform = (
        slideInHorizontally(slide) { shift } +
            fadeIn(tween(FADE, delayMillis = OPEN_FADE_DELAY, easing = LinearEasing))
        ) togetherWith slideOutHorizontally(slide) { -shift }

    /** Going back with a button: the screen left stays on top while it fades away. */
    fun pop(shift: Int): ContentTransform = ContentTransform(
        targetContentEnter = slideInHorizontally(slide) { -shift },
        initialContentExit = slideOutHorizontally(slide) { shift } +
            fadeOut(tween(FADE, delayMillis = CLOSE_FADE_DELAY, easing = LinearEasing)),
        targetContentZIndex = -1f,
    )

    /**
     * How things floating over a tab screen, such as the tab bar, leave when a screen opens on
     * top: they move and fade with the tab screen, so they are covered as it is.
     */
    fun leaveWithPage(shift: Int): ExitTransition = slideOutHorizontally(slide) { -shift } +
        fadeOut(tween(FADE, delayMillis = OPEN_FADE_DELAY, easing = LinearEasing))

    /** How they come back when a button goes back to the tab screen: uncovered with it. */
    fun returnWithPage(shift: Int): EnterTransition = slideInHorizontally(slide) { -shift } +
        fadeIn(tween(FADE, delayMillis = CLOSE_FADE_DELAY, easing = LinearEasing))

    /**
     * Going back with the back gesture: by the time the back stack pops, the gesture has already
     * moved both screens (see [CrossActivityBack]), so the screen returned to just appears where
     * it already is, and the one left stays until it has faded out under the gesture's own motion.
     */
    val afterGesture: ContentTransform = ContentTransform(
        targetContentEnter = EnterTransition.None,
        initialContentExit = fadeOut(snap(delayMillis = GESTURE_EXIT_DELAY)),
    )

    private val fade: ContentTransform =
        fadeIn(tween(200, easing = LinearEasing)) togetherWith fadeOut(tween(120, easing = LinearEasing))

    /**
     * Metadata for the tab screens: switching tabs cross-fades. Going back to a tab from a
     * screen opened on top of it still uses [pop].
     */
    val tab: Map<String, Any> = NavDisplay.transitionSpec { fade }
}

private const val DURATION = 450

/** The fade of the screen that opens or closes, and when it starts, as Android has them. */
private const val FADE = 83
private const val OPEN_FADE_DELAY = 50
private const val CLOSE_FADE_DELAY = 35

/**
 * How long the screen a gesture leaves stays drawn after the pop: past the point where the
 * gesture has faded it out, with a few frames to spare. It fades as the release's fraction goes
 * from 0 to 0.2, and the release is paced by an accelerate-decelerate curve
 * (CrossActivityBackMotion.postCommitEasing), so that is 0.295 of its 450 ms: about 133 ms.
 */
private const val GESTURE_EXIT_DELAY = 200

/**
 * Draws every screen on an opaque background. During a back gesture it also moves the two
 * screens [back] is moving as rounded cards, and dims the one returned to.
 */
@Composable
internal fun <T : Any> rememberScreenCardDecorator(back: CrossActivityBack): NavEntryDecorator<T> = remember(back) {
    NavEntryDecorator(
        decorate = { entry ->
            val key = entry.contentKey
            val screenScope = LocalNavAnimatedContentScope.current
            val background = MaterialTheme.colorScheme.background
            // The system dims the screen returned to more in the dark, where a light dim wouldn't show.
            val scrim = if (background.luminance() < 0.5f) DARK_SCRIM else LIGHT_SCRIM
            // The screen beneath shows through while a gesture moves it, but isn't there yet: no
            // touches reach it, and TalkBack doesn't read it.
            val onlyShown = back.shows(key)
            Box(
                Modifier
                    .fillMaxSize()
                    // The dimming covers the whole screen, around the shrunken card too, and is
                    // drawn over the screen returned to, so the screen being left stays bright.
                    .drawWithContent {
                        drawContent()
                        if (key == back.enteringKey) {
                            val frame = back.frame(size, this)
                            if (frame != null) drawRect(Color.Black, alpha = scrim * frame.scrim)
                        }
                    },
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        // Read while drawing, so a moving screen doesn't recompose every frame.
                        .graphicsLayer {
                            val frame = if (key == back.closingKey || key == back.enteringKey) {
                                back.frame(size, this)
                            } else {
                                null
                            }
                            val closing = key == back.closingKey
                            val rect = if (closing) frame?.closing else frame?.entering
                            if (frame != null && rect != null && size.width > 0f) {
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = rect.width / size.width
                                scaleY = scaleX
                                translationX = rect.left
                                translationY = rect.top
                                alpha = if (closing) frame.closingAlpha else 1f
                                clip = true
                                shape = back.cornerShape
                            } else {
                                clip = false
                                shape = RectangleShape
                            }
                        }
                        .background(background)
                        .then(if (onlyShown) Modifier.clearAndSetSemantics {} else Modifier),
                ) {
                    // Shared elements stay put while a gesture moves the screens: Android's own back
                    // gesture slides whole screens, and a piece flying between them would leave
                    // the card it is drawn on.
                    CompositionLocalProvider(
                        LocalScreenVisibility provides screenScope.takeUnless { back.moves(key) },
                    ) { entry.Content() }
                }
                if (onlyShown) Box(Modifier.matchParentSize().pointerInput(Unit) { swallowTouches() })
            }
        },
    )
}

/** Takes every touch, so none reaches what lies under it. */
private suspend fun PointerInputScope.swallowTouches() {
    awaitPointerEventScope {
        while (true) awaitPointerEvent().changes.forEach { it.consume() }
    }
}

private const val LIGHT_SCRIM = 0.2f
private const val DARK_SCRIM = 0.8f
