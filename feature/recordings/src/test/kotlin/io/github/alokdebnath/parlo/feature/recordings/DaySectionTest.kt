package io.github.alokdebnath.parlo.feature.recordings

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class DaySectionTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    private data class Item(val id: Int, val day: LocalDate, val time: LocalTime) {
        fun millis(zone: ZoneId) = day.atTime(time).atZone(zone).toInstant().toEpochMilli()
    }

    @Test
    fun `groups by calendar day in the given zone, keeping the order`() {
        val monday = LocalDate.of(2026, 12, 7)
        val tuesday = monday.plusDays(1)
        val sections = groupByDay(
            listOf(
                Item(2, tuesday, LocalTime.of(0, 5)),
                Item(3, monday, LocalTime.of(23, 55)),
                Item(1, monday, LocalTime.of(9, 0)),
            ),
            zone,
        ) { it.millis(zone) }
        assertEquals(listOf(tuesday, monday), sections.map { it.day })
        assertEquals(listOf(listOf(2), listOf(3, 1)), sections.map { section -> section.items.map { it.id } })
    }

    @Test
    fun `no items, no sections`() {
        assertEquals(emptyList<DaySection<Item>>(), groupByDay(emptyList<Item>(), zone) { 0L })
    }
}
