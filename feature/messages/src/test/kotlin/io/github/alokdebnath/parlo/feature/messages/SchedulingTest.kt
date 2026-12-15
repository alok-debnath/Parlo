package io.github.alokdebnath.parlo.feature.messages

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchedulingTest {
    @Test
    fun `tonight is offered only while it is still ahead`() {
        val afternoon = scheduleChoices(LocalDateTime.of(2026, 12, 15, 15, 0))
        assertTrue(afternoon.any { it.label == R.string.feature_messages_schedule_evening })
        val late = scheduleChoices(LocalDateTime.of(2026, 12, 15, 20, 45))
        assertFalse(late.any { it.label == R.string.feature_messages_schedule_evening })
    }

    @Test
    fun `tomorrow morning is nine the next day, and Monday isn't offered when it is tomorrow`() {
        val sunday = scheduleChoices(LocalDateTime.of(2026, 12, 13, 15, 0))
        assertEquals(
            LocalDateTime.of(2026, 12, 14, 9, 0),
            sunday.first {
                it.label ==
                    R.string.feature_messages_schedule_tomorrow
            }.at,
        )
        assertFalse(sunday.any { it.label == R.string.feature_messages_schedule_monday })
    }

    @Test
    fun `an excerpt starts near the match`() {
        val body = "A very long message that goes on and on before it finally mentions the parcel number 12345"
        assertTrue(excerpt(body, "parcel").startsWith("…"))
        assertEquals("short text", excerpt("short text", "text"))
    }
}
