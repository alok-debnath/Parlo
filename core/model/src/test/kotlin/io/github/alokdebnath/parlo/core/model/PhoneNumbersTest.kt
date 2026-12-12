package io.github.alokdebnath.parlo.core.model

import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumbersTest {
    @Test
    fun `numbers match on their last digits`() {
        assertTrue(samePhoneNumber("+91 98765 43210", "098765-43210"))
        assertFalse(samePhoneNumber("+91 98765 43210", "+91 98765 43211"))
        assertTrue(samePhoneNumber("121", "121"))
        assertFalse(samePhoneNumber("121", "5551121"))
        assertFalse(samePhoneNumber("", "121"))
    }

    @Test
    fun `a recording belongs to the call it started in`() {
        val call = entry(dateMillis = 1_000_000, durationSeconds = 60)
        assertTrue(assignedTo(call, recording(startMillis = 1_010_000)))
        assertFalse(assignedTo(call, recording(startMillis = 1_000_000 + 60_000 + 130_000)))
        assertFalse(assignedTo(call, recording(startMillis = 1_010_000, number = "999999999")))
    }

    @Test
    fun `back-to-back calls each keep their own recording`() {
        val first = entry(dateMillis = 1_000_000, durationSeconds = 30, id = 1)
        val second = entry(dateMillis = 1_040_000, durationSeconds = 30, id = 2)
        val early = recording(startMillis = 1_005_000)
        val late = recording(startMillis = 1_045_000)
        val assigned = assignRecordings(listOf(second, first), listOf(early, late))
        assertTrue(assigned[1] == listOf(early))
        assertTrue(assigned[2] == listOf(late))
    }

    private fun assignedTo(call: CallLogEntry, recording: Recording) =
        assignRecordings(listOf(call), listOf(recording))[call.id] == listOf(recording)

    private fun entry(dateMillis: Long, durationSeconds: Long, id: Long = 1) = CallLogEntry(
        id = id,
        number = "5551234567",
        presentation = NumberPresentation.Allowed,
        type = CallType.Incoming,
        dateMillis = dateMillis,
        durationSeconds = durationSeconds,
        account = null,
        cachedName = null,
        cachedNumberLabel = null,
        cachedPhotoUri = null,
        isNew = false,
        isVideo = false,
        location = null,
    )

    private fun recording(startMillis: Long, number: String = "+1 555 123 4567") = Recording(
        id = 1,
        phoneNumber = number,
        contactName = null,
        direction = CallDirection.Incoming,
        startedAt = Instant.fromEpochMilliseconds(startMillis),
        duration = 10.seconds,
        location = "/x.m4a",
        sizeBytes = 1,
    )
}
