package io.github.alokdebnath.parlo.feature.search

import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.MatchKind
import io.github.alokdebnath.parlo.core.model.SearchQuery
import io.github.alokdebnath.parlo.core.model.Word
import io.github.alokdebnath.parlo.core.model.fold
import io.github.alokdebnath.parlo.core.model.numberTail
import io.github.alokdebnath.parlo.core.model.wordsOf

/** A contact that matched, with what to highlight and the calls to show under it. */
internal data class ContactHit(
    val contact: ContactSummary,
    val kind: MatchKind,
    /** Ranges of [ContactSummary.name] to highlight; empty for number matches. */
    val highlights: List<IntRange>,
    /** The number to call: the one that matched, else the contact's first. Null without numbers. */
    val number: String?,
    /** The contact's newest calls, at most [CONTACT_CALLS]. */
    val recentCalls: List<CallLogEntry>,
)

internal data class SearchResults(
    val query: String,
    val contacts: List<ContactHit>,
    /** Newest call per number, for numbers that are not saved contacts. */
    val unsavedCalls: List<CallLogEntry>,
) {
    val isEmpty: Boolean get() = contacts.isEmpty() && unsavedCalls.isEmpty()
}

/**
 * Everything searchable, prepared once so each keystroke only scans. Plain Kotlin: build and
 * query it off the main thread.
 */
internal class SearchIndex(contacts: List<ContactSummary>, phones: List<ContactPhone>, calls: List<CallLogEntry>) {
    private class Entry(
        val contact: ContactSummary,
        val folded: String,
        val words: List<Word>,
        val phones: List<ContactPhone>,
    )

    private val entries: List<Entry>
    private val callsByKey: Map<String, List<CallLogEntry>>
    private val savedKeys: Set<String>
    private val callsOfContact: Map<Long, List<CallLogEntry>>

    init {
        val phonesByContact = phones.groupBy { it.contactId }
        entries = contacts.map { c ->
            val folded = fold(c.name)
            Entry(c, folded, wordsOf(folded), phonesByContact[c.id].orEmpty())
        }
        // Calls arrive newest first and keep that order in every group. Calls without a number
        // (private, payphone) belong to nobody and have nothing to dial, so they are left out.
        callsByKey = calls.filter { numberKey(it.number).isNotEmpty() }.groupBy { numberKey(it.number) }
        savedKeys = phones.mapNotNullTo(HashSet()) { numberKey(it.digits).ifEmpty { null } }
        callsOfContact = phonesByContact.mapValues { (_, list) ->
            list.map { numberKey(it.digits) }.filter { it.isNotEmpty() }.distinct()
                .flatMap { callsByKey[it].orEmpty() }
                .sortedByDescending { it.dateMillis }
                .take(CONTACT_CALLS)
        }
    }

    fun search(rawQuery: String): SearchResults {
        val query = SearchQuery.parse(rawQuery) ?: return SearchResults("", emptyList(), emptyList())
        val hits = ArrayList<ContactHit>()
        for (entry in entries) {
            val name = query.matchFolded(entry.folded, entry.words)
            val numberMatch = if (query.searchesNumbers) {
                entry.phones.firstOrNull { query.matchesDigits(it.digits) }
            } else {
                null
            }
            val kind = name?.kind ?: if (numberMatch != null) MatchKind.Number else continue
            hits += ContactHit(
                contact = entry.contact,
                kind = kind,
                highlights = name?.ranges.orEmpty(),
                number = (numberMatch ?: entry.phones.firstOrNull())?.number,
                recentCalls = callsOfContact[entry.contact.id].orEmpty(),
            )
        }
        hits.sortWith(compareBy<ContactHit> { it.kind }.thenBy { it.contact.name.length }.thenBy { it.contact.name })

        val unsaved = callsByKey.asSequence()
            .filter { (key, _) -> key !in savedKeys }
            .map { it.value.first() }
            .filter { call -> matchesUnsavedCall(call, query) }
            .sortedByDescending { it.dateMillis }
            .take(MAX_UNSAVED)
            .toList()
        return SearchResults(query.text, hits.take(MAX_CONTACTS), unsaved)
    }
}

/** An unsaved number matches by the digits typed, or by the name Android cached for it. */
private fun matchesUnsavedCall(call: CallLogEntry, query: SearchQuery): Boolean {
    if (query.matchesNumber(call.number)) return true
    val name = call.cachedName?.takeIf { it.isNotBlank() } ?: return false
    return query.nameMatch(name) != null
}

/** The same line gets the same key however it is written, by its last digits as in samePhoneNumber. */
private fun numberKey(number: String): String = number.numberTail(KEY_DIGITS)

private const val KEY_DIGITS = 10
internal const val CONTACT_CALLS = 2
private const val MAX_CONTACTS = 50
private const val MAX_UNSAVED = 10
