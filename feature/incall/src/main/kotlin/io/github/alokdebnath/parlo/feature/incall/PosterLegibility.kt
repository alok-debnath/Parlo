package io.github.alokdebnath.parlo.feature.incall

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.model.CallerInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Putting PhotoLegibility to work on the Poster: read the photo the poster already shows (once,
// small, off the main thread), then hand every piece of text over the photo the ink and the shade
// that keep it readable. The shade, foot and glass glide when they change, and are read only when
// drawn, so a change doesn't recompose the controls.

/** What the ink, the foot and the glass should be for one photo, before any animation. */
internal data class PosterPlan(
    val text: Legibility,
    val foot: Float,
    /** The glass tint with the blur behind it, and without (where the icons sit on the sharp photo). */
    val glassBlurred: Color,
    val glassSharp: Color,
) {
    companion object {
        fun of(light: PosterLight, ending: Boolean): PosterPlan {
            val shown = light.shaded(if (ending) ENDING_DIM else 0f)
            return PosterPlan(
                text = PhotoLegibility.forText(shown.top),
                foot = PhotoLegibility.footShade(shown.bottom).coerceAtLeast(FOOT_FLOOR),
                glassBlurred = PhotoLegibility.glassFill(PhotoLegibility.glassShade(shown.bottom)),
                glassSharp = PhotoLegibility.glassFill(PhotoLegibility.glassShade(shown.bottom, blurred = false)),
            )
        }
    }
}

/**
 * What the call screen hands to text over the poster. [plan] changes when a photo has been read;
 * the animated values are read in the draw phase, where they are used.
 */
@Stable
internal class PosterInkState(
    val plan: State<PosterPlan>,
    /** The shade under the header, with its own alpha: black for light text, white for dark. */
    val scrim: State<Color>,
    /** How dark the blurred foot is, for the controls. */
    val footShade: State<Float>,
    /** The tint of glass controls, for backgrounds drawn directly. */
    val glass: State<Color>,
)

internal val LocalPosterInk = staticCompositionLocalOf<PosterInkState?> { null }

/** The call screen's own colour scheme, for surfaces that must not follow the poster's ink. */
internal val LocalCallScheme = staticCompositionLocalOf<ColorScheme?> { null }

/** The foot never goes lighter than this: the glass controls need something to sit on. */
private const val FOOT_FLOOR = 0.3f

/** How much the poster is dimmed once the call has ended (see PosterBackdrop). */
internal const val ENDING_DIM = 0.4f

/** The longest side of the copy of the photo that is read, in pixels. */
private const val SAMPLE_SIZE = 160

/**
 * The bands of the poster that carry text: from [sampled] (read off the photo by PosterPhoto) once
 * there is one; the colour poster's own gradient for a caller with no photo; and until a photo is
 * read, or if it can't be, a dark default that white text suits.
 */
@Composable
internal fun posterLight(caller: CallerInfo?, sampled: PosterLight?): PosterLight {
    val hue = posterHue(caller?.name)
    val fill = remember(hue) { PhotoLegibility.fillLight(posterTop(hue), posterBottom(hue)) }
    return when {
        caller?.photoUri == null -> fill
        else -> sampled ?: PosterLight.Unknown
    }
}

/**
 * Reads the bands off [bitmap] (the photo as the poster shows it) on a background thread, from a
 * copy scaled down to [SAMPLE_SIZE]. Null if the picture can't be read.
 */
internal suspend fun sampleBitmap(bitmap: Bitmap, screenAspect: Float): PosterLight? =
    withContext(Dispatchers.Default) {
        runCatching {
            if (bitmap.config == Bitmap.Config.HARDWARE || bitmap.width <= 0 || bitmap.height <= 0) {
                return@runCatching null
            }
            val scale = SAMPLE_SIZE.toFloat() / maxOf(bitmap.width, bitmap.height)
            val small = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bitmap
            }
            val pixels = IntArray(small.width * small.height)
            small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
            val sampled = PhotoLegibility.sample(pixels, small.width, small.height, screenAspect)
            if (small !== bitmap) small.recycle()
            sampled
        }.getOrNull()
    }

/** The ink and shade for [light], animated; [ending] accounts for the poster dimming as the call ends. */
@Composable
internal fun rememberPosterInk(light: PosterLight, ending: Boolean): PosterInkState {
    val plan = remember(light, ending) { PosterPlan.of(light, ending) }
    val planState = rememberUpdatedState(plan)
    val scrim = animateColorAsState(
        plan.text.scrim.copy(alpha = plan.text.alpha),
        ParloMotion.gentle(),
        label = "poster scrim",
    )
    val footShade = animateFloatAsState(plan.foot, ParloMotion.gentle(), label = "poster foot")
    val glass = animateColorAsState(plan.glassBlurred, ParloMotion.gentle(), label = "poster glass")
    return remember { PosterInkState(planState, scrim, footShade, glass) }
}

/**
 * Text over the poster's header: the ink picked for the photo behind it, animated once here. While
 * [covered] (the keypad or the note is up, with the photo blurred and dimmed behind) it is white again.
 * Only this header's text follows the ink as it glides; that is a brief change, and the shared
 * text and icon composables take plain colours, so they are recomposed for it.
 */
@Composable
internal fun PosterInk(covered: Boolean, content: @Composable () -> Unit) {
    val text = LocalPosterInk.current?.plan?.value?.text
    val ink by animateColorAsState(
        if (covered || text == null) Color.White else text.ink,
        ParloMotion.standard(),
        label = "header ink",
    )
    val muted by animateColorAsState(
        if (covered || text == null) PhotoLegibility.muted(Color.White, Color.Black) else text.mutedInk,
        ParloMotion.standard(),
        label = "header muted ink",
    )
    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(onSurface = ink, onSurfaceVariant = muted)) {
        CompositionLocalProvider(
            LocalContentColor provides ink,
            LocalTextStyle provides posterTextStyle(ink),
            content = content,
        )
    }
}

/**
 * A glass control's background, drawn straight from the animated glass tint so it glides without
 * recomposing; the plain glass fill when the poster isn't behind it.
 */
@Composable
internal fun Modifier.callGlassBackground(): Modifier {
    val ink = LocalPosterInk.current.takeIf { LocalCallHaze.current != null }
    val plain = callGlassFill()
    return drawBehind { drawRect(ink?.glass?.value ?: plain) }
}
