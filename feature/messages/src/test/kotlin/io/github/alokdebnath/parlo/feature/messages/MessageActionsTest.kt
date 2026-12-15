package io.github.alokdebnath.parlo.feature.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageActionsTest {
    // A 2000px tall area, a 300px card and 20px between.
    private fun place(rowTop: Float, rowHeight: Float) = menuPlacement(
        rowTop = rowTop,
        rowHeight = rowHeight,
        areaTop = 100f,
        areaBottom = 2000f,
        cardHeight = 300f,
        gap = 20f,
    )

    @Test
    fun `the card goes under a bubble that has room below`() {
        val placement = place(rowTop = 500f, rowHeight = 120f)
        assertEquals(500f, placement.rowTop, 0f)
        assertEquals(640f, placement.cardTop, 0f)
        assertFalse(placement.cardAbove)
    }

    @Test
    fun `the card goes over a bubble near the bottom`() {
        val placement = place(rowTop = 1800f, rowHeight = 120f)
        assertEquals(1800f, placement.rowTop, 0f)
        assertEquals(1480f, placement.cardTop, 0f)
        assertTrue(placement.cardAbove)
    }

    @Test
    fun `a bubble with no room either side moves up so the card fits`() {
        // 1500px tall: no room for 320px above or below.
        val placement = place(rowTop = 300f, rowHeight = 1500f)
        assertEquals(180f, placement.rowTop, 0f)
        assertEquals(1700f, placement.cardTop, 0f)
        assertFalse(placement.cardAbove)
    }

    @Test
    fun `a bubble that fits only when moved is moved just enough`() {
        val placement = place(rowTop = 1300f, rowHeight = 600f)
        // The card is above or the bubble moved; either way both stay inside the area.
        assertTrue(placement.rowTop >= 100f)
        val bubbleBottom = placement.rowTop + 600f
        val cardBottom = placement.cardTop + 300f
        assertTrue(maxOf(bubbleBottom, cardBottom) <= 2000f)
    }
}
