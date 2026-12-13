package io.github.alokdebnath.parlo.core.recorder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecorderPausedTest {
    @Test
    fun `set up but down is paused`() {
        assertTrue(RecorderAvailability.Stopped.isPaused)
    }

    @Test
    fun `other states are not paused`() {
        for (a in listOf(RecorderAvailability.NotSetUp, RecorderAvailability.Starting, RecorderAvailability.Running)) {
            assertFalse(a.isPaused)
        }
    }
}
