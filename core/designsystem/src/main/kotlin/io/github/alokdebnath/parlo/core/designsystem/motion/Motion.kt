package io.github.alokdebnath.parlo.core.designsystem.motion

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset

/**
 * Parlo's motion: springs everywhere, so movement keeps its momentum and settles naturally
 * instead of following fixed curves.
 */
object ParloMotion {
    /** Most UI movement: quick, with the slightest settle. */
    fun <T> standard(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.85f, stiffness = 500f)

    /** Things that should feel alive, such as a selected tab's pill or a pressed button. */
    fun <T> bouncy(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)

    /** Presses: firm, with almost no overshoot on release. */
    fun <T> press(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.8f, stiffness = 800f)

    /** Large surfaces such as whole screens. */
    fun <T> gentle(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 300f)

    val screen: FiniteAnimationSpec<IntOffset> = spring(dampingRatio = 1f, stiffness = 380f)
}

/** How far each kind of control shrinks while pressed, so like controls feel alike. */
@Suppress("ktlint:standard:property-naming")
object PressScale {
    /** Round icon buttons and other small hit targets. */
    const val Icon = 0.88f

    /** Pill buttons and tab items. */
    const val Button = 0.94f

    /** Tiles and square keys. */
    const val Tile = 0.92f

    /** Rows and anything that fills the width: barely moves. */
    const val Row = 0.985f

    /** Everything else. */
    const val Default = 0.97f
}

/** Haptic feedback with names for what happened, mapped to the best constant per Android version. */
@Immutable
class Haptics internal constructor(private val view: View) {
    /** A light tap: buttons, rows, keys. */
    fun tap() = perform(HapticFeedbackConstants.VIRTUAL_KEY)

    /** A selection moved: tabs, segments, a slider passing a step. */
    fun tick() = perform(
        if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.R
        ) {
            HapticFeedbackConstants.SEGMENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        },
    )

    /** A switch turned on or off. */
    fun toggle(on: Boolean) = perform(
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                if (on) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF

            else -> HapticFeedbackConstants.CLOCK_TICK
        },
    )

    /** Something completed: a call answered, an item saved. */
    fun confirm() = perform(
        if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.R
        ) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        },
    )

    /** Something refused or ended: a call declined, a destructive action. */
    fun reject() = perform(
        if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.R
        ) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        },
    )

    fun longPress() = perform(HapticFeedbackConstants.LONG_PRESS)

    /** A drag crossed a threshold, such as swipe-to-answer or a swipe action. */
    fun threshold() = perform(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        },
    )

    private fun perform(constant: Int) {
        view.performHapticFeedback(constant)
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}

/**
 * A tappable surface with Parlo's feedback: it presses in a little on touch and springs back,
 * with a light haptic on tap and a stronger one on long press. There is no Material ripple: it
 * fills the element's whole rectangle and spills past rounded shapes. [highlight] adds a soft
 * tint instead, for rows inside a card, where the card's rounded clip contains it.
 * [interactionSource] lets a control draw its own pressed look.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.pressable(
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    pressedScale: Float = PressScale.Default,
    haptic: Boolean = true,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    highlight: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
): Modifier {
    if (onClick == null && onLongClick == null) return this
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = ParloMotion.press(),
        label = "press",
    )
    val tint = MaterialTheme.colorScheme.onSurface
    val tintAlpha by animateFloatAsState(
        targetValue = if (highlight && pressed && enabled) 0.08f else 0f,
        animationSpec = ParloMotion.press(),
        label = "press tint",
    )
    val haptics = rememberHaptics()
    return this
        // The tint fills the full, unscaled area, so it meets the clip the caller set (a segment of
        // a pill, a card row) edge to edge; only the content inside shrinks on press.
        .drawWithContent {
            if (tintAlpha > 0f) drawRect(tint.copy(alpha = tintAlpha))
            drawContent()
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            role = role,
            onClickLabel = onClickLabel,
            onLongClickLabel = onLongClickLabel,
            onLongClick = onLongClick?.let { action ->
                {
                    if (haptic) haptics.longPress()
                    action()
                }
            },
            onClick = {
                if (haptic) haptics.tap()
                onClick?.invoke()
            },
        )
}
