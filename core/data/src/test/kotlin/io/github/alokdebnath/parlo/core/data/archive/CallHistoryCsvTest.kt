package io.github.alokdebnath.parlo.core.data.archive

import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallType
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import org.junit.Assert.assertEquals
import org.junit.Test

class CallHistoryCsvTest {
    private fun call(number: String, cachedName: String? = null) = CallLogEntry(
        id = 1,
        number = number,
        presentation = NumberPresentation.Allowed,
        type = CallType.Missed,
        dateMillis = 0,
        durationSeconds = 42,
        account = null,
        cachedName = cachedName,
        cachedNumberLabel = null,
        cachedPhotoUri = null,
        isNew = false,
        isVideo = false,
        location = null,
    )

    private fun csv(calls: List<CallLogEntry>, nameFor: (CallLogEntry) -> String? = { null }) =
        StringBuilder().also { CallHistoryCsv.write(it, calls, nameFor) }.toString().lines()

    @Test
    fun writesHeaderAndOneLinePerCall() {
        val lines = csv(listOf(call("+911234")))
        assertEquals(CallHistoryCsv.HEADER, lines[0])
        assertEquals("1970-01-01T00:00:00Z,+911234,,Missed,42,", lines[1])
    }

    @Test
    fun neutralisesFieldsThatLookLikeFormulas() {
        val lines = csv(listOf(call("1")), nameFor = { "=HYPERLINK(\"x\")" })
        assertEquals("1970-01-01T00:00:00Z,1,\"'=HYPERLINK(\"\"x\"\")\",Missed,42,", lines[1])
    }

    @Test
    fun prefersTheGivenNameOverTheCachedOne() {
        val lines = csv(listOf(call("1", cachedName = "Old")), nameFor = { "New" })
        assertEquals("1970-01-01T00:00:00Z,1,New,Missed,42,", lines[1])
    }

    @Test
    fun quotesFieldsWithCommasAndQuotes() {
        val lines = csv(listOf(call("1", cachedName = "Doe, \"J\"")))
        assertEquals("1970-01-01T00:00:00Z,1,\"Doe, \"\"J\"\"\",Missed,42,", lines[1])
    }
}
