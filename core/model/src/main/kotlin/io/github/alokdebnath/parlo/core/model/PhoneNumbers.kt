package io.github.alokdebnath.parlo.core.model

/**
 * True when two numbers are the same line, compared by their last digits, so "+91 98765 43210"
 * matches "098765 43210". Short codes need an exact digit match.
 */
fun samePhoneNumber(a: String, b: String): Boolean {
    val x = a.filter(Char::isDigit)
    val y = b.filter(Char::isDigit)
    if (x.isEmpty() || y.isEmpty()) return false
    if (x.length < MIN_MATCH_DIGITS || y.length < MIN_MATCH_DIGITS) return x == y
    val n = minOf(x.length, y.length, MATCH_DIGITS)
    return x.takeLast(n) == y.takeLast(n)
}

/** Recordings made during [call]: the same number, starting while the call was on. */
fun Recording.belongsTo(call: CallLogEntry): Boolean {
    val start = startedAt.toEpochMilliseconds()
    val callEnd = call.dateMillis + call.durationSeconds * 1000 + RING_ALLOWANCE_MILLIS
    return start in (call.dateMillis - CLOCK_SLACK_MILLIS)..callEnd &&
        (phoneNumber.isEmpty() || samePhoneNumber(phoneNumber, call.number))
}

/**
 * Gives each recording to the one call it was made in: of the calls it could belong to, the one
 * that started last before it. Back-to-back calls to the same number therefore don't share a
 * recording. Returns recordings by call id.
 */
fun assignRecordings(calls: List<CallLogEntry>, recordings: List<Recording>): Map<Long, List<Recording>> {
    if (recordings.isEmpty() || calls.isEmpty()) return emptyMap()
    val result = HashMap<Long, MutableList<Recording>>()
    recordings.forEach { recording ->
        val start = recording.startedAt.toEpochMilliseconds()
        calls.asSequence()
            .filter { it.dateMillis <= start + CLOCK_SLACK_MILLIS && recording.belongsTo(it) }
            .maxByOrNull { it.dateMillis }
            ?.let { result.getOrPut(it.id) { mutableListOf() }.add(recording) }
    }
    return result
}

private const val MATCH_DIGITS = 10
private const val MIN_MATCH_DIGITS = 6

/** The call log's time is when the call started ringing; recording starts once it connects. */
private const val RING_ALLOWANCE_MILLIS = 120_000L
private const val CLOCK_SLACK_MILLIS = 5_000L
