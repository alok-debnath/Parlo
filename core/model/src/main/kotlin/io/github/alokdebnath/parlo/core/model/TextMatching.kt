package io.github.alokdebnath.parlo.core.model

import java.text.Normalizer

/** How a name matched the query; declaration order is the ranking, best first. */
enum class MatchKind { Prefix, WordPrefix, Substring, Fuzzy, Number }

/**
 * A typed search, prepared once so matching many names and numbers only scans. Typo tolerant,
 * accent and case blind. Not for use from several threads at once (it reuses its edit-distance rows).
 */
class SearchQuery private constructor(
    val text: String,
    private val folded: String,
    private val tokens: List<String>,
    /** The digits typed when the query reads as a phone number, else empty. */
    val digits: String,
) {
    private val distance = EditDistance()

    /** True when the query can match phone numbers: it is a number with at least [MIN_NUMBER_DIGITS] digits. */
    val searchesNumbers: Boolean get() = digits.length >= MIN_NUMBER_DIGITS

    /** How [name] matches, or null. */
    fun nameMatch(name: String): NameMatch? {
        val foldedName = fold(name)
        return matchFolded(foldedName, wordsOf(foldedName))
    }

    /** As [nameMatch] for a name already folded and split, so a name searched often is prepared once. */
    fun matchFolded(foldedName: String, words: List<Word>): NameMatch? =
        matchName(foldedName, words, folded, tokens, distance)

    /** Whether [numberDigits] (digits only) contain the typed digits. */
    fun matchesDigits(numberDigits: String): Boolean = searchesNumbers && digits in numberDigits

    /** Whether [number], however it is written, contains the typed digits. */
    fun matchesNumber(number: String): Boolean = searchesNumbers && digits in number.filter(Char::isDigit)

    /**
     * The character range of [number] (as written, with spaces and dashes) that holds the typed
     * digits; empty when it does not hold them.
     */
    fun numberRanges(number: String): List<IntRange> {
        if (!searchesNumbers) return emptyList()
        val positions = number.indices.filter { number[it].isDigit() }
        val at = positions.joinToString("") { number[it].toString() }.indexOf(digits)
        if (at < 0) return emptyList()
        return listOf(positions[at]..positions[at + digits.length - 1])
    }

    companion object {
        /** The query for [raw], or null when it is blank. */
        fun parse(raw: String): SearchQuery? {
            val text = raw.trim()
            if (text.isEmpty()) return null
            val folded = fold(text)
            val tokens = folded.split(WHITESPACE).filter { it.isNotEmpty() }
            val digits = if (isNumberQuery(text)) text.filter(Char::isDigit) else ""
            return SearchQuery(text, folded, tokens, digits)
        }
    }
}

/** What matched in a name: how well, and the character ranges to highlight. */
data class NameMatch(val kind: MatchKind, val ranges: List<IntRange>)

/** A word of a folded name and where it starts. */
class Word(val text: String, val start: Int)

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
fun mergeRanges(ranges: List<IntRange>): List<IntRange> {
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
fun fold(text: String): String {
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

fun wordsOf(folded: String): List<Word> {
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

private val WHITESPACE = Regex("\\s+")
private const val NUMBER_PUNCTUATION = "+-()*#. "
private const val ASCII_LIMIT = 128

/** A typed number matches only from this many digits, so two digits don't match half the phone. */
const val MIN_NUMBER_DIGITS = 3
