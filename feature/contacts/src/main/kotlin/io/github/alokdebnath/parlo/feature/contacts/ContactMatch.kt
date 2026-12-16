package io.github.alokdebnath.parlo.feature.contacts

import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.MatchKind
import io.github.alokdebnath.parlo.core.model.SearchQuery
import io.github.alokdebnath.parlo.core.model.fold
import io.github.alokdebnath.parlo.core.model.wordsOf
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.ensureActive

/** A contact that matched the search, with what to highlight and what to show under the name. */
data class ContactMatch(
    val contact: ContactSummary,
    val kind: MatchKind,
    /** Ranges of the shown name to highlight; empty when the match was on the phonetic name or a number. */
    val nameRanges: List<IntRange>,
    /** Under the name when the match was not on the name itself: the phonetic name, or the number. */
    val detail: String?,
    /** Ranges of [detail] to highlight. */
    val detailRanges: List<IntRange>,
    /** The phone number that matched; set only when the match was on a number. */
    val number: String? = null,
) {
    /** The number to call or message: the one that matched when the match was on a number, else [first]. */
    fun dialNumber(first: String?): String? = number ?: first
}

/** Fold and split names once per directory, on the first search. */
internal class ContactIndex(contacts: List<ContactSummary>, displayName: (ContactSummary) -> String) {
    private class Entry(val contact: ContactSummary, val shown: String) {
        val folded = fold(shown)
        val words = wordsOf(folded)
    }

    private val entries = contacts.map { Entry(it, displayName(it)) }

    /** Name matches come before phonetic and number matches, then best kind, shortest name and alphabetical. */
    fun match(
        phones: Map<Long, List<ContactPhone>>,
        query: SearchQuery,
        context: CoroutineContext = EmptyCoroutineContext,
    ): List<ContactMatch> {
        val hits = ArrayList<Ranked>()
        for (entry in entries) {
            context.ensureActive()
            val contact = entry.contact
            val shown = entry.shown
            val byName = query.matchFolded(entry.folded, entry.words)
            if (byName != null) {
                hits += Ranked(ContactMatch(contact, byName.kind, byName.ranges, null, emptyList()), SOURCE_NAME, shown)
                continue
            }
            val phonetic = contact.phoneticName.takeIf { it.isNotBlank() }
            val byPhonetic = phonetic?.let(query::nameMatch)
            if (phonetic != null && byPhonetic != null) {
                hits += Ranked(
                    ContactMatch(contact, byPhonetic.kind, emptyList(), phonetic, byPhonetic.ranges),
                    SOURCE_PHONETIC,
                    shown,
                )
                continue
            }
            if (!query.searchesNumbers) continue
            val phone = phones[contact.id].orEmpty().firstOrNull { query.matchesDigits(it.digits) } ?: continue
            hits += Ranked(
                ContactMatch(
                    contact,
                    MatchKind.Number,
                    emptyList(),
                    phone.number,
                    query.numberRanges(phone.number),
                    number = phone.number,
                ),
                SOURCE_NUMBER,
                shown,
            )
        }
        return hits.sortedWith(
            compareBy<Ranked> { it.source }.thenBy { it.match.kind }.thenBy { it.shown.length }.thenBy { it.shown },
        ).map { it.match }
    }
}

/** A match with what it is ranked by, worked out once. */
private class Ranked(val match: ContactMatch, val source: Int, val shown: String)

private const val SOURCE_NAME = 0
private const val SOURCE_PHONETIC = 1
private const val SOURCE_NUMBER = 2
