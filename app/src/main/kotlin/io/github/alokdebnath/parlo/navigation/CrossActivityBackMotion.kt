package io.github.alokdebnath.parlo.navigation

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/**
 * Where the two screens of a back gesture are drawn, frame by frame: the geometry of Android's own
 * animation between two activities (WindowManager Shell's `DefaultCrossActivityBackAnimation`), so
 * going back a page in Parlo moves exactly as it does between pages of the system's Settings.
 *
 * While the finger is down, the screen being left shrinks to [MAX_SCALE] about its centre and,
 * swiped from the left edge, slides over to sit a small margin inside the right edge; swiped from
 * the right edge it stays centred. It follows the finger up and down, never past that margin. The
 * screen it returns to starts a little way off to the left and shrinks in step, moving up and down
 * with it. Once the finger lets go, the screen being left slides off to the right as it fades out
 * quickly, and the one returned to grows back to fill the screen.
 */
internal object CrossActivityBackMotion {
    /** How small the screens get under the finger. */
    const val MAX_SCALE = 0.9f

    /** How long the screens take to settle once the finger lets go. */
    const val POST_COMMIT_MILLIS = 450

    /**
     * The pace of the animation after the finger lets go: Android runs it on a plain
     * `ValueAnimator`, whose default interpolator speeds up and then slows down. Its fraction is
     * the `time` [committed] takes.
     */
    val postCommitEasing: Easing = Easing { fraction -> (cos((fraction + 1f) * PI) / 2.0 + 0.5).toFloat() }

    /** Turns the gesture's progress into the screens' motion: decelerating, with a slight start. */
    val gestureEasing: Easing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)

    /**
     * The motion after the finger lets go: Material's emphasized curve, the two-part path Android
     * draws it with, rather than the single-curve approximation.
     */
    val emphasizedEasing: Easing = Easing { fraction ->
        if (fraction < EMPHASIZED_SPLIT_X) {
            EMPHASIZED_SPLIT_Y * emphasizedStart.transform(fraction / EMPHASIZED_SPLIT_X)
        } else {
            EMPHASIZED_SPLIT_Y + (1f - EMPHASIZED_SPLIT_Y) *
                emphasizedEnd.transform((fraction - EMPHASIZED_SPLIT_X) / (1f - EMPHASIZED_SPLIT_X))
        }
    }

    /**
     * The screens while the finger is down.
     *
     * @param progress the gesture's progress, already eased by [gestureEasing].
     * @param dragY how far the finger has moved down (negative: up) since the gesture began.
     * @param margin the gap kept between the screen being left and the screen's edges.
     * @param enteringOffset how far to the left the screen returned to starts.
     */
    fun gesture(
        bounds: Size,
        fromRightEdge: Boolean,
        progress: Float,
        dragY: Float,
        margin: Float,
        enteringOffset: Float,
    ): BackFrame {
        val full = Rect(Offset.Zero, bounds)
        val shrunk = full.scaleCentered(MAX_SCALE)
        val closingTarget = if (fromRightEdge) shrunk else shrunk.translate(full.right - shrunk.right - margin, 0f)
        val closing = lerp(full, closingTarget, progress)
        val shiftY = followFinger(closing, bounds.height, dragY, margin)
        val enteringStart = full.translate(-enteringOffset, 0f)
        val entering = lerp(enteringStart, enteringStart.scaleCentered(MAX_SCALE), progress)
        return BackFrame(
            closing = closing.translate(0f, shiftY),
            entering = entering.translate(0f, shiftY),
            closingAlpha = 1f,
            scrim = 1f,
        )
    }

    /**
     * The screens [time] (0 to 1, paced by [postCommitEasing]) into the animation after the finger
     * lets go, starting from where the gesture left them.
     *
     * @param flingScale a further shrink, 1 or less, from a quick flick's momentum.
     */
    fun committed(
        bounds: Size,
        fromRightEdge: Boolean,
        progress: Float,
        dragY: Float,
        margin: Float,
        enteringOffset: Float,
        time: Float,
        flingScale: Float,
    ): BackFrame {
        val start = gesture(bounds, fromRightEdge, progress, dragY, margin, enteringOffset)
        val full = Rect(Offset.Zero, bounds)
        val eased = emphasizedEasing.transform(time)
        val closingTarget = full.translate(start.closing.left + enteringOffset, 0f)
        return BackFrame(
            closing = lerp(start.closing, closingTarget, eased).scaleCentered(flingScale),
            entering = lerp(start.entering, full, eased).scaleCentered(flingScale),
            closingAlpha = max(1f - time * CLOSING_FADE_SPEED, 0f),
            scrim = 1f - time,
        )
    }

    /**
     * How far both screens move up or down with the finger: more the further it has moved, easing
     * off towards half the screen's height, and never so far that [rect] passes [margin].
     */
    private fun followFinger(rect: Rect, height: Float, dragY: Float, margin: Float): Float {
        val half = height / 2f
        if (half <= 0f) return 0f
        val ratio = min(half, abs(dragY)) / half
        // Android's DecelerateInterpolator.
        val eased = 1f - (1f - ratio) * (1f - ratio)
        val room = max(0f, (height - rect.height) / 2f - margin)
        return room * eased * if (dragY < 0f) -1f else 1f
    }
}

/**
 * One frame of a back gesture: where the screen being left ([closing]) and the one returned to
 * ([entering]) are drawn, how opaque the one being left is, and how much of the dimming between
 * them is left (1 while the finger is down, fading to 0 after).
 */
internal data class BackFrame(val closing: Rect, val entering: Rect, val closingAlpha: Float, val scrim: Float)

/** This rectangle scaled by [scale] about its own centre. */
internal fun Rect.scaleCentered(scale: Float): Rect {
    if (scale == 1f) return this
    val halfWidth = width * scale / 2f
    val halfHeight = height * scale / 2f
    val centre = center
    return Rect(centre.x - halfWidth, centre.y - halfHeight, centre.x + halfWidth, centre.y + halfHeight)
}

// Material's emphasized curve, split where Android's path for it joins its two cubic parts.
private const val EMPHASIZED_SPLIT_X = 0.166666f
private const val EMPHASIZED_SPLIT_Y = 0.4f
private val emphasizedStart = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
private val emphasizedEnd = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** The screen being left is gone a fifth of the way into the animation after letting go. */
private const val CLOSING_FADE_SPEED = 5f
