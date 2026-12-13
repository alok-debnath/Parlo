package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The shape of one of [count] items laid side by side (or stacked, with [vertical]) inside a
 * rounded container, for the area that lights up when the item is pressed. The outer ends follow
 * the container's own corners ([outer], already less the container's padding), and the edges
 * between items get small [inner] corners, so a pressed item reads as a segment of the control
 * rather than a box laid on it.
 */
fun segmentShape(
    index: Int,
    count: Int,
    outer: Dp,
    inner: Dp = SEGMENT_INNER,
    vertical: Boolean = false,
): RoundedCornerShape {
    val first = index == 0
    val last = index == count - 1
    val start = if (first) outer else inner
    val end = if (last) outer else inner
    return if (vertical) {
        RoundedCornerShape(topStart = start, topEnd = start, bottomEnd = end, bottomStart = end)
    } else {
        RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
    }
}

/** Corners where two segments meet: small, but never sharp. */
val SEGMENT_INNER: Dp = 10.dp
