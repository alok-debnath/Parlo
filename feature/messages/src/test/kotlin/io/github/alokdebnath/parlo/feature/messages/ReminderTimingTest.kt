package io.github.alokdebnath.parlo.feature.messages

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderTimingTest {
    private val due = LocalDate.of(2026, 12, 18)

    @Test
    fun `reminds the morning before`() {
        assertEquals(LocalDateTime.of(2026, 12, 17, 9, 0), reminderTime(due, LocalDateTime.of(2026, 12, 10, 20, 0)))
    }

    @Test
    fun `on the eve after nine, reminds on the day`() {
        assertEquals(LocalDateTime.of(2026, 12, 18, 9, 0), reminderTime(due, LocalDateTime.of(2026, 12, 17, 15, 0)))
    }

    @Test
    fun `on the day after nine, in an hour, and never once the day is gone`() {
        assertEquals(LocalDateTime.of(2026, 12, 18, 13, 30), reminderTime(due, LocalDateTime.of(2026, 12, 18, 12, 30)))
        assertNull(reminderTime(due, LocalDateTime.of(2026, 12, 19, 8, 0)))
    }
}
