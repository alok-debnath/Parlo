package io.github.alokdebnath.parlo.core.model

/** Just the digits of a number, without spaces, punctuation or a leading +. */
fun String.digitsOnly(): String = filter(Char::isDigit)

/** The last [n] digits of a number: the part that identifies the line whatever country code or prefix it is written with. */
fun String.numberTail(n: Int): String = digitsOnly().takeLast(n)

/**
 * True when two numbers are the same line, compared by their last digits, so "+91 98765 43210"
 * matches "098765 43210". Short codes need an exact digit match.
 */
fun samePhoneNumber(a: String, b: String): Boolean {
    val x = a.digitsOnly()
    val y = b.digitsOnly()
    if (x.isEmpty() || y.isEmpty()) return false
    if (x.length < MIN_MATCH_DIGITS || y.length < MIN_MATCH_DIGITS) return x == y
    val n = minOf(x.length, y.length, MATCH_DIGITS)
    return x.takeLast(n) == y.takeLast(n)
}

/**
 * Gives each recording to the one call it was made in: of the calls it could belong to, the one
 * that started last before it. Back-to-back calls to the same number therefore don't share a
 * recording. Returns recordings by call id.
 */
fun assignRecordings(calls: List<CallLogEntry>, recordings: List<Recording>): Map<Long, List<Recording>> =
    assignToCalls(calls, recordings, { it.startedAt.toEpochMilliseconds() }, Recording::phoneNumber)

/** Voice messages by the call they were left in, matched like [assignRecordings]. */
fun assignVoiceMessages(calls: List<CallLogEntry>, messages: List<VoiceMessage>): Map<Long, List<VoiceMessage>> =
    assignToCalls(calls, messages, { it.receivedAt.toEpochMilliseconds() }, VoiceMessage::phoneNumber)

/** Digits typed on the in-call keypad of the call that connected at [callStartedAt], kept for Recents. */
data class SavedTypedDigits(val id: Long, val phoneNumber: String, val callStartedAt: Long, val digits: String)

/**
 * The digits typed during each call, matched like [assignRecordings], by call id; the latest if a
 * call has several. Digits saved without a number (a hidden caller) match no call: with no number
 * to compare they could belong to any.
 */
fun assignTypedDigits(calls: List<CallLogEntry>, saved: List<SavedTypedDigits>): Map<Long, SavedTypedDigits> =
    assignToCalls(
        calls,
        saved.filter { it.phoneNumber.isNotEmpty() },
        SavedTypedDigits::callStartedAt,
        SavedTypedDigits::phoneNumber,
    )
        .mapValues { (_, items) -> items.maxBy { it.callStartedAt } }

/** A note typed on the call screen during the call to [phoneNumber] that connected at [callStartedAt]. */
data class SavedCallNote(val id: Long, val phoneNumber: String, val callStartedAt: Long, val text: String)

/**
 * The note of each call, matched like [assignRecordings], by call id; the latest if a call has
 * several. A note from a hidden caller only matches calls that also hid their number.
 */
fun assignCallNotes(calls: List<CallLogEntry>, saved: List<SavedCallNote>): Map<Long, SavedCallNote> {
    val named = assignToCalls(
        calls,
        saved.filter { it.phoneNumber.isNotEmpty() },
        SavedCallNote::callStartedAt,
        SavedCallNote::phoneNumber,
    )
    val hidden = assignToCalls(
        calls.filter { it.number.isEmpty() },
        saved.filter { it.phoneNumber.isEmpty() },
        SavedCallNote::callStartedAt,
        SavedCallNote::phoneNumber,
    )
    return (named + hidden).mapValues { (_, items) -> items.maxBy { it.callStartedAt } }
}

/**
 * Whether [digits] can be called or messaged: a + only at the start, no * or #, and either a
 * leading + or at least five digits. Anything else (a menu choice, a code) can only be copied.
 */
fun looksLikePhoneNumber(digits: String): Boolean {
    if (digits.any { it == '*' || it == '#' } || digits.lastIndexOf('+') > 0) return false
    val count = digits.count(Char::isDigit)
    return count > 0 && (digits.startsWith('+') || count >= MIN_PHONE_DIGITS)
}

private const val MIN_PHONE_DIGITS = 5

private fun <T> assignToCalls(
    calls: List<CallLogEntry>,
    items: List<T>,
    startOf: (T) -> Long,
    numberOf: (T) -> String,
): Map<Long, List<T>> {
    if (items.isEmpty() || calls.isEmpty()) return emptyMap()
    val result = HashMap<Long, MutableList<T>>()
    items.forEach { item ->
        val start = startOf(item)
        val number = numberOf(item)
        calls.asSequence()
            .filter { it.dateMillis <= start + CLOCK_SLACK_MILLIS && happenedDuring(it, start, number) }
            .maxByOrNull { it.dateMillis }
            ?.let { result.getOrPut(it.id) { mutableListOf() }.add(item) }
    }
    return result
}

private fun happenedDuring(call: CallLogEntry, start: Long, number: String): Boolean {
    val callEnd = call.dateMillis + call.durationSeconds * 1000 + RING_ALLOWANCE_MILLIS
    return start in (call.dateMillis - CLOCK_SLACK_MILLIS)..callEnd &&
        (number.isEmpty() || samePhoneNumber(number, call.number))
}

private const val MATCH_DIGITS = 10
private const val MIN_MATCH_DIGITS = 6

/** The call log's time is when the call started ringing; recording starts once it connects. */
private const val RING_ALLOWANCE_MILLIS = 120_000L
private const val CLOCK_SLACK_MILLIS = 5_000L
