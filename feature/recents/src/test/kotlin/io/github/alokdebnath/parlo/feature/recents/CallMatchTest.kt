package io.github.alokdebnath.parlo.feature.recents

import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallLogGroup
import io.github.alokdebnath.parlo.core.model.CallType
import io.github.alokdebnath.parlo.core.model.MatchKind
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import io.github.alokdebnath.parlo.core.model.SearchQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallMatchTest {
    private fun call(id: Long, number: String, cachedName: String? = null) = CallLogEntry(
        id, number, NumberPresentation.Allowed, CallType.Incoming, 1000 - id, 10, null, cachedName, null, null,
        isNew = false, isVideo = false, location = null,
    )

    private fun group(id: Long, number: String, cachedName: String? = null) =
        CallLogGroup(listOf(call(id, number, cachedName)))

    private fun query(text: String) = SearchQuery.parse(text)!!

    @Test
    fun matchesTheResolvedNameBeforeTheCachedOne() {
        val entry = call(1, "5551234", cachedName = "Old Name")
        val match = matchCall(query("ada"), entry, mapOf("5551234" to "Ada Lovelace"))
        assertEquals(MatchKind.Prefix, match?.kind)
        assertEquals(listOf(0..2), match?.nameRanges)
        assertNull(matchCall(query("old"), entry, mapOf("5551234" to "Ada Lovelace")))
    }

    @Test
    fun fallsBackToTheCachedName() {
        val match = matchCall(query("love"), call(1, "5551234", "Ada Lovelace"), emptyMap())
        assertEquals(MatchKind.WordPrefix, match?.kind)
        assertEquals(listOf(4..7), match?.nameRanges)
    }

    @Test
    fun matchesDigitsIgnoringFormattingAndHighlightsAsWritten() {
        val match = matchCall(query("946 00"), call(1, "+44 20 7946 0000"), emptyMap())
        assertEquals(MatchKind.Number, match?.kind)
        assertEquals(listOf(8..13), match?.numberRanges)
        assertEquals(emptyList<IntRange>(), match?.nameRanges)
    }

    @Test
    fun shortDigitQueriesAndLettersNeverMatchNumbers() {
        assertNull(matchCall(query("55"), call(1, "5551234"), emptyMap()))
        assertNull(matchCall(query("zzz"), call(1, "5551234"), emptyMap()))
    }

    @Test
    fun forgivesTypos() {
        val match = matchCall(query("lovelcae"), call(1, "5551234", "Ada Lovelace"), emptyMap())
        assertEquals(MatchKind.Fuzzy, match?.kind)
    }

    @Test
    fun ranksByMatchQualityThenKeepsNewestFirst() {
        val groups = listOf(
            group(1, "5550001", "Bob Malan"),
            group(2, "5550002", "Alan Zed"),
            group(3, "5550003", "Pam Alan"),
            group(4, "5550004", "Cy Alan"),
            group(5, "5550005", "Nobody"),
        )
        val ranked = matchGroups(groups, emptyMap(), query("alan"))
        assertEquals(listOf(2L, 3L, 4L, 1L), ranked.map { (group, _) -> group.latest.id })
        assertEquals(
            listOf(MatchKind.Prefix, MatchKind.WordPrefix, MatchKind.WordPrefix, MatchKind.Substring),
            ranked.map { (_, match) -> match.kind },
        )
    }

    @Test
    fun aNameMatchOutranksANumberMatch() {
        val ranked = matchGroups(
            listOf(group(1, "5551234"), group(2, "5559999", "Num Berry")),
            emptyMap(),
            query("555"),
        )
        assertEquals(listOf(1L, 2L), ranked.map { (group, _) -> group.latest.id })
        assertEquals(MatchKind.Number, ranked.first().second.kind)
    }

    @Test
    fun aBlankCachedNameIsNoNameSoTheNumberStillMatches() {
        val entry = call(1, "5551234", cachedName = "  ")
        assertNull(entry.shownName(null))
        assertEquals(MatchKind.Number, matchCall(query("555"), entry, emptyMap())?.kind)
        assertNull(matchCall(query("zzz"), entry, emptyMap()))
    }

    @Test
    fun detailLineShiftsRangesByWhatComesBefore() {
        val line = detailLine(listOf("SIM 1", "+44 20 7946"), "  ", 1, listOf(4..5))
        assertEquals("SIM 1  +44 20 7946", line.text)
        assertEquals(listOf(11..12), line.ranges)
        assertEquals("+44 20 7946".substring(4, 6), line.text.substring(11, 13))
    }

    @Test
    fun detailLineSkipsMissingPartsWhenShifting() {
        val line = detailLine(listOf(null, "5551234"), " ", 1, listOf(0..2))
        assertEquals("5551234", line.text)
        assertEquals(listOf(0..2), line.ranges)
        assertEquals(
            DetailLine("Home 5551234", listOf(5..7)),
            detailLine(listOf("Home", "5551234"), " ", 1, listOf(0..2)),
        )
    }

    @Test
    fun detailLineWithoutAMatchedPartHasNoRanges() {
        assertEquals(
            DetailLine("SIM 1  Delhi", emptyList()),
            detailLine(listOf("SIM 1", "Delhi"), "  ", null, listOf(0..1)),
        )
        assertEquals(emptyList<IntRange>(), detailLine(listOf("SIM 1", null), "  ", 1, listOf(0..1)).ranges)
    }

    @Test
    fun emptyPartsGetNoSeparator() {
        val line = detailLine(listOf("SIM 1", "", "5551234"), "  ", matchedPart = 2, ranges = listOf(0..2))
        assertEquals("SIM 1  5551234", line.text)
        assertEquals(listOf(7..9), line.ranges)
    }
}
