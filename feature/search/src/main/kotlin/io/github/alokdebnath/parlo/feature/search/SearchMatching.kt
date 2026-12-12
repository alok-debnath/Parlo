package io.github.alokdebnath.parlo.feature.search

import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSummary
import java.text.Normalizer

/** How a contact matched the query; declaration order is the ranking, best first. */
internal enum class MatchKind { Prefix, WordPrefix, Substring, Fuzzy, Number }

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
        val query = rawQuery.trim()
        if (query.isEmpty()) return SearchResults(query, emptyList(), emptyList())
        val folded = fold(query)
        val tokens = folded.split(WHITESPACE).filter { it.isNotEmpty() }
        val digits = if (isNumberQuery(query)) query.filter(Char::isDigit) else ""

        val distance = EditDistance()
        val hits = ArrayList<ContactHit>()
        for (entry in entries) {
            val name = matchName(entry.folded, entry.words, folded, tokens, distance)
            val numberMatch = if (digits.length >= MIN_NUMBER_DIGITS) {
                entry.phones.firstOrNull { digits in it.digits }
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
            .filter { call -> matchesUnsavedCall(call, digits, folded, tokens, distance) }
            .sortedByDescending { it.dateMillis }
            .take(MAX_UNSAVED)
            .toList()
        return SearchResults(query, hits.take(MAX_CONTACTS), unsaved)
    }
}

/** An unsaved number matches by the digits typed, or by the name Android cached for it. */
private fun matchesUnsavedCall(
    call: CallLogEntry,
    digits: String,
    folded: String,
    tokens: List<String>,
    distance: EditDistance,
): Boolean {
    if (digits.length >= MIN_NUMBER_DIGITS && digits in call.number.filter(Char::isDigit)) return true
    val name = call.cachedName?.takeIf { it.isNotBlank() } ?: return false
    val foldedName = fold(name)
    return matchName(foldedName, wordsOf(foldedName), folded, tokens, distance) != null
}

internal data class NameMatch(val kind: MatchKind, val ranges: List<IntRange>)

internal class Word(val text: String, val start: Int)

/**
 * Matches [query] (already folded, split into [tokens]) against a folded name, or null. Every
 * token must match; the match is as good as its worst token. [folded] and the name it came
 * from have equal length, so the ranges index the original name.
 */
internal fun matchName(
    folded: String,
    words: List<Word>,
    query: String,
    tokens: List<String>,
    distance: EditDistance = EditDistance(),
): NameMatch? {
    if (tokens.isEmpty()) return null
    if (folded.startsWith(query)) return NameMatch(MatchKind.Prefix, listOf(0 until query.length))
    var worst = MatchKind.Prefix
    val ranges = ArrayList<IntRange>()
    for (token in tokens) {
        val hit = matchToken(folded, words, token, distance) ?: return null
        if (hit.first > worst) worst = hit.first
        ranges += hit.second
    }
    // A multi-word query that is not a prefix is at best a word prefix.
    if (worst == MatchKind.Prefix) worst = MatchKind.WordPrefix
    return NameMatch(worst, mergeRanges(ranges))
}

private fun matchToken(
    folded: String,
    words: List<Word>,
    token: String,
    distance: EditDistance,
): Pair<MatchKind, IntRange>? {
    if (folded.startsWith(token)) return MatchKind.Prefix to (0 until token.length)
    words.firstOrNull { it.text.startsWith(token) }?.let {
        return MatchKind.WordPrefix to (it.start until it.start + token.length)
    }
    val at = folded.indexOf(token)
    if (at >= 0) return MatchKind.Substring to (at until at + token.length)
    val allowed = allowedTypos(token.length)
    if (allowed == 0) return null
    for (word in words) {
        // The whole word, then the word's start cut to the query's length (a typo while still typing).
        val whole = word.text
        if (kotlin.math.abs(whole.length - token.length) <= allowed &&
            distance.between(token, whole, allowed) <= allowed
        ) {
            return MatchKind.Fuzzy to (word.start until word.start + whole.length)
        }
        if (whole.length > token.length &&
            distance.between(token, whole.substring(0, token.length), allowed) <= allowed
        ) {
            return MatchKind.Fuzzy to (word.start until word.start + token.length)
        }
    }
    return null
}

/** Typos forgiven: none for short queries, one for 4 to 6 characters, two from 7. */
internal fun allowedTypos(length: Int): Int = when {
    length < 4 -> 0
    length < 7 -> 1
    else -> 2
}

/**
 * Damerau-Levenshtein distance (adjacent swaps count as one edit). Keeps its rows between calls,
 * so a search allocates them once; not for use from several threads at once.
 */
internal class EditDistance {
    private var twoAgo = IntArray(0)
    private var previous = IntArray(0)
    private var current = IntArray(0)

    /** The distance between [a] and [b], or more than [limit] when they are further apart than that. */
    fun between(a: String, b: String, limit: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
        if (previous.size < b.length + 1) {
            twoAgo = IntArray(b.length + 1)
            previous = IntArray(b.length + 1)
            current = IntArray(b.length + 1)
        }
        for (j in 0..b.length) previous[j] = j
        for (i in 1..a.length) {
            current[0] = i
            var rowMin = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = minOf(best, twoAgo[j - 2] + 1)
                }
                current[j] = best
                if (best < rowMin) rowMin = best
            }
            if (rowMin > limit) return limit + 1
            val spare = twoAgo
            twoAgo = previous
            previous = current
            current = spare
        }
        return previous[b.length]
    }
}

/** Sorts [ranges] and joins those that overlap or touch, so each character is highlighted once. */
internal fun mergeRanges(ranges: List<IntRange>): List<IntRange> {
    val merged = ArrayList<IntRange>()
    for (range in ranges.sortedBy { it.first }) {
        val last = merged.lastOrNull()
        if (last != null && range.first <= last.last + 1) {
            merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
        } else {
            merged += range
        }
    }
    return merged
}

/**
 * Lower case with accents removed, one character per original character, so positions in the
 * result are positions in [text].
 */
internal fun fold(text: String): String {
    val out = StringBuilder(text.length)
    for (c in text) {
        out.append(foldChar(c))
    }
    return out.toString()
}

private fun foldChar(c: Char): Char {
    if (c.code < ASCII_LIMIT) return c.lowercaseChar()
    val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
        .firstOrNull { Character.getType(it) != Character.NON_SPACING_MARK.toInt() } ?: c
    return base.lowercaseChar()
}

internal fun wordsOf(folded: String): List<Word> {
    val words = ArrayList<Word>()
    var start = -1
    for (i in 0..folded.length) {
        val inWord = i < folded.length && folded[i].isLetterOrDigit()
        if (inWord && start < 0) start = i
        if (!inWord && start >= 0) {
            words += Word(folded.substring(start, i), start)
            start = -1
        }
    }
    return words
}

/** Digits with only phone punctuation around them, such as "+91 98765" or "(555) 12". */
internal fun isNumberQuery(query: String): Boolean =
    query.any(Char::isDigit) && query.all { it.isDigit() || it in NUMBER_PUNCTUATION }

/** The same line gets the same key however it is written, by its last digits as in samePhoneNumber. */
private fun numberKey(number: String): String = number.filter(Char::isDigit).takeLast(KEY_DIGITS)

private val WHITESPACE = Regex("\\s+")
private const val NUMBER_PUNCTUATION = "+-()*#. "
private const val ASCII_LIMIT = 128
private const val KEY_DIGITS = 10
private const val MIN_NUMBER_DIGITS = 3
internal const val CONTACT_CALLS = 2
private const val MAX_CONTACTS = 50
private const val MAX_UNSAVED = 10
