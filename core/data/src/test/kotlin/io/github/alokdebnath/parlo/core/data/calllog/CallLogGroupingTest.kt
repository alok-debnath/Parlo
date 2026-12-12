package io.github.alokdebnath.parlo.core.data.calllog

import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallType
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class CallLogGroupingTest {
    private val zone = ZoneOffset.UTC

    private fun call(id: Long, number: String, type: CallType, at: LocalDateTime) = CallLogEntry(
        id = id,
        number = number,
        presentation = NumberPresentation.Allowed,
        type = type,
        dateMillis = at.toInstant(zone).toEpochMilli(),
        durationSeconds = 0,
        account = null,
        cachedName = null,
        cachedNumberLabel = null,
        cachedPhotoUri = null,
        isNew = false,
        isVideo = false,
        location = null,
    )

    private val noon = LocalDateTime.of(2026, 12, 12, 12, 0)

    @Test
    fun consecutiveCallsFromOneNumberOnOneDayGroup() {
        val calls = listOf(
            call(3, "100", CallType.Outgoing, noon),
            call(2, "100", CallType.Incoming, noon.minusHours(1)),
            call(1, "200", CallType.Incoming, noon.minusHours(2)),
        )

        assertEquals(listOf(2, 1), groupCalls(calls, zone).map { it.count })
    }

    @Test
    fun missedCallsDoNotHideInAnsweredGroups() {
        val calls = listOf(
            call(2, "100", CallType.Missed, noon),
            call(1, "100", CallType.Incoming, noon.minusHours(1)),
        )

        assertEquals(listOf(1, 1), groupCalls(calls, zone).map { it.count })
    }

    @Test
    fun callsOnDifferentDaysDoNotGroup() {
        val calls = listOf(
            call(2, "100", CallType.Incoming, noon),
            call(1, "100", CallType.Incoming, noon.minusDays(1)),
        )

        assertEquals(2, groupCalls(calls, zone).size)
    }

    @Test
    fun privateNumbersNeverGroup() {
        val calls = listOf(
            call(2, "", CallType.Incoming, noon),
            call(1, "", CallType.Incoming, noon.minusMinutes(5)),
        )

        assertEquals(2, groupCalls(calls, zone).size)
    }
}
