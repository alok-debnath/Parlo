package io.github.alokdebnath.parlo.feature.incall

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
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

// Frosted glass for every call screen. On the Poster the photo is a haze source: the controls blur
// it behind themselves and a blur builds up towards the bottom. The Aurora is not blurred: its
// glows are already soft, so a blur would look the same, yet they drift and every blur would be
// redrawn every frame of the call. Its glass is the same sheen, rim and fill without the blur, and
// its foot is a tint.
//
// Android 13+: real blur, and the foot's blur grows smoothly with Haze's progressive shader.
// Android 12: real blur; the foot is one blur faded in under a gradient mask (Haze's stacked
//   progressive fallback looks banded).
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

/** Starts slowly, so the blur creeps in rather than beginning at a visible line. */
private val SoftStart = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)

/** The tint of a glass control: light over a blur, a little stronger where there is nothing to blur. */
@Composable
internal fun callGlassFill(): Color = Color.White.copy(alpha = lerp(0.2f, 0.13f, LocalCallFrost.current))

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
internal data class FootStyle(val blur: Dp, val heightFraction: Float, val tint: Float) {
    companion object {
        /** Over a photo, where blur shows: strong and tall, so the controls sit on frosted glass. */
        val Poster = FootStyle(blur = 56.dp, heightFraction = 0.58f, tint = 0.5f)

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
internal fun CallFoot(hazeState: HazeState?, style: FootStyle, modifier: Modifier = Modifier) {
    val frost = if (style.blur > 0.dp) LocalCallFrost.current else 0f
    val blurStyle = remember(style, frost) {
        HazeBlurStyle {
            blurRadius(style.blur)
            noiseFactor(0f)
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
            } else {
                // Android 12: a plain blur fades in under a mask instead.
                mask(Brush.verticalGradient(0f to Color.Transparent, 0.7f to Color.Black, 1f to Color.Black))
            }
        }
    }
    // The tint over the blur, and the darker fade that stands in for it without blur.
    val blurTint = remember(style) {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.45f to Color.Black.copy(alpha = style.tint * 0.4f),
            1f to Color.Black.copy(alpha = style.tint),
        )
    }
    val plainTint = remember(style) {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.25f to Color.Black.copy(alpha = style.tint * 0.2f),
            0.5f to Color.Black.copy(alpha = style.tint * 0.5f),
            0.75f to Color.Black.copy(alpha = style.tint * 0.9f),
            1f to Color.Black.copy(alpha = (style.tint * 1.4f).coerceAtMost(0.85f)),
        )
    }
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
        if (frost > 0f) Box(Modifier.matchParentSize().background(blurTint, alpha = frost))
        if (frost < 1f) Box(Modifier.matchParentSize().background(plainTint, alpha = 1f - frost))
    }
}

/**
 * How far down the foot its progressive blur begins: above this the [SoftStart] ramp is under 2% of
 * the full blur, too little to change a pixel.
 */
private const val BLUR_START = 0.1f

/** The Aurora behind the One UI and Classic designs, with its tinted foot. */
@Composable
internal fun AuroraBackdrop() {
    Box(Modifier.fillMaxSize().callBackdrop()) {
        CallFoot(hazeState = null, FootStyle.Aurora, Modifier.align(Alignment.BottomCenter))
    }
}
