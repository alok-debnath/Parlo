package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * A chat bubble: a rounded body and, on the last bubble of a run, a small tail curling out of the
 * bottom corner on the sender's side, as in iMessage. The tail sits inside the shape's bounds, in a
 * [TAIL] wide strip on that side, so content needs that much extra padding there.
 * Bubbles in the middle of a run tuck their sender-side corners in, so the run reads as one.
 */
internal class BubbleShape(private val mine: Boolean, private val tail: Boolean, private val first: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val right = mine == (layoutDirection == LayoutDirection.Ltr)
        val t = with(density) { TAIL.toPx() }
        val big = with(density) { RADIUS.toPx() }
        val small = with(density) { TUCK.toPx() }
        val left = if (right) 0f else t
        val end = if (right) size.width - t else size.width
        // The sender-side corners: tucked in between bubbles of one run, round at its ends.
        val senderTop = if (first) big else small
        val senderBottom = if (tail) big else small
        val body = RoundRect(
            left = left,
            top = 0f,
            right = end,
            bottom = size.height,
            topLeftCornerRadius = CornerRadius(if (right) big else senderTop),
            topRightCornerRadius = CornerRadius(if (right) senderTop else big),
            bottomRightCornerRadius = CornerRadius(if (right) senderBottom else big),
            bottomLeftCornerRadius = CornerRadius(if (right) big else senderBottom),
        )
        val path = Path().apply { addRoundRect(body) }
        if (!tail) return Outline.Generic(path)
        val h = size.height
        val lift = minOf(big, h / 2)
        val tailPath = Path().apply {
            if (right) {
                moveTo(end - lift, h)
                quadraticTo(end, h, end, h - lift)
                lineTo(end, h - lift * 1.4f)
                quadraticTo(end + t * 0.15f, h - lift * 0.2f, size.width, h)
                quadraticTo(end - t * 0.4f, h, end - lift, h)
            } else {
                moveTo(left + lift, h)
                quadraticTo(left, h, left, h - lift)
                lineTo(left, h - lift * 1.4f)
                quadraticTo(left - t * 0.15f, h - lift * 0.2f, 0f, h)
                quadraticTo(left + t * 0.4f, h, left + lift, h)
            }
            close()
        }
        return Outline.Generic(Path.combine(PathOperation.Union, path, tailPath))
    }

    override fun equals(other: Any?): Boolean =
        other is BubbleShape && other.mine == mine && other.tail == tail && other.first == first

    override fun hashCode(): Int = (if (mine) 1 else 0) + (if (tail) 2 else 0) + (if (first) 4 else 0)

    companion object {
        val TAIL: Dp = 6.dp
        val RADIUS: Dp = 20.dp
        private val TUCK: Dp = 6.dp
    }
}
