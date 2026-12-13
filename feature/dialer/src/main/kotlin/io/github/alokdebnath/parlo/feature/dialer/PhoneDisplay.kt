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
 * [digitRange] (positions among the digits of [number]) as the character range it covers in
 * [number], spaces and punctuation included; none when there is no range.
 */
internal fun digitRangesIn(number: String, digitRange: IntRange?): List<IntRange> {
    if (digitRange == null || digitRange.isEmpty()) return emptyList()
    var seen = 0
    var start = -1
    var end = -1
    number.forEachIndexed { i, c ->
        if (c.isDigit()) {
            if (seen == digitRange.first) start = i
            if (seen == digitRange.last) end = i
            seen++
        }
    }
    return if (start < 0 || end < 0) emptyList() else listOf(start..end)
}
