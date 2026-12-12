package io.github.alokdebnath.parlo.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Test

class MenuHitTest {
    private val tops = intArrayOf(10, 58, 106)
    private val bottoms = intArrayOf(58, 106, 154)

    @Test
    fun picksRowContainingY() {
        assertEquals(0, menuRowAt(10f, tops, bottoms))
        assertEquals(1, menuRowAt(60f, tops, bottoms))
        assertEquals(2, menuRowAt(153f, tops, bottoms))
    }

    @Test
    fun boundaryBelongsToNextRow() {
        assertEquals(1, menuRowAt(58f, tops, bottoms))
    }

    @Test
    fun outsideIsMinusOne() {
        assertEquals(-1, menuRowAt(9f, tops, bottoms))
        assertEquals(-1, menuRowAt(154f, tops, bottoms))
        assertEquals(-1, menuRowAt(5f, IntArray(0), IntArray(0)))
    }
}
