package io.github.alokdebnath.parlo.feature.incall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StaggeredTest {
    @Test
    fun allItemsStartHiddenAndEndShown() {
        repeat(12) { order ->
            assertEquals(0f, staggered(0f, order, 12, 0.4f), 0f)
            assertEquals(1f, staggered(1f, order, 12, 0.4f), 0f)
        }
    }

    @Test
    fun laterItemsTrailEarlierOnes() {
        val shares = (0 until 12).map { staggered(0.5f, it, 12, 0.4f) }
        assertTrue(shares.zipWithNext().all { (a, b) -> a >= b })
        assertTrue(shares.first() > shares.last())
    }

    @Test
    fun lastItemWaitsForTheWholeSpread() {
        assertEquals(0f, staggered(0.4f, 11, 12, 0.4f), 0f)
        assertTrue(staggered(0.41f, 11, 12, 0.4f) > 0f)
    }

    @Test
    fun overshootIsClamped() {
        assertEquals(1f, staggered(1.08f, 0, 6, 0.3f), 0f)
        assertEquals(0f, staggered(-0.05f, 5, 6, 0.3f), 0f)
    }

    @Test
    fun noSpreadOrSingleItemFollowsProgress() {
        assertEquals(0.3f, staggered(0.3f, 0, 1, 0.4f), 0f)
        assertEquals(0.3f, staggered(0.3f, 4, 6, 0f), 0f)
    }
}
