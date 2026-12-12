package io.github.alokdebnath.parlo.core.designsystem.format

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatTest {
    @Test
    fun formatsMinutesAndHours() {
        assertEquals("00:00", formatElapsed(0))
        assertEquals("01:05", formatElapsed(65))
        assertEquals("59:59", formatElapsed(3599))
        assertEquals("1:00:00", formatElapsed(3600))
        assertEquals("2:03:04", formatElapsed(7384))
        assertEquals("1:15:00", formatElapsed(4500))
    }
}
