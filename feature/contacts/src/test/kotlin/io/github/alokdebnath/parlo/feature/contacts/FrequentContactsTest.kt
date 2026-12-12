package io.github.alokdebnath.parlo.feature.contacts

import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallType
import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import org.junit.Assert.assertEquals
import org.junit.Test

class FrequentContactsTest {
    private val now = 1_000_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun call(number: String, daysAgo: Int) = CallLogEntry(
        id = number.hashCode().toLong() + daysAgo,
        number = number,
        presentation = NumberPresentation.Allowed,
        type = CallType.Outgoing,
        dateMillis = now - daysAgo * day,
        durationSeconds = 10,
        account = null,
        cachedName = null,
        cachedNumberLabel = null,
        cachedPhotoUri = null,
        isNew = false,
        isVideo = false,
        location = null,
    )

    private val phones = mapOf(
        1L to listOf(ContactPhone(1, "+44 20 7946 0000", "442079460000")),
        2L to listOf(ContactPhone(2, "555 1234", "5551234")),
        3L to listOf(ContactPhone(3, "+1 202 555 0111", "12025550111")),
    )

    @Test
    fun ranksByCallsInTheWindow() {
        val calls = listOf(
            call("020 7946 0000", 1),
            call("02079460000", 2),
            call("+442079460000", 3),
            call("5551234", 1),
            call("555-1234", 5),
            call("2025550111", 1),
            call("2025550111", 40),
            call("2025550111", 50),
        )
        assertEquals(listOf(1L, 2L), frequentContacts(calls, phones, now))
    }

    @Test
    fun leavesOutExcludedAndUnknownNumbers() {
        val calls = listOf(call("5551234", 1), call("5551234", 2), call("999888777", 1), call("999888777", 2))
        assertEquals(emptyList<Long>(), frequentContacts(calls, phones, now, exclude = setOf(2L)))
    }

    @Test
    fun capsTheList() {
        val many = (1L..8L).associateWith { listOf(ContactPhone(it, "70000000$it", "70000000$it")) }
        val calls = many.keys.flatMap { id -> listOf(call("70000000$id", 1), call("70000000$id", 2)) }
        assertEquals(5, frequentContacts(calls, many, now).size)
    }
}
