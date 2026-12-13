package io.github.alokdebnath.parlo.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextMatchingTest {
    private fun query(text: String) = SearchQuery.parse(text)!!

    @Test
    fun foldKeepsLength() {
        assertEquals("jose alvarez", fold("José Álvarez"))
        assertEquals("Ǆ".length, fold("Ǆ").length)
    }

    @Test
    fun mergesOverlappingAndTouchingRanges() {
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

    @Test
    fun blankQueryParsesToNull() {
        assertNull(SearchQuery.parse("   "))
    }

    @Test
    fun nameMatchRanksPrefixBeforeWordPrefixBeforeSubstringBeforeFuzzy() {
        val kinds = listOf("Alan Zed", "Pam Alan", "Bob Malan", "Zed Alxn").map { query("alan").nameMatch(it)?.kind }
        assertEquals(listOf(MatchKind.Prefix, MatchKind.WordPrefix, MatchKind.Substring, MatchKind.Fuzzy), kinds)
        assertNull(query("alan").nameMatch("Grace Hopper"))
    }

    @Test
    fun nameMatchIgnoresAccentsAndReportsRangesInTheOriginal() {
        val match = query("alvar").nameMatch("José Álvarez")
        assertEquals(listOf(5..9), match?.ranges)
    }

    @Test
    fun numberQueryNeedsThreeDigits() {
        assertTrue(query("555").searchesNumbers)
        assertTrue(!query("55").searchesNumbers)
        assertTrue(!query("ada 555").searchesNumbers)
        assertTrue(!query("55").matchesNumber("555 1234"))
    }

    @Test
    fun numberMatchesIgnoreFormatting() {
        assertTrue(query("946 00").matchesNumber("+44 20 7946 0000"))
        assertTrue(!query("946 01").matchesNumber("+44 20 7946 0000"))
        assertTrue(query("(555)").matchesDigits("15551234"))
    }

    @Test
    fun numberRangesCoverTheTypedDigitsAsWritten() {
        assertEquals(listOf(8..13), query("946 00").numberRanges("+44 20 7946 0000"))
        assertTrue(query("999").numberRanges("555 1234").isEmpty())
        assertTrue(query("ada").numberRanges("555 1234").isEmpty())
        assertNotNull(query("555").numberRanges("555 1234").singleOrNull())
    }

    @Test
    fun aQueryWithLettersAndDigitsIsNotANumberSearch() {
        val mixed = query("ada 555")
        assertEquals("", mixed.digits)
        assertTrue(!mixed.matchesNumber("555 1234"))
        assertTrue(mixed.numberRanges("555 1234").isEmpty())
        assertEquals(MatchKind.Prefix, mixed.nameMatch("Ada 555 Cafe")?.kind)
    }
}
