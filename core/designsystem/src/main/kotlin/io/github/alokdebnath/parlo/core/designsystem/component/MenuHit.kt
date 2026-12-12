package io.github.alokdebnath.parlo.core.designsystem.component

/**
 * The index of the row that contains [y], given each row's [tops] and [bottoms] (same
 * coordinate space as [y]); -1 when [y] is outside every row. Bottoms are exclusive.
 */
internal fun menuRowAt(y: Float, tops: IntArray, bottoms: IntArray): Int {
    for (i in tops.indices) {
        if (y >= tops[i] && y < bottoms[i]) return i
    }
    return -1
}
