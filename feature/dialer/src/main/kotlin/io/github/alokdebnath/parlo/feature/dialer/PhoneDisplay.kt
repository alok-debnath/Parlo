package io.github.alokdebnath.parlo.feature.dialer

import android.content.Context
import android.telephony.PhoneNumberUtils

/** Formats as the phone's country writes numbers ("98765 43210", "(555) 123-4567"); raw while partial. */
internal fun formatForDisplay(number: String, country: String): String {
    if (!isFormattable(number)) return number
    return PhoneNumberUtils.formatNumber(number, country) ?: number
}

/** Pauses, waits and codes ("*#06#") are dialled as typed; only a plain number is laid out by country. */
internal fun isFormattable(number: String): Boolean = number.isNotEmpty() && number.none { it in ",;*#" }

/**
 * Where the [typed] digits sit in [number] (digits only, ignoring spaces and punctuation in
 * [number]), as one character range of the formatted number, or none when they don't appear in a run.
 */
internal fun digitRanges(number: String, typed: String): List<IntRange> {
    val digits = typed.filter(Char::isDigit)
    if (digits.isEmpty()) return emptyList()
    val at = number.filter(Char::isDigit).indexOf(digits)
    if (at < 0) return emptyList()
    // Map the digit-only range back onto the formatted number.
    var seen = 0
    var start = -1
    var end = -1
    number.forEachIndexed { i, c ->
        if (c.isDigit()) {
            if (seen == at) start = i
            if (seen == at + digits.length - 1) end = i
            seen++
        }
    }
    return if (start < 0 || end < 0) emptyList() else listOf(start..end)
}
