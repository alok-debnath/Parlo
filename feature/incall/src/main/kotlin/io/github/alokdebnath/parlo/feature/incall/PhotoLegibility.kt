package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.github.alokdebnath.parlo.core.designsystem.theme.ContrastRules
import io.github.alokdebnath.parlo.core.designsystem.theme.composite
import io.github.alokdebnath.parlo.core.designsystem.theme.contrastRatio
import kotlin.math.max
import kotlin.math.pow

// What keeps text readable over a caller's photo. A photo can be bright, red or busy anywhere, so
// the Poster samples it where the text sits, picks light or dark text for each part of the screen
// and adds only as much shade as that text needs to reach WCAG contrast. This file is the pure
// colour maths; PosterLegibility.kt applies it.

/**
 * The colours of one band of the picture (averaged in linear light, kept as sRGB): [average] for
 * what a blur turns it into, and the [lightest] and [darkest] few pixels for sharp text, which
 * has to hold up against the worst spot behind it and not only the average.
 */
internal data class Region(val average: Color, val lightest: Color, val darkest: Color) {
    /** The same band under [alpha] of black, as when the poster dims. */
    fun shaded(alpha: Float): Region {
        val black = Color.Black.copy(alpha = alpha)
        return Region(composite(black, average), composite(black, lightest), composite(black, darkest))
    }

    /** What sits behind glass that blurs this band: mostly the average, a little of the bright spots. */
    val blurred: Color get() = lerp(average, lightest, BLUR_PEAK_WEIGHT)
}

private const val BLUR_PEAK_WEIGHT = 0.35f

/** The two bands of the poster that carry text: the header at the top and the controls at the foot. */
internal data class PosterLight(val top: Region, val bottom: Region) {
    fun shaded(alpha: Float): PosterLight =
        if (alpha <= 0f) this else PosterLight(top.shaded(alpha), bottom.shaded(alpha))

    companion object {
        private val Dark = Region(Color(0xFF30343C), Color(0xFF50555F), Color(0xFF1A1D23))

        /** Before a photo has been sampled: dark enough for white text, as the poster always was. */
        val Unknown = PosterLight(Dark, Dark)
    }
}

/** The text colour for a band, and the shade to lay under it: [scrim] at [alpha] over the picture. */
internal data class Legibility(val ink: Color, val scrim: Color, val alpha: Float) {
    /** The ink for secondary lines (number, labels): a touch softer than the name, still readable. */
    val mutedInk: Color get() = PhotoLegibility.muted(ink, scrim)

    val isLightInk: Boolean get() = ink == PhotoLegibility.LightInk
}

internal object PhotoLegibility {
    val LightInk = Color.White
    val DarkInk = Color(0xFF111418)

    /** A little above the WCAG minimum, so rounding in the sample and the blur never tips it under. */
    const val TARGET = ContrastRules.TEXT + 0.3

    /** Black shade never goes past this; the photo should still show. */
    private const val MAX_DARK_SHADE = 0.8f

    /** A white haze looks milky sooner, so it is held lower. */
    private const val MAX_LIGHT_SHADE = 0.6f

    /** Dark text is used only when white would need this much more shade, so the look stays steady. */
    private const val DARK_INK_ADVANTAGE = 0.2f

    private const val SEARCH_STEPS = 12

    /** How far the secondary ink moves from the main one towards the shade's colour. */
    private const val MUTED_MIX = 0.12f

    fun muted(ink: Color, scrim: Color): Color = lerp(ink, scrim.copy(alpha = 1f), MUTED_MIX)

    /**
     * The least [alpha] of [scrim] over [background] that gives [ink] at least [target] contrast, or
     * [maxAlpha] when even that is not enough. 0 when the text is legible as it is.
     */
    internal fun scrimNeeded(ink: Color, background: Color, scrim: Color, target: Double, maxAlpha: Float): Float =
        leastAlpha(maxAlpha) { alpha ->
            contrastRatio(ink, composite(scrim.copy(alpha = alpha), background)) >= target
        }

    /**
     * The smallest alpha in 0..[maxAlpha] for which [ok] holds ([maxAlpha] if none does). [ok] must
     * only get easier as alpha grows.
     */
    private fun leastAlpha(maxAlpha: Float, ok: (Float) -> Boolean): Float {
        if (ok(0f)) return 0f
        if (!ok(maxAlpha)) return maxAlpha
        var low = 0f
        var high = maxAlpha
        repeat(SEARCH_STEPS) {
            val mid = (low + high) / 2
            if (ok(mid)) high = mid else low = mid
        }
        return high
    }

    /** The shade both the main ink and its softer variant need, against the worst spot [background]. */
    private fun textShade(ink: Color, background: Color, scrim: Color, maxAlpha: Float): Float = max(
        scrimNeeded(ink, background, scrim, TARGET, maxAlpha),
        scrimNeeded(muted(ink, scrim), background, scrim, TARGET, maxAlpha),
    )

    /**
     * Light or dark text for sharp text over [region], and the shade it needs. White is the default
     * (the controls are white glass); dark text only where white would have to hide the photo.
     * Both the name and the softer secondary lines reach [TARGET].
     */
    fun forText(region: Region): Legibility {
        val white = textShade(LightInk, region.lightest, Color.Black, MAX_DARK_SHADE)
        val dark = textShade(DarkInk, region.darkest, Color.White, MAX_LIGHT_SHADE)
        return if (white - dark > DARK_INK_ADVANTAGE) {
            Legibility(DarkInk, Color.White, dark)
        } else {
            Legibility(LightInk, Color.Black, white)
        }
    }

    /**
     * How much black the blurred foot needs for white labels over [region]. A blur levels the band
     * out, so the average counts for most; the glass fill itself lifts what sits behind the icons.
     */
    fun footShade(region: Region): Float {
        val lifted = composite(Color.White.copy(alpha = GLASS_LIFT), region.blurred)
        return scrimNeeded(LightInk, lifted, Color.Black, TARGET, MAX_DARK_SHADE)
    }

    /** The white tint the call glass has by itself, over a blur. */
    const val GLASS_TINT = 0.13f

    /** A control's icon needs less than text does (WCAG 1.4.11), but is thin: a margin above 3:1. */
    const val ICON_TARGET = ContrastRules.GRAPHIC + 0.6

    /**
     * How much black a glass control needs under its tint for its white icon to hold [ICON_TARGET]
     * over [region]. The glass blurs the photo, not the shade laid over it, so over a light photo
     * the glass has to darken itself; over a dark one it needs nothing and stays light and frosty.
     * Without a blur ([blurred] false) the icon sits on the sharp photo, so the lightest spots count.
     */
    fun glassShade(region: Region, blurred: Boolean = true): Float {
        val behind = if (blurred) region.blurred else region.lightest
        // The black goes under the glass's own white tint, as glassFill lays them.
        return leastAlpha(MAX_DARK_SHADE) { shade ->
            val darkened = composite(Color.Black.copy(alpha = shade), behind)
            contrastRatio(LightInk, composite(Color.White.copy(alpha = GLASS_TINT), darkened)) >= ICON_TARGET
        }
    }

    /** The glass tint: [GLASS_TINT] of white over [shade] of black, as one translucent colour. */
    fun glassFill(shade: Float): Color {
        val w = GLASS_TINT
        val alpha = w + shade * (1 - w)
        return Color(red = w / alpha, green = w / alpha, blue = w / alpha, alpha = alpha)
    }

    /**
     * The bands of a poster for a caller with no photo, from its gradient: [top] to [bottom], with
     * the soft light the poster paints near the top.
     */
    fun fillLight(top: Color, bottom: Color): PosterLight {
        val lit = composite(Color.White.copy(alpha = FILL_LIGHT), top)
        return PosterLight(
            top = Region(average = lerp(top, lit, 0.5f), lightest = lit, darkest = top),
            bottom = Region(average = lerp(top, bottom, 0.75f), lightest = lerp(top, bottom, 0.5f), darkest = bottom),
        )
    }

    /** What the poster shows through a see-through pixel. */
    private val Base = intArrayOf(0x0B, 0x0D, 0x12)

    /**
     * Reads the bands off a downscaled picture: [argb] pixels, [width] by [height], as it shows once
     * cropped to fill a screen of [screenAspect] (width over height), as the poster crops it.
     * See-through pixels count as they look over the poster's base colour.
     */
    fun sample(argb: IntArray, width: Int, height: Int, screenAspect: Float): PosterLight {
        require(width > 0 && height > 0 && argb.size >= width * height) { "bad picture" }
        val aspect = if (screenAspect > 0f && screenAspect.isFinite()) screenAspect else 1f
        // Centre crop, like ContentScale.Crop: the part of the picture the screen shows.
        val visibleWidth: Int
        val visibleHeight: Int
        if (width.toFloat() / height > aspect) {
            visibleHeight = height
            visibleWidth = (height * aspect).toInt().coerceIn(1, width)
        } else {
            visibleWidth = width
            visibleHeight = (width / aspect).toInt().coerceIn(1, height)
        }
        val left = (width - visibleWidth) / 2
        val top = (height - visibleHeight) / 2
        fun band(from: Float, to: Float): Region {
            val y0 = top + (visibleHeight * from).toInt()
            val y1 = (top + (visibleHeight * to).toInt()).coerceAtLeast(y0 + 1).coerceAtMost(top + visibleHeight)
            val bins = Histogram()
            for (y in y0 until y1) {
                for (x in left until left + visibleWidth) bins.add(argb[y * width + x])
            }
            return bins.region()
        }
        return PosterLight(top = band(0f, TOP_BAND), bottom = band(BOTTOM_BAND, 1f))
    }

    // Where the header ends and the controls begin, as a share of the screen's height.
    internal const val TOP_BAND = 0.36f
    private const val BOTTOM_BAND = 0.5f

    /** The lightest and darkest share of pixels that count as "the worst spot" behind text. */
    private const val EXTREME_SHARE = 0.05f

    private const val GLASS_LIFT = 0.18f
    private const val FILL_LIGHT = 0.28f

    private const val BINS = 256

    /** sRGB byte to linear light, so a pixel costs a lookup instead of a power. */
    private val Linear = DoubleArray(BINS) { i ->
        val c = i / 255.0
        if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun toSrgb(linear: Double): Float {
        val c = if (linear <= 0.0031308) linear * 12.92 else 1.055 * linear.pow(1 / 2.4) - 0.055
        return c.toFloat().coerceIn(0f, 1f)
    }

    /**
     * Pixels binned by how light they look, with the linear colour summed per bin: the average is the
     * sum of all of them, the extremes the sum of the lightest or darkest bins that make up
     * [EXTREME_SHARE], with no list of pixels to sort.
     */
    private class Histogram {
        private val count = IntArray(BINS)
        private val sums = Array(3) { DoubleArray(BINS) }
        private var total = 0

        fun add(argb: Int) {
            val a = (argb ushr 24) / 255.0
            val r = over((argb shr 16) and 0xFF, a, Base[0])
            val g = over((argb shr 8) and 0xFF, a, Base[1])
            val b = over(argb and 0xFF, a, Base[2])
            val lr = Linear[r]
            val lg = Linear[g]
            val lb = Linear[b]
            val lum = 0.2126 * lr + 0.7152 * lg + 0.0722 * lb
            val bin = (toSrgb(lum) * (BINS - 1)).toInt()
            count[bin]++
            sums[0][bin] += lr
            sums[1][bin] += lg
            sums[2][bin] += lb
            total++
        }

        private fun over(channel: Int, alpha: Double, base: Int): Int =
            (channel * alpha + base * (1 - alpha)).toInt().coerceIn(0, 255)

        fun region(): Region {
            val want = (total * EXTREME_SHARE).toInt().coerceAtLeast(1)
            return Region(
                average = mean(0 until BINS),
                lightest = mean(BINS - 1 downTo 0, want),
                darkest = mean(0 until BINS, want),
            )
        }

        /** The mean colour of the pixels in [bins], in order, stopping once [limit] pixels are in. */
        private fun mean(bins: IntProgression, limit: Int = Int.MAX_VALUE): Color {
            val s = DoubleArray(3)
            var n = 0
            for (bin in bins) {
                if (n >= limit) break
                val take = minOf(count[bin], limit - n)
                if (take == 0) continue
                // A bin is cut at the limit by its mean, close enough for bins this narrow.
                for (c in 0..2) s[c] += sums[c][bin] * take / count[bin]
                n += take
            }
            if (n == 0) return Color.Black
            return Color(toSrgb(s[0] / n), toSrgb(s[1] / n), toSrgb(s[2] / n))
        }
    }
}
