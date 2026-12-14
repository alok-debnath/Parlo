package io.github.alokdebnath.parlo.feature.incall

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import io.github.alokdebnath.parlo.core.designsystem.component.DeviceCanBlur
import io.github.alokdebnath.parlo.core.designsystem.component.callBackdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import kotlin.math.sqrt

// Frosted glass for every call screen. On the Poster the photo is a haze source: the controls blur
// it behind themselves and a blur builds up towards the bottom. The Aurora is not blurred: its
// glows are already soft, so a blur would look the same, yet they drift and every blur would be
// redrawn every frame of the call. Its glass is the same sheen, rim and fill without the blur, and
// its foot is a tint.
//
// Android 13+: real blur, and the foot's blur grows smoothly with Haze's progressive shader, faded
//   in under a mask so the blurred layer has no top edge.
// Android 12: real blur; the foot is one blur faded in under a gradient mask (Haze's stacked
//   progressive fallback looks banded).
// Every fade in the foot eases in and out: where a straight ramp bends, a plain or single-tone
// picture shows a line across the screen.
// Below 12: no RenderEffect, so no blur: glass is a stronger translucent fill with a lit rim, and
//   the foot is a darker multi-stop gradient.
// Blur effects off (Settings, battery saver, or "Disable window blurs"): the same looks as below 12. Switching
// crossfades between the two by [LocalCallFrost].

/** The Poster's photo, which glass controls blur. Null over the Aurora and in previews. */
internal val LocalCallHaze = staticCompositionLocalOf<HazeState?> { null }

// Blur needs RenderEffect, which starts at Android 12.
internal val CanBlur: Boolean get() = DeviceCanBlur

/**
 * How frosted the call glass is: 1 with blur, 0 without it (before Android 12, or with blur
 * effects off), and in between while it crossfades. Provided by the call screen.
 */
internal val LocalCallFrost = compositionLocalOf { if (CanBlur) 1f else 0f }

// Haze draws a progressive blur with a RuntimeShader from Android 13.
private val CanProgressiveBlur: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

private val GlassBlurRadius = 24.dp

/** A fine grain over the blur, the texture that makes it read as frosted rather than out of focus. */
private const val GLASS_NOISE = 0.07f

/**
 * A faint grain over the foot's blur. A blur smooths away the dither that keeps a gentle gradient
 * from showing steps, so over a plain or single-tone picture the blurred part would show bands
 * the sharp part above it doesn't; the grain breaks them up again.
 */
private const val FOOT_NOISE = 0.04f

/** Starts slowly, so the blur creeps in rather than beginning at a visible line. */
private val SoftStart = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)

/** The tint of a glass control: light over a blur, a little stronger where there is nothing to blur. */
@Composable
internal fun callGlassFill(): Color {
    val frost = LocalCallFrost.current
    // Over a photo the glass adapts: a light photo shows through it, so it darkens for its icons.
    // Without the blur the icons sit on the sharp photo, which has lighter spots to be measured against.
    if (LocalCallHaze.current != null) {
        LocalPosterInk.current?.plan?.value?.let {
            return lerpColor(it.glassSharp, it.glassBlurred, frost)
        }
    }
    return Color.White.copy(alpha = lerp(0.2f, 0.13f, frost))
}

/**
 * The fill of a card of text over the call screen (the held call, the call waiting). Over a photo
 * it is the opaque overlay colour, a little see-through, so its text keeps its contrast whatever
 * the photo is; elsewhere it is the usual glass.
 */
@Composable
internal fun callCardFill(): Color = if (LocalCallHaze.current != null) {
    MaterialTheme.colorScheme.colorOf(Backdrop.Overlay).copy(alpha = CARD_OPACITY)
} else {
    callGlassFill()
}

private const val CARD_OPACITY = 0.92f

/**
 * Frosted glass for a control: the backdrop blurred behind it (Android 12+), a soft sheen across
 * its upper half and a thin rim of light that is brighter at the top. Apply inside the control's
 * clip, then add a translucent fill with [callGlassFill]. Without [blur], for glass that already
 * sits on a blurred layer, it is the sheen and rim alone: the same look for none of the cost.
 */
@Composable
internal fun Modifier.callGlass(shape: Shape = CircleShape, blur: Boolean = true): Modifier {
    val frost = LocalCallFrost.current
    val haze = LocalCallHaze.current.takeIf { blur && frost > 0f }
    val rim = Modifier
        .drawBehind {
            drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.09f), 0.55f to Color.Transparent))
        }
        .border(
            0.75.dp,
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.06f))),
            shape,
        )
    val style = remember(frost) {
        HazeBlurStyle {
            blurRadius(GlassBlurRadius)
            noiseFactor(GLASS_NOISE)
            alpha(frost)
        }
    }
    if (haze == null || !CanBlur) return this.then(rim)
    return this.hazeBlur(input = HazeInput.Sources(haze), style = style).then(rim)
}

/**
 * How the blur at the foot of a call screen looks: [blur] at its strongest (none when 0), over
 * the lowest [heightFraction] of the screen, under a tint that darkens to [tint] at the bottom.
 */
internal data class FootStyle(
    val blur: Dp,
    val heightFraction: Float,
    val tint: Float,
    /**
     * How far down the foot (0 to 1) the tint is at full strength. Over a photo the controls sit
     * high in the foot, so the shade they were measured against must already be there.
     */
    val reach: Float = 1f,
) {
    companion object {
        /** Over a photo, where blur shows: strong and tall, so the controls sit on frosted glass. */
        val Poster = FootStyle(blur = 56.dp, heightFraction = 0.58f, tint = 0.5f, reach = 0.35f)

        /**
         * Over the Aurora no blur at all: its glows are already soft, so a blur would look the
         * same, yet the glows drift and it would be redrawn every frame. The tint alone grounds
         * the controls.
         */
        val Aurora = FootStyle(blur = 0.dp, heightFraction = 0.5f, tint = 0.32f)
    }
}

/**
 * The foot of a call screen: [hazeState]'s content blurred more and more towards the bottom
 * (Android 12+) under a dark tint that keeps white controls readable. Before Android 12 the tint
 * alone is a smooth multi-stop fade.
 */
@Composable
internal fun CallFoot(
    hazeState: HazeState?,
    style: FootStyle,
    modifier: Modifier = Modifier,
    /** How dark the tint is at its strongest, read when drawn so it can glide without recomposing. */
    tint: () -> Float = { style.tint },
) {
    val frost = if (style.blur > 0.dp) LocalCallFrost.current else 0f
    val blurStyle = remember(style, frost) {
        HazeBlurStyle {
            blurRadius(style.blur)
            noiseFactor(FOOT_NOISE)
            alpha(frost)
            if (CanProgressiveBlur) {
                // The same ramp as over the whole foot, picked up where the blur starts to show.
                progressive(
                    HazeProgressive.verticalGradient(
                        easing = { fraction -> SoftStart.transform(lerp(BLUR_START, 1f, fraction)) },
                        startIntensity = 0f,
                        endIntensity = 1f,
                    ),
                )
                // The blurred copy is drawn at half resolution and loses the picture's grain and
                // dither, so even barely blurred it differs from the photo it covers. Faded in, it
                // has no edge to show.
                mask(easedFade(Color.Black, end = BLUR_FADE_IN))
            } else {
                // Android 12: a plain blur fades in under a mask instead.
                mask(easedFade(Color.Black, end = 0.7f))
            }
        }
    }
    val blurTint = remember(style.reach) { FootTint(style.reach, plain = false) }
    val plainTint = remember(style.reach) { FootTint(style.reach, plain = true) }
    Box(modifier.fillMaxWidth().fillMaxHeight(style.heightFraction)) {
        if (hazeState != null && CanBlur && frost > 0f) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // The progressive blur starts where it can be seen; above that it would only
                    // copy the photo unchanged, at full cost.
                    .fillMaxHeight(if (CanProgressiveBlur) 1f - BLUR_START else 1f)
                    // Half-resolution input: a blur this soft looks the same and costs a
                    // fraction as much, which matters for the largest blur on any screen.
                    .hazeBlur(
                        input = HazeInput.Sources(hazeState),
                        style = blurStyle,
                        performanceMode = HazePerformanceMode.Performance,
                    ),
            )
        }
        // The tint over the blur, and the darker fade that stands in for it without blur.
        if (frost > 0f) {
            Box(
                Modifier.matchParentSize().drawBehind {
                    drawRect(blurTint.brush(tint()), alpha = frost)
                },
            )
        }
        if (frost < 1f) {
            Box(
                Modifier.matchParentSize().drawBehind {
                    drawRect(
                        plainTint.brush(tint()),
                        alpha =
                            1f - frost,
                    )
                },
            )
        }
    }
}

/**
 * A darkening gradient of up to [tint] black, at full strength by [reach] of the way down; the plain
 * one, which has to do the blur's job as well, ends stronger. A tint that holds past its reach eases
 * into the hold; one that runs to the bottom keeps deepening. The brush is rebuilt only when the
 * tint has moved since the last draw.
 */
private class FootTint(private val reach: Float, private val plain: Boolean) {
    private val curve: (Float) -> Float = if (reach < 1f) ::smoothstep else { x -> x * sqrt(x) }
    private var lastTint = Float.NaN
    private lateinit var lastBrush: Brush

    fun brush(tint: Float): Brush {
        if (tint != lastTint) {
            val strongest = if (plain) (tint * 1.4f).coerceAtMost(0.85f) else tint
            lastBrush = easedFade(Color.Black.copy(alpha = strongest), end = reach, curve = curve)
            lastTint = tint
        }
        return lastBrush
    }
}

/** Eases in and out: no slope at either end, so a fade along it starts and stops without a line. */
internal fun smoothstep(x: Float): Float = x * x * (3f - 2f * x)

/**
 * A vertical fade of [color] from [start] to [end] of the way down, its strength following [curve]
 * over 0 to 1 and held before and after. Drawn in many short straight steps: the corners between
 * a few long ones show as lines.
 */
internal fun easedFade(
    color: Color,
    start: Float = 0f,
    end: Float = 1f,
    curve: (Float) -> Float = ::smoothstep,
): Brush {
    fun at(x: Float) = color.copy(alpha = color.alpha * curve(x))
    val points = ArrayList<Pair<Float, Color>>(FADE_STEPS + 3)
    if (start > 0f) points += 0f to at(0f)
    for (i in 0..FADE_STEPS) {
        val x = i / FADE_STEPS.toFloat()
        points += lerp(start, end, x) to at(x)
    }
    if (end < 1f) points += 1f to at(1f)
    return Brush.verticalGradient(*points.toTypedArray())
}

private const val FADE_STEPS = 16

/**
 * How far down the foot its progressive blur begins: above this the [SoftStart] ramp is under 2% of
 * the full blur, too little to change a pixel.
 */
private const val BLUR_START = 0.1f

/** How far down its own area the foot's blur takes to fade in, on Android 13+. */
private const val BLUR_FADE_IN = 0.35f

/** The Aurora behind the One UI and Classic designs, with its tinted foot. */
@Composable
internal fun AuroraBackdrop() {
    Box(Modifier.fillMaxSize().callBackdrop()) {
        CallFoot(hazeState = null, FootStyle.Aurora, Modifier.align(Alignment.BottomCenter))
    }
}
