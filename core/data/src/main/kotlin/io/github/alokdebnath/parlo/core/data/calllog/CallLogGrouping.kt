package io.github.alokdebnath.parlo.core.data.calllog

import io.github.alokdebnath.parlo.core.data.util.toLocalDate
import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallLogGroup
import io.github.alokdebnath.parlo.core.model.CallType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Groups calls in a row from the same number on the same day, as One UI's Recents does.
 * Missed calls only group with missed calls, so they never hide inside an answered group.
 */
fun groupCalls(calls: List<CallLogEntry>, zone: ZoneId = ZoneId.systemDefault()): List<CallLogGroup> {
    val groups = mutableListOf<MutableList<CallLogEntry>>()
    var headDay: LocalDate? = null
    for (call in calls) {
        val current = groups.lastOrNull()
        val head = current?.first()
        val day = call.day(zone)
        if (head != null &&
            head.number == call.number &&
            head.number.isNotEmpty() &&
            head.type.isMissedLike() == call.type.isMissedLike() &&
            headDay == day
        ) {
            current.add(call)
        } else {
            groups.add(mutableListOf(call))
            headDay = day
        }
    }
    return groups.map(::CallLogGroup)
}

private fun CallType.isMissedLike() = this == CallType.Missed || this == CallType.Rejected

fun CallLogEntry.day(zone: ZoneId = ZoneId.systemDefault()): LocalDate = dateMillis.toLocalDate(zone)
