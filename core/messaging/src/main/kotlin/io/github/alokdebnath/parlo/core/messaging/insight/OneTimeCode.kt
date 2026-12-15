@file:Suppress("ktlint:standard:max-line-length")

package io.github.alokdebnath.parlo.core.messaging.insight

private const val MAX_CUE_GAP = 60
private const val MAX_YEAR_CUE_GAP = 8

/** Words that say a code follows: English, Hindi, Spanish, Portuguese, French, German, Indonesian, Arabic. */
private val CUES = Regex(
    """(?i)(?<!promo )(?<!coupon )(?<!voucher )(?<!zip )(?<!area )(?<!country )(?<!ifsc )(?<!postal )(?<!pin )""" +
        """\b(?:otp|one[- ]?time[- ]?(?:password|pin|code|passcode)|verification|confirmation|passcode|""" +
        """auth\w*|log-?in|sign-?in|is your|pin(?!\s*code)|use(?=[^.!?\n]{0,40}\bto\b)|""" +
        """(?!(?:pin|zip|post|promo|area|country|ifsc|dial|bar|qr|en|de)code)""" +
        """[\p{L}\p{N}_]*(?:code|kode|codigo|código|clave))\b""" +
        """|ओटीपी|कोड|رمز|كود|\bes tu\b|\best votre\b|\bist (?:ihr|dein)""",
)

/** Four to eight digits, or `123-456` / `123 456` / `1234-5678`. */
private val CANDIDATE = Regex("""(?<![\w.,])(\d{3}[- ]\d{3}|\d{4}-\d{4}|\d{4,8})(?!\w)""")

private val PHONE_SPANS = Regex(
    """(?<!\d)(?:\+?\d{1,3}[- ]?)?[6-9]\d{4}[- ]?\d{5}(?!\d)|\d{10,}|(?<!\d)1[- ]?800[- ]?\d{2,4}[- ]?\d{3,4}(?!\d)""" +
        """|\(?\d{3}\)?[- .]\d{3}[- .]\d{4}""",
)

private val LABEL_BEFORE = Regex(
    """(?i)(?:\b(?:xx+|x+|ending(?:\s+(?:with|in))?|a/?c(?:\s*no\.?)?|""" +
        """acct?(?:\s*no\.?)?|account(?:\s*(?:no\.?|number))?""" +
        """|card(?:\s*no\.?)?|ref(?:erence)?(?:\s*(?:no\.?|number|id))?|rrn|utr|txn(?:\s*id)?|order(?:\s*(?:no\.?|id))?)|\*+|#)""" +
        """[\s:.#\-]*$""",
)
private val DATE_BEFORE = Regex("""\d[:/-]$""")
private val MONTH_BEFORE = Regex(
    """(?i)\b(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\.?,?\s*(?:\d{1,2}(?:st|nd|rd|th)?,?\s*)?$""",
)
private val NOT_A_CODE_AFTER = Regex(
    """(?i)^(?:\.\d|,\d|/-|\s*/-|%|[:/-]\d|\s*(?:am|pm|hrs?|hours?|mins?|minutes?|secs?|seconds?|days?|years?|km|kg)\b)""",
)
private val LABELLED = Regex(
    """(?i)(?<!promo )(?<!coupon )(?<!voucher )\b(?:otp|code|kode|codigo|código|pin|passcode|password)\s*(?:is|es|est|ist|:|-|=)\s*:?\s*([A-Z0-9]{5,8})\b""",
)
private val PROMO_WORDS = Regex("""(?i)\b(?:off|discount|save|sale|coupon|promo|offer)\b""")

/**
 * Finds the one-time code in a verification message, or returns null.
 *
 * It takes a run of 4 to 8 digits (`123-456` becomes `123456`) that sits close to a cue word such
 * as "OTP", "verification code", "is your" or "código", and prefers the digits nearest to a cue.
 * Amounts, account tails, references, years, dates, times and phone numbers are skipped.
 * A code with letters (`AB12CD`) is accepted only right after an explicit label such as `Code:`.
 */
fun findOneTimeCode(body: String): String? {
    val cues = CUES.findAll(body).map { it.range }.toList()
    if (cues.isEmpty()) return null
    val phones = PHONE_SPANS.findAll(body).map { it.range }.toList()
    var best: String? = null
    var bestGap = Int.MAX_VALUE
    for (m in CANDIDATE.findAll(body)) {
        val range = m.range
        if (phones.any { range.first <= it.last && it.first <= range.last }) continue
        val before = body.substring(0, range.first)
        val after = body.substring(range.last + 1)
        val digits = m.value.filter { it.isDigit() }
        if (LABEL_BEFORE.containsMatchIn(before) || Currencies.endsWithCurrency(before)) continue
        if (DATE_BEFORE.containsMatchIn(before) || NOT_A_CODE_AFTER.containsMatchIn(after)) continue
        if (Currencies.startsWithCurrency(after)) continue
        val cueBefore = cues.filter { it.last < range.first }.minOfOrNull { range.first - it.last - 1 }
        if (looksLikeYear(digits) &&
            (MONTH_BEFORE.containsMatchIn(before) || (cueBefore ?: Int.MAX_VALUE) > MAX_YEAR_CUE_GAP)
        ) {
            continue
        }
        val cueAfter = cues.filter { it.first > range.last }.minOfOrNull { it.first - range.last - 1 }
        val gap = minOf(cueBefore ?: Int.MAX_VALUE, cueAfter ?: Int.MAX_VALUE)
        if (gap <= MAX_CUE_GAP && gap < bestGap) {
            best = digits
            bestGap = gap
        }
    }
    return best ?: labelledCode(body)
}

private fun looksLikeYear(digits: String) = digits.length == 4 && digits.toInt() in 1900..2099

private fun labelledCode(body: String): String? {
    if (PROMO_WORDS.containsMatchIn(body)) return null
    return LABELLED.findAll(body).map { it.groupValues[1] }.firstOrNull { code ->
        code.all { it in 'A'..'Z' || it in '0'..'9' } && code.any { it.isDigit() } && code.any { it.isLetter() }
    }
}

/** True when [body] carries a one-time code, see [findOneTimeCode]. */
fun isOneTimeCodeMessage(body: String): Boolean = findOneTimeCode(body) != null
