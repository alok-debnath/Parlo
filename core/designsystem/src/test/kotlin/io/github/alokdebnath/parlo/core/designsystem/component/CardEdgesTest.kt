package io.github.alokdebnath.parlo.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Test

class CardEdgesTest {
    private val edges = CardEdges { 0f }
    private val first = Any()
    private val last = Any()

    @Test
    fun onlyDrawsOverAClippedCard() {
        edges.place(first, 0f, 80f, edgeTop = true, edgeBottom = false, radius = 26f)
        assertEquals(0f, edges.cutRadius, 0f)
        edges.place(first, -1f, 79f, edgeTop = true, edgeBottom = false, radius = 26f)
        assertEquals(26f, edges.cutRadius, 0f)
        edges.place(first, 5f, 85f, edgeTop = true, edgeBottom = false, radius = 26f)
        assertEquals(0f, edges.cutRadius, 0f)
    }

    @Test
    fun seamKeepsRimWhenPreviousRowLeaves() {
        edges.place(first, -79f, 1f, edgeTop = true, edgeBottom = false, radius = 26f)
        assertEquals(26f, edges.cutRadius, 0f)
        edges.place(last, 0f, 80f, edgeTop = false, edgeBottom = true, radius = 26f)
        edges.release(first)
        assertEquals(26f, edges.cutRadius, 0f)
    }

    @Test
    fun finalRowRoundsToHalfTheRemainingHeightThenClears() {
        edges.place(last, -70f, 10f, edgeTop = false, edgeBottom = true, radius = 26f)
        assertEquals(5f, edges.cutRadius, 0f)
        edges.place(last, -80f, 0f, edgeTop = false, edgeBottom = true, radius = 26f)
        assertEquals(0f, edges.cutRadius, 0f)
    }
}
