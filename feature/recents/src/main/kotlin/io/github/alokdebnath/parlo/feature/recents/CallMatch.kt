package io.github.alokdebnath.parlo.feature.recents

import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallLogGroup
import io.github.alokdebnath.parlo.core.model.MatchKind
import io.github.alokdebnath.parlo.core.model.SearchQuery

/** How a call matched the search, and which characters to highlight. */
data class CallMatch(
    val kind: MatchKind,
    /** Ranges of the name the row shows; empty for a number match. */
    val nameRanges: List<IntRange>,
    /** Ranges of the number as written; empty for a name match. */
    val numberRanges: List<IntRange>,
)

/** A line of [parts] joined by a separator, with the ranges of the match inside one of them. */
internal data class DetailLine(val text: String, val ranges: List<IntRange>)

/**
 * Joins the non-null [parts] with [separator]. [ranges] index into the part at [matchedPart]
 * (its position in [parts]); they are shifted by what comes before it, so they index the line.
 */
internal fun detailLine(
    parts: List<String?>,
    separator: String,
    matchedPart: Int?,
    ranges: List<IntRange>,
): DetailLine {
    // An empty part is no part: it gets no separator and shifts nothing.
    val present = parts.map { it?.takeIf(String::isNotEmpty) }
    val matched = matchedPart?.takeIf { present.getOrNull(it) != null }
    val shift =
        matched?.let { index -> present.take(index).filterNotNull().sumOf { it.length + separator.length } } ?: 0
    val shown = if (matched == null) emptyList() else ranges.map { it.first + shift..it.last + shift }
    return DetailLine(present.filterNotNull().joinToString(separator), shown)
}

/** The name a call shows: the current contact name, else the one Android cached; blank is no name. */
internal fun CallLogEntry.shownName(resolved: String?): String? = (resolved ?: cachedName)?.takeIf { it.isNotBlank() }

/** How [call] matches [query] by its name or its number, or null. A name match outranks a number match. */
internal fun matchCall(query: SearchQuery, call: CallLogEntry, names: Map<String, String?>): CallMatch? {
    val name = call.shownName(names[call.number])?.let(query::nameMatch)
    if (name != null) return CallMatch(name.kind, name.ranges, emptyList())
    if (call.number.isNotEmpty() && query.matchesNumber(call.number)) {
        return CallMatch(MatchKind.Number, emptyList(), query.numberRanges(call.number))
    }
    return null
}

/**
 * The [groups] that match [query], best match first and the newest first among equals. [groups]
 * must come newest first.
 */
internal fun matchGroups(
    groups: List<CallLogGroup>,
    names: Map<String, String?>,
    query: SearchQuery,
): List<Pair<CallLogGroup, CallMatch>> = groups
    .mapNotNull { group -> matchCall(query, group.latest, names)?.let { group to it } }
    .sortedBy { (_, match) -> match.kind }
