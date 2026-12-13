package io.github.alokdebnath.parlo.feature.incall

/**
 * What was typed on the in-call keypad, by call id: the tones sent, with a + where 0 was held.
 * Kept per call so that hiding the keypad or ending the call loses nothing.
 */
internal object TypedDigits {
    /** The most kept per call: plenty for any code or number, and no more than that. */
    const val MAX_LENGTH = 64

    /** [typed] with [digit] added to what was typed during [callId], keeping the latest [MAX_LENGTH]. */
    fun type(typed: Map<String, String>, callId: String, digit: Char): Map<String, String> =
        typed + (callId to (typed[callId].orEmpty() + digit).takeLast(MAX_LENGTH))

    /** Holding 0 types + instead: the trailing 0 of [callId]'s digits becomes +. */
    fun plus(typed: Map<String, String>, callId: String): Map<String, String> {
        val current = typed[callId] ?: return typed
        return if (current.endsWith('0')) typed + (callId to current.dropLast(1) + "+") else typed
    }

    /** Only what was typed during the calls in [kept]: those still known, and the one just ended. */
    fun prune(typed: Map<String, String>, kept: Set<String>): Map<String, String> =
        if (typed.keys.all { it in kept }) typed else typed.filterKeys { it in kept }

    /**
     * Whether [digits] can be called or messaged: a + only at the start, no * or #, and either a
     * leading + or at least five digits. Anything else (a menu choice, a code) can only be copied.
     */
    fun looksLikeNumber(digits: String): Boolean {
        if (digits.any { it == '*' || it == '#' } || digits.lastIndexOf('+') > 0) return false
        val count = digits.count(Char::isDigit)
        return count > 0 && (digits.startsWith('+') || count >= MIN_NUMBER_DIGITS)
    }

    private const val MIN_NUMBER_DIGITS = 5
}
