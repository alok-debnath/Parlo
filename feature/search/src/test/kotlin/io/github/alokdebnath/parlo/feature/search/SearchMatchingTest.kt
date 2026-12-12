package io.github.alokdebnath.parlo.feature.search

import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallType
import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchMatchingTest {
    private fun contact(id: Long, name: String) =
        ContactSummary(id, "k$id", name, name, null, starred = false, hasPhoneNumber = true)

    private fun phone(id: Long, number: String) = ContactPhone(id, number, number.filter(Char::isDigit))

    private fun call(id: Long, number: String, at: Long, type: CallType = CallType.Outgoing) = CallLogEntry(
        id, number, NumberPresentation.Allowed, type, at, 10, null, null, null, null,
        isNew = false, isVideo = false, location = null,
    )

    private val contacts = listOf(
        contact(1, "Ada Lovelace"),
        contact(2, "José Álvarez"),
        contact(3, "Grace Hopper"),
        contact(4, "Alan Turing"),
        contact(5, "Margaret Hamilton"),
    )
    private val phones = listOf(
        phone(1, "+44 20 7946 0000"),
        phone(2, "555 1234"),
        phone(3, "555 9876"),
        phone(4, "+1 202 555 0111"),
    )
    private val calls = listOf(
        call(10, "+442079460000", 5000),
        call(11, "02079460000", 4000, CallType.Missed),
        call(12, "+442079460000", 3000),
        call(13, "+91 98765 43210", 2000),
        call(14, "+91 98765 43210", 1000),
    )
    private val index = SearchIndex(contacts, phones, calls)

    private fun names(query: String) = index.search(query).contacts.map { it.contact.name }

    @Test
    fun blankQueryFindsNothing() {
        assertTrue(index.search("  ").isEmpty)
    }

    @Test
    fun ignoresCaseAndAccentsBothWays() {
        assertEquals(listOf("José Álvarez"), names("jose"))
        assertEquals(listOf("José Álvarez"), names("ÁLVAR"))
        assertEquals(listOf("José Álvarez"), names("josé"))
    }

    @Test
    fun foldKeepsLength() {
        assertEquals("jose alvarez", fold("José Álvarez"))
        assertEquals("Ǆ".length, fold("Ǆ").length)
    }

    @Test
    fun matchesTheStartOfAnyWord() {
        assertEquals(listOf("Ada Lovelace"), names("love"))
        assertEquals(MatchKind.WordPrefix, index.search("love").contacts.single().kind)
    }

    @Test
    fun matchesInsideAWord() {
        val hit = index.search("ing").contacts.single()
        assertEquals("Alan Turing", hit.contact.name)
        assertEquals(MatchKind.Substring, hit.kind)
        assertEquals(listOf(8..10), hit.highlights)
    }

    @Test
    fun highlightsTheMatchedWord() {
        val hit = index.search("hop").contacts.single()
        assertEquals(listOf(6..8), hit.highlights)
    }

    @Test
    fun forgivesTyposByQueryLength() {
        // 4 to 6 characters: one edit.
        assertEquals("Alan Turing", names("alna").first())
        assertEquals(listOf("Grace Hopper"), names("grcae"))
        assertEquals(listOf("Grace Hopper"), names("graec"))
        assertEquals(listOf("Grace Hopper"), names("gracw"))
        // Two edits is too many for a 5-letter query.
        assertTrue(names("gxcaw").isEmpty())
        // 7 or more characters: two edits.
        assertEquals(listOf("Margaret Hamilton"), names("magrraet"))
        assertEquals(listOf("Margaret Hamilton"), names("hamiltno"))
        // Short queries get no typo tolerance.
        assertTrue(names("adz").isEmpty())
    }

    @Test
    fun typoAgainstAWordPrefixOfTheSameLength() {
        // A swap inside the first letters of a longer word still matches.
        assertEquals(listOf("Margaret Hamilton"), names("hamitl"))
        assertEquals(listOf("Margaret Hamilton"), names("mraga"))
    }

    @Test
    fun multiWordQueryNeedsEveryWord() {
        assertEquals(listOf("Ada Lovelace"), names("ada lov"))
        assertEquals(MatchKind.Prefix, index.search("ada lov").contacts.single().kind)
        assertEquals(listOf("Ada Lovelace"), names("lov ada"))
        assertTrue(names("ada hop").isEmpty())
    }

    @Test
    fun ranksPrefixThenWordPrefixThenSubstringThenFuzzyThenNumber() {
        val ranked = SearchIndex(
            listOf(
                contact(1, "Zed Alxn"),
                contact(2, "Bob Malan"),
                contact(3, "Pam Alan"),
                contact(4, "Alan Zed"),
                contact(5, "Num Berry"),
            ),
            listOf(phone(5, "5550")),
            emptyList(),
        )
        val kinds = ranked.search("alan").contacts.map { it.contact.name to it.kind }
        assertEquals(
            listOf(
                "Alan Zed" to MatchKind.Prefix,
                "Pam Alan" to MatchKind.WordPrefix,
                "Bob Malan" to MatchKind.Substring,
                "Zed Alxn" to MatchKind.Fuzzy,
            ),
            kinds,
        )
    }

    @Test
    fun numberMatchesRankLast() {
        val ranked = SearchIndex(
            listOf(contact(1, "Number Nine"), contact(2, "Nina")),
            listOf(phone(1, "555 123"), phone(2, "555 9999")),
            emptyList(),
        ).search("555")
        assertEquals(listOf("Nina", "Number Nine"), ranked.contacts.map { it.contact.name })
        assertTrue(ranked.contacts.all { it.kind == MatchKind.Number })
    }

    @Test
    fun matchesDigitsInsideANumber() {
        val result = index.search("946 00").contacts.single()
        assertEquals("Ada Lovelace", result.contact.name)
        assertEquals(MatchKind.Number, result.kind)
        assertEquals("+44 20 7946 0000", result.number)
        assertTrue(result.highlights.isEmpty())
        assertEquals(listOf("Alan Turing"), names("+1 202 555"))
    }

    @Test
    fun numberQueryNeedsThreeDigits() {
        assertTrue(names("55").isEmpty())
        assertEquals(3, names("555").size)
    }

    @Test
    fun nameMatchKeepsTheFirstNumberToCall() {
        assertEquals("555 1234", index.search("jose").contacts.single().number)
    }

    @Test
    fun contactShowsItsTwoNewestCallsAcrossNumberFormats() {
        val calls = index.search("ada").contacts.single().recentCalls
        assertEquals(listOf(10L, 11L), calls.map { it.id })
    }

    @Test
    fun recentCallsOfUnsavedNumbersMatchTypedDigits() {
        val result = index.search("98765")
        assertTrue(result.contacts.isEmpty())
        assertEquals(listOf(13L), result.unsavedCalls.map { it.id })
    }

    @Test
    fun savedNumbersAreNotListedAsUnsavedCalls() {
        assertTrue(index.search("2079460").unsavedCalls.isEmpty())
    }

    @Test
    fun lettersNeverSearchNumbers() {
        assertTrue(index.search("zzz").unsavedCalls.isEmpty())
        assertNull(index.search("zzz").contacts.firstOrNull())
    }

    private fun named(id: Long, number: String, at: Long, name: String?) = call(id, number, at).copy(cachedName = name)

    @Test
    fun unsavedCallsMatchTheirCachedName() {
        val withNames = SearchIndex(
            contacts,
            phones,
            listOf(named(20, "+91 11111 22222", 100, "Plumber Raj"), named(21, "+91 33333 44444", 90, null)),
        )
        assertEquals(listOf(20L), withNames.search("raj").unsavedCalls.map { it.id })
        assertEquals(listOf(20L), withNames.search("plumbr").unsavedCalls.map { it.id })
        assertEquals(listOf(20L), withNames.search("11111").unsavedCalls.map { it.id })
        assertTrue(withNames.search("zed").unsavedCalls.isEmpty())
    }

    @Test
    fun callsWithoutANumberAreNeverListed() {
        val result = SearchIndex(
            contacts,
            phones + ContactPhone(5, "ext", ""),
            listOf(named(30, "", 100, "Private Pete"), call(31, "", 90)),
        )
        assertTrue(result.search("pete").unsavedCalls.isEmpty())
        assertTrue(result.search("555").unsavedCalls.isEmpty())
        // A contact number with no digits does not collect those calls.
        assertTrue(result.search("margaret").contacts.single().recentCalls.isEmpty())
    }

    @Test
    fun overlappingHighlightsAreMerged() {
        val hit = index.search("al alan").contacts.first { it.contact.id == 4L }
        assertEquals("Alan Turing", hit.contact.name)
        assertEquals(listOf(0..3), hit.highlights)
        assertEquals(listOf(0..5, 8..9), mergeRanges(listOf(8..9, 0..3, 2..5)))
        assertEquals(listOf(0..4), mergeRanges(listOf(0..1, 2..4)))
    }

    @Test
    fun editDistanceCountsASwapAsOneEdit() {
        assertEquals(1, EditDistance().between("ab", "ba", 2))
        assertEquals(1, EditDistance().between("grace", "grcae", 2))
        assertEquals(2, EditDistance().between("kitten", "xittan", 3))
        assertEquals(3, EditDistance().between("abcdef", "uvwxyz", 2))
    }
}
