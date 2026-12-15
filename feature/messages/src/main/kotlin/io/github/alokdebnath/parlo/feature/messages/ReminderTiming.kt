package io.github.alokdebnath.parlo.feature.messages

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * When to remind about something due on [due]: the morning before, so there is a day to act; on
 * the day itself when the eve has passed; null when the day is gone.
 */
internal fun reminderTime(due: LocalDate, now: LocalDateTime): LocalDateTime? {
    val eve = due.minusDays(1).atTime(REMIND_HOUR, 0)
    val dayOf = due.atTime(REMIND_HOUR, 0)
    return when {
        eve.isAfter(now) -> eve
        dayOf.isAfter(now) -> dayOf
        due == now.toLocalDate() -> now.plusHours(1).withSecond(0).withNano(0)
        else -> null
    }
}

private const val REMIND_HOUR = 9
