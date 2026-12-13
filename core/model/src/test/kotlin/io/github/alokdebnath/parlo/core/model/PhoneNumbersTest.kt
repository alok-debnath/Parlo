package io.github.alokdebnath.parlo.core.model

import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import org.junit.Assert.assertEquals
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
    fun `digits and tails ignore punctuation and country codes`() {
        assertEquals("919876543210", "+91 (98765) 43-210".digitsOnly())
        assertEquals("6543210", "+91 98765 43210".numberTail(7))
        assertEquals("123", "1-2-3".numberTail(7))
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

    private fun entry(dateMillis: Long, durationSeconds: Long, id: Long = 1, number: String = "5551234567") =
        CallLogEntry(
            id = id,
            number = number,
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

    @Test
    fun `typed digits belong to the call they were typed in`() {
        val first = entry(1_000_000, 60, id = 1, number = "+91 98765 43210")
        val second = entry(1_300_000, 60, id = 2, number = "+91 98765 43210")
        val typed = SavedTypedDigits(1, "+91 98765 43210", callStartedAt = 1_020_000, digits = "1234")
        val later = SavedTypedDigits(2, "09876543210", callStartedAt = 1_310_000, digits = "99")
        assertEquals(mapOf(1L to typed, 2L to later), assignTypedDigits(listOf(second, first), listOf(typed, later)))
    }

    @Test
    fun `typed digits need the same number and a call around that time`() {
        val call = entry(1_000_000, 30, number = "+91 98765 43210")
        // Connected a little after the log's start (ringing), within the ring allowance: matches.
        val ringing = SavedTypedDigits(1, "+91 98765 43210", 1_000_000 + 100_000, "1")
        // Long after the call ended, or another number: no match.
        val late = SavedTypedDigits(2, "+91 98765 43210", 1_000_000 + 30_000 + 130_000, "2")
        val other = SavedTypedDigits(3, "+91 11111 11111", 1_010_000, "3")
        assertEquals(mapOf(1L to ringing), assignTypedDigits(listOf(call), listOf(ringing, late, other)))
        assertTrue(assignTypedDigits(emptyList(), listOf(ringing)).isEmpty())
    }

    @Test
    fun `the latest digits of a call win`() {
        val call = entry(1_000_000, 60, number = "5551234567")
        val early = SavedTypedDigits(1, "5551234567", 1_010_000, "1")
        val late = SavedTypedDigits(2, "5551234567", 1_030_000, "2")
        assertEquals(mapOf(1L to late), assignTypedDigits(listOf(call), listOf(early, late)))
    }

    @Test
    fun `digits saved without a number attach to no call`() {
        val call = entry(1_000_000, 60, number = "5551234567")
        val hidden = SavedTypedDigits(1, "", 1_010_000, "1234")
        assertTrue(assignTypedDigits(listOf(call), listOf(hidden)).isEmpty())
    }

    @Test
    fun `a note belongs to the call it was taken in`() {
        val first = entry(1_000_000, 60, id = 1, number = "+91 98765 43210")
        val second = entry(1_300_000, 60, id = 2, number = "+91 98765 43210")
        val one = SavedCallNote(1, "+91 98765 43210", callStartedAt = 1_020_000, text = "bring the file")
        val two = SavedCallNote(2, "09876543210", callStartedAt = 1_310_000, text = "call Sam")
        val other = SavedCallNote(3, "+91 11111 11111", callStartedAt = 1_010_000, text = "elsewhere")
        assertEquals(mapOf(1L to one, 2L to two), assignCallNotes(listOf(second, first), listOf(one, two, other)))
    }

    @Test
    fun `a note from a hidden caller only matches a call with no number`() {
        val named = entry(1_000_000, 60, id = 1, number = "5551234567")
        val hiddenCall = entry(1_000_000, 60, id = 2, number = "")
        val note = SavedCallNote(1, "", 1_010_000, "private")
        assertEquals(mapOf(2L to note), assignCallNotes(listOf(named, hiddenCall), listOf(note)))
        assertTrue(assignCallNotes(listOf(named), listOf(note)).isEmpty())
    }

    @Test
    fun `phone numbers are told from codes`() {
        listOf("+44", "+447700900123", "12345", "07700900123").forEach { assertTrue(it, looksLikePhoneNumber(it)) }
        listOf("", "+", "1234", "123#", "*21*", "12+345", "1+").forEach { assertFalse(it, looksLikePhoneNumber(it)) }
    }
}
