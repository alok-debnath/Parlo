package io.github.alokdebnath.parlo.feature.recordings

import io.github.alokdebnath.parlo.core.data.util.toLocalDate
import java.time.LocalDate
import java.time.ZoneId

/** One day's [items], in the order they were given. */
data class DaySection<T>(val day: LocalDate, val items: List<T>)

/** Groups [items], newest first as given, by the day [millisOf] says each happened. */
internal fun <T> groupByDay(
    items: List<T>,
    zone: ZoneId = ZoneId.systemDefault(),
    millisOf: (T) -> Long,
): List<DaySection<T>> = items.groupBy { millisOf(it).toLocalDate(zone) }.map { (day, group) -> DaySection(day, group) }
