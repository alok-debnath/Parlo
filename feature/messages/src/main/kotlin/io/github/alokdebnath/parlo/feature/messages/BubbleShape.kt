package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * A chat bubble: a rounded body and, on the last bubble of a run, a tail sweeping out of the
 * bottom corner on the sender's side, as in iMessage. Body and tail are one continuous outline, so
 * there is no seam between them. The tail sits inside the shape's bounds, in a [TAIL] wide strip on
 * that side, so content needs that much extra padding there. Bubbles in the middle of a run tuck
 * their sender-side corners in, so the run reads as one.
 */
internal class BubbleShape(private val mine: Boolean, private val tail: Boolean, private val first: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val right = mine == (layoutDirection == LayoutDirection.Ltr)
        val w = size.width
        val h = size.height
        val t = with(density) { TAIL.toPx() }
        val r = minOf(with(density) { RADIUS.toPx() }, h / 2, (w - t) / 2).coerceAtLeast(0f)
        val tuck = minOf(with(density) { TUCK.toPx() }, r)

        // Drawn for a bubble on the right; mirrored for the left.
        fun x(value: Float) = if (right) value else w - value
        val end = w - t
        val senderTop = if (first) r else tuck
        val senderBottom = if (tail) r else tuck
        val path = Path().apply {
            moveTo(x(r), 0f)
            lineTo(x(end - senderTop), 0f)
            corner(::x, end - senderTop, 0f, end, senderTop, clockwiseFromTop = true)
            if (tail) {
                lineTo(x(end), h - senderBottom)
                // The side sweeps down and out to a point at the bottom of the strip; the bottom runs
                // straight back from it.
                cubicTo(x(end), h - senderBottom * 0.35f, x(end + t * 0.35f), h - t * 0.12f, x(w), h)
            } else {
                lineTo(x(end), h - senderBottom)
                corner(::x, end, h - senderBottom, end - senderBottom, h, clockwiseFromTop = false)
            }
            lineTo(x(r), h)
            cubicTo(x(r * (1 - K)), h, x(0f), h - r * (1 - K), x(0f), h - r)
            lineTo(x(0f), r)
            cubicTo(x(0f), r * (1 - K), x(r * (1 - K)), 0f, x(r), 0f)
            close()
        }
        return Outline.Generic(path)
    }

    /** A quarter circle from ([x0], [y0]) to ([x1], [y1]), as a cubic, in the mirrored space of [x]. */
    private fun Path.corner(
        x: (Float) -> Float,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        clockwiseFromTop: Boolean,
    ) {
        if (clockwiseFromTop) {
            // Along the top, turning down the side.
            cubicTo(x(x0 + (x1 - x0) * K), y0, x(x1), y1 - (y1 - y0) * K, x(x1), y1)
        } else {
            // Down the side, turning along the bottom.
            cubicTo(x(x0), y0 + (y1 - y0) * K, x(x1 + (x0 - x1) * K), y1, x(x1), y1)
        }
    }

    override fun equals(other: Any?): Boolean =
        other is BubbleShape && other.mine == mine && other.tail == tail && other.first == first

    override fun hashCode(): Int = (if (mine) 1 else 0) + (if (tail) 2 else 0) + (if (first) 4 else 0)

    companion object {
        val TAIL: Dp = 6.dp
        val RADIUS: Dp = 20.dp
        private val TUCK: Dp = 6.dp

        /** How far along a quarter circle's tangents its cubic's control points sit. */
        private const val K = 0.5523f
    }
}
