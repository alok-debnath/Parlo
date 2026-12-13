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
        assertEquals(listOf(1L), KeypadIndex(contacts, phones, "US").matches("568").map { it.contact.id })
        assertEquals(listOf(2L), KeypadIndex(contacts, phones, "US").matches("4677").map { it.contact.id })
    }

    @Test
    fun matchesAcrossWords() {
        // "Ada L" typed as 232 5
        assertEquals(listOf(1L), KeypadIndex(contacts, phones, "US").matches("2325").map { it.contact.id })
    }

    @Test
    fun matchesDigitsInsideNumbers() {
        val matches = KeypadIndex(contacts, phones, "US").matches("1234")
        assertEquals(listOf(2L), matches.map { it.contact.id })
        assertTrue(matches.none { it.matchedName })
    }

    @Test
    fun nothingForEmptyInput() {
        assertTrue(KeypadIndex(contacts, phones, "US").matches("").isEmpty())
    }

    @Test
    fun matchedIndicesPointAtTheSpelledLetters() {
        assertEquals(listOf(4, 5, 6), t9MatchedIndices("Ada Lovelace", "568"))
        assertEquals(listOf(0, 1, 2, 4), t9MatchedIndices("Ada Lovelace", "2325"))
        assertEquals(listOf(0), t9MatchedIndices("Ádám", "2"))
        assertEquals(emptyList<Int>(), t9MatchedIndices("Ada Lovelace", "99"))
    }

    private fun person(id: Long, name: String, starred: Boolean = false) =
        ContactSummary(id, "k$id", name, name, null, starred = starred, hasPhoneNumber = true)

    private fun ids(index: KeypadIndex, typed: String) = index.matches(typed).map { it.contact.id }

    @Test
    fun nameStartBeatsNumbersContainingTheDigitsLater() {
        val index = KeypadIndex(
            listOf(person(1, "Aaron"), person(2, "Mom")),
            listOf(
                ContactPhone(1, "+91 98 666 1234", "91986661234"),
                ContactPhone(2, "+91 90001 00000", "919000100000"),
            ),
            "IN",
        )
        val matches = index.matches("666")
        assertEquals(listOf(2L, 1L), matches.map { it.contact.id })
        assertTrue(matches[0].matchedName)
        assertTrue(!matches[1].matchedName)
    }

    @Test
    fun wholeNameStartBeatsLaterWordThenShorterName() {
        val index = KeypadIndex(
            listOf(person(1, "Zed Mom"), person(2, "Momentum"), person(3, "Mom")),
            listOf(ContactPhone(1, "1", "1"), ContactPhone(2, "2", "2"), ContactPhone(3, "3", "3")),
            "US",
        )
        assertEquals(listOf(3L, 2L, 1L), ids(index, "666"))
    }

    @Test
    fun starredBreaksTiesBetweenEqualMatches() {
        val index = KeypadIndex(
            listOf(person(1, "Mom"), person(2, "Moo", starred = true)),
            listOf(ContactPhone(1, "1", "1"), ContactPhone(2, "2", "2")),
            "US",
        )
        assertEquals(listOf(2L, 1L), ids(index, "666"))
    }

    @Test
    fun numberStartIgnoresCountryCodeAndTrunkZero() {
        val index = KeypadIndex(
            listOf(person(1, "Ravi")),
            listOf(ContactPhone(1, "+91 90765 43210", "919076543210")),
            "IN",
        )
        assertEquals(listOf(1L), ids(index, "907")) // national number
        assertEquals(listOf(1L), ids(index, "9076543")) // longer national prefix
        assertEquals(listOf(1L), ids(index, "91907")) // with country code
        assertEquals(listOf(1L), ids(index, "0907")) // with trunk 0
        assertEquals(listOf(1L), ids(index, "0091907")) // with international prefix
        assertTrue(index.matches("907").none { it.matchedName })
    }

    @Test
    fun numberSavedWithoutCountryCodeUsesPhoneRegion() {
        val index = KeypadIndex(listOf(person(1, "Ravi")), listOf(ContactPhone(1, "090765 43210", "09076543210")), "IN")
        assertEquals(listOf(1L), ids(index, "907"))
        assertEquals(listOf(1L), ids(index, "91907"))
    }

    @Test
    fun nameStartBeatsNumberStart() {
        val index = KeypadIndex(
            listOf(person(1, "Ravi"), person(2, "Mom")),
            listOf(ContactPhone(1, "+91 66612 34567", "916661234567"), ContactPhone(2, "555", "555")),
            "IN",
        )
        assertEquals(listOf(2L, 1L), ids(index, "666"))
    }

    @Test
    fun numberStartBeatsDigitsInsideANumber() {
        val index = KeypadIndex(
            listOf(person(1, "Inside"), person(2, "Start")),
            listOf(ContactPhone(1, "+1 555 1234", "15551234"), ContactPhone(2, "+1 123 555 0000", "11235550000")),
            "US",
        )
        assertEquals(listOf(2L, 1L), ids(index, "123"))
    }

    @Test
    fun shortDigitsOnlyMatchInsideNumbersNotAsStart() {
        val index =
            KeypadIndex(listOf(person(1, "Ravi")), listOf(ContactPhone(1, "+91 90765 43210", "919076543210")), "IN")
        assertEquals(listOf(1L), ids(index, "07")) // inside the number, 2 digits
        assertTrue(ids(index, "9").isEmpty())
    }

    private fun range(index: KeypadIndex, typed: String, number: String? = null) =
        index.matches(typed).first { number == null || it.number == number }.digitRange

    @Test
    fun highlightFollowsTheFormThatMatched() {
        val saved = KeypadIndex(listOf(person(1, "Ravi")), listOf(ContactPhone(1, "9076543210", "9076543210")), "IN")
        // Typed with the country code: only the digits the number has are covered.
        assertEquals(0..2, range(saved, "91907"))
        // Typed with a trunk 0.
        assertEquals(0..2, range(saved, "0907"))
        val international =
            KeypadIndex(listOf(person(1, "Ravi")), listOf(ContactPhone(1, "+91 91919 00000", "919191900000")), "IN")
        // The literal start wins over the same digits later in the national number.
        assertEquals(0..2, range(international, "919"))
    }

    @Test
    fun highlightForDigitsInsideANumber() {
        val index =
            KeypadIndex(listOf(person(1, "Aaron")), listOf(ContactPhone(1, "+91 98 666 1234", "91986661234")), "IN")
        assertEquals(4..6, range(index, "666"))
    }

    @Test
    fun nameMatchesCarryNoNumberHighlight() {
        val index =
            KeypadIndex(listOf(person(1, "Mom")), listOf(ContactPhone(1, "+1 666 000 1111", "16660001111")), "US")
        val match = index.matches("666").single()
        assertTrue(match.matchedName)
        assertEquals(null, match.digitRange)
    }

    @Test
    fun aContactMatchingByNameAndNumberIsListedOncePerNumberAsAName() {
        val index = KeypadIndex(listOf(person(1, "Mom")), listOf(ContactPhone(1, "666 1234", "6661234")), "US")
        val matches = index.matches("666")
        assertEquals(1, matches.size)
        assertTrue(matches.single().matchedName)
    }

    @Test
    fun oneContactWithTwoNumbersListsTheStartMatchBeforeTheInsideMatch() {
        val index = KeypadIndex(
            listOf(person(1, "Ravi")),
            listOf(
                ContactPhone(1, "+1 555 123 9999", "15551239999"),
                ContactPhone(1, "+1 123 555 0000", "11235550000"),
            ),
            "US",
        )
        assertEquals(listOf("+1 123 555 0000", "+1 555 123 9999"), index.matches("123").map { it.number })
        assertEquals(listOf(1..3, 4..6), index.matches("123").map { it.digitRange })
    }

    @Test
    fun startFormsForDialStringsGarbageAndExtensions() {
        assertEquals(listOf("21"), numberStartForms("*#21#", "IN").map { it.digits })
        assertEquals(listOf("5551"), numberStartForms("555,1", "US").map { it.digits })
        assertEquals("123", numberStartForms("abc-123", "US").first().digits)
        assertEquals(listOf(""), numberStartForms("", "US").map { it.digits })
        // An unknown region falls back to what is saved.
        assertEquals(listOf("5551234"), numberStartForms("555 1234", "ZZ").map { it.digits })
        // An extension doesn't break the national number.
        val forms = numberStartForms("+1 650 253 0000 x123", "US").map { it.digits }
        assertTrue("6502530000" in forms)
        assertTrue("16502530000" in forms)
    }

    @Test
    fun formsCoverCountryCodeTrunkAndInternationalPrefix() {
        val forms = numberStartForms("+91 90765 43210", "IN").map { it.digits }
        assertEquals(listOf("919076543210", "9076543210", "09076543210", "00919076543210"), forms)
    }
}
