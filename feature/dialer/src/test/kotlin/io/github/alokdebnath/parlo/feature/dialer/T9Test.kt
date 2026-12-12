package io.github.alokdebnath.parlo.feature.dialer

import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class T9Test {
    private val ada =
        ContactSummary(1, "a", "Ada Lovelace", "Lovelace, Ada", null, starred = false, hasPhoneNumber = true)
    private val grace =
        ContactSummary(2, "g", "Grace Hopper", "Hopper, Grace", null, starred = false, hasPhoneNumber = true)
    private val contacts = listOf(ada, grace)
    private val phones = listOf(
        ContactPhone(1, "+44 20 7946 0000", "442079460000"),
        ContactPhone(2, "555 1234", "5551234"),
    )

    @Test
    fun namesBecomeDigits() {
        assertEquals(listOf("232", "56835223"), t9Words("Ada Lovelace"))
        assertEquals(listOf("232"), t9Words("Adá"))
    }

    @Test
    fun matchesTheStartOfAnyWord() {
        assertEquals(listOf(1L), KeypadIndex(contacts, phones).matches("568").map { it.contact.id })
        assertEquals(listOf(2L), KeypadIndex(contacts, phones).matches("4677").map { it.contact.id })
    }

    @Test
    fun matchesAcrossWords() {
        // "Ada L" typed as 232 5
        assertEquals(listOf(1L), KeypadIndex(contacts, phones).matches("2325").map { it.contact.id })
    }

    @Test
    fun matchesDigitsInsideNumbers() {
        val matches = KeypadIndex(contacts, phones).matches("1234")
        assertEquals(listOf(2L), matches.map { it.contact.id })
        assertTrue(matches.none { it.matchedName })
    }

    @Test
    fun nothingForEmptyInput() {
        assertTrue(KeypadIndex(contacts, phones).matches("").isEmpty())
    }

    @Test
    fun matchedIndicesPointAtTheSpelledLetters() {
        assertEquals(listOf(4, 5, 6), t9MatchedIndices("Ada Lovelace", "568"))
        assertEquals(listOf(0, 1, 2, 4), t9MatchedIndices("Ada Lovelace", "2325"))
        assertEquals(listOf(0), t9MatchedIndices("Ádám", "2"))
        assertEquals(emptyList<Int>(), t9MatchedIndices("Ada Lovelace", "99"))
    }
}
