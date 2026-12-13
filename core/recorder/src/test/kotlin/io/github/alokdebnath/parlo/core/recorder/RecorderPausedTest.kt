package io.github.alokdebnath.parlo.core.recorder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecorderPausedTest {
    @Test
    fun `paired but down is paused`() {
        assertTrue(isPaused(RecorderAvailability.Stopped, stoppedByUser = false))
    }

    @Test
    fun `stopped on purpose is not paused`() {
        assertFalse(isPaused(RecorderAvailability.Stopped, stoppedByUser = true))
    }

    @Test
    fun `other states are not paused`() {
        for (a in listOf(RecorderAvailability.NotPaired, RecorderAvailability.Starting, RecorderAvailability.Running)) {
            assertFalse(isPaused(a, stoppedByUser = false))
        }
    }
}
