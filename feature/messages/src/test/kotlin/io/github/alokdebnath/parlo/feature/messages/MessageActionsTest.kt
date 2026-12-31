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
        peek = 60f,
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

    @Test
    fun `a bubble too tall to share the room shrinks until all of it shows over the card`() {
        val placement = place(rowTop = -400f, rowHeight = 1700f)
        assertTrue(placement.scale < 1f)
        assertFalse(placement.overlaps)
        val lift = 1700f * LIFT_SCALE / 2 * placement.scale
        assertEquals(100f, placement.rowTop - lift, 0.5f)
        assertEquals(placement.cardTop - 20f, placement.rowTop + 1700f * placement.scale + lift, 0.5f)
        assertEquals(2000f, placement.cardTop + 300f, 0f)
    }

    @Test
    fun `a very long bubble keeps its size to read and the card lies over it`() {
        val placement = place(rowTop = -400f, rowHeight = 2100f)
        assertTrue(placement.overlaps)
        val lift = 2100f * LIFT_SCALE / 2 * placement.scale
        // All of the bubble is in view, some of it above and below the card.
        assertEquals(100f, placement.rowTop - lift, 0.5f)
        assertEquals(2000f, placement.rowTop + 2100f * placement.scale + lift, 0.5f)
        assertEquals(1640f, placement.cardTop, 0.5f)
    }

    @Test
    fun `a bubble longer than the screen starts at its top`() {
        val placement = place(rowTop = -3000f, rowHeight = 6000f)
        assertTrue(placement.overlaps)
        assertEquals(0.75f, placement.scale, 0f)
        assertEquals(1640f, placement.cardTop, 0f)
    }

    @Test
    fun `a bubble partly scrolled out of sight comes back into view`() {
        val placement = place(rowTop = -100f, rowHeight = 600f)
        assertEquals(100f, placement.rowTop, 0f)
        assertEquals(720f, placement.cardTop, 0f)
        assertEquals(1f, placement.scale, 0f)
    }
}
