package io.github.alokdebnath.parlo.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The minimums Parlo's colours keep, checked by the palette tests.
 *
 * Text and icons use WCAG 2.2's contrast ratio. Layered surfaces (a card on the page, a button on
 * a card) use the difference in CIELAB lightness, L*, instead: L* is perceptually even from black
 * to white, so one threshold means the same in light and dark mode, where WCAG's ratio flattens
 * near-black differences. One L* unit is about the smallest step the eye sees between two large
 * flat areas side by side; [LAYER_LIGHTNESS] asks for four, so layers stay apart on a dim screen
 * or in sunlight while staying as quiet as One UI's.
 */
object ContrastRules {
    /** Body text, labels and hints (WCAG 1.4.3, AA). */
    const val TEXT = 4.5

    /** Titles at 24sp, or 18.66sp bold, and up (WCAG 1.4.3, AA large text). */
    const val LARGE_TEXT = 3.0

    /** Icons, rings and other graphics that carry meaning (WCAG 1.4.11). */
    const val GRAPHIC = 3.0

    /** The least L* difference between a surface and one layered on it. */
    const val LAYER_LIGHTNESS = 4.0
}

/** WCAG 2.2 contrast ratio of two opaque colours, from 1 (same) to 21 (black on white). */
fun contrastRatio(a: Color, b: Color): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/** How far apart two opaque colours are in CIELAB lightness, from 0 to 100. */
fun lightnessDifference(a: Color, b: Color): Double = abs(lightness(a) - lightness(b))

/** CIELAB L* of an opaque sRGB colour: 0 for black, 100 for white. */
fun lightness(color: Color): Double {
    val y = relativeLuminance(color)
    val f = if (y > LAB_EPSILON) cbrt(y) else (LAB_KAPPA * y + 16) / 116
    return 116 * f - 16
}

/** [top] drawn over the opaque [bottom], as the screen shows it. */
fun composite(top: Color, bottom: Color): Color {
    val a = top.alpha
    return Color(
        red = top.red * a + bottom.red * (1 - a),
        green = top.green * a + bottom.green * (1 - a),
        blue = top.blue * a + bottom.blue * (1 - a),
    )
}

/** WCAG relative luminance (sRGB, D65). */
private fun relativeLuminance(color: Color): Double {
    fun channel(c: Float): Double = if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
}

private const val LAB_EPSILON = 216.0 / 24389.0
private const val LAB_KAPPA = 24389.0 / 27.0
