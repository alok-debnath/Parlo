package io.github.alokdebnath.parlo.feature.contacts

import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.ContactPhone

/**
 * The contacts called or calling most in the last [windowDays] days, most frequent first, as One
 * UI's "Frequently contacted": at least [minCalls] calls each, at most [limit], leaving out
 * [exclude] (favourites, already shown above). Numbers match on their last seven digits.
 */
internal fun frequentContacts(
    calls: List<CallLogEntry>,
    phones: Map<Long, List<ContactPhone>>,
    nowMillis: Long,
    exclude: Set<Long> = emptySet(),
    windowDays: Int = 30,
    minCalls: Int = 2,
    limit: Int = 5,
): List<Long> {
    if (calls.isEmpty() || phones.isEmpty()) return emptyList()
    val byTail = HashMap<String, Long>()
    phones.forEach { (contactId, list) ->
        list.forEach { phone -> tail(phone.number)?.let { byTail.putIfAbsent(it, contactId) } }
    }
    val since = nowMillis - windowDays * DAY_MILLIS
    val counts = HashMap<Long, Int>()
    for (call in calls) {
        if (call.dateMillis < since) continue
        val id = tail(call.number)?.let(byTail::get) ?: continue
        if (id in exclude) continue
        counts[id] = (counts[id] ?: 0) + 1
    }
    return counts.entries
        .filter { it.value >= minCalls }
        .sortedByDescending { it.value }
        .take(limit)
        .map { it.key }
}

private fun tail(number: String): String? {
    val digits = number.filter(Char::isDigit)
    return when {
        digits.length >= TAIL_DIGITS -> digits.takeLast(TAIL_DIGITS)
        digits.length >= MIN_DIGITS -> digits
        else -> null
    }
}

/** Local and international forms of a number share their last seven digits. */
private const val TAIL_DIGITS = 7
private const val MIN_DIGITS = 3
private const val DAY_MILLIS = 24L * 60 * 60 * 1000
