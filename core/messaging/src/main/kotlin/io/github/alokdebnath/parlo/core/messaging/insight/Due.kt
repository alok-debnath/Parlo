@file:Suppress("ktlint:standard:max-line-length")

package io.github.alokdebnath.parlo.core.messaging.insight

import java.math.BigDecimal
import java.time.LocalDate
import java.time.Month

/** What a due date is for. */
enum class DueKind { Bill, CardPayment, Recharge, Emi, Subscription, Other }

/**
 * Something to pay or renew by [dueDate]. [amount] and [currency] are null when the text names none.
 */
data class Due(val what: DueKind, val amount: BigDecimal?, val currency: String?, val dueDate: LocalDate)

private const val ROLL_OVER_AFTER_DAYS = 30L

private const val MONTH = "jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec"

/** Words that say "by this date": the date, if any, follows right after. */
private val DATE_CUE = Regex(
    """(?i)\b(?:due(?:\s+date)?|pay(?:ment)?\s+(?:before|by)|expir(?:es?|y|ing)(?:\s+(?:on|date))?|""" +
        """valid\s+(?:till|until|upto|up to|through|thru)|renew(?:s|al)?(?:\s+(?:on|date))?|auto-?(?:debit|pay)\w*|""" +
        """(?:debited|deducted|charged)\s+on|last\s+date|before|till|until|by)\b""",
)
private val FILLER = Regex("""(?i)(?:\s|[:.\-]|\b(?:on|by|is|date|the|of)\b)*""")

private val ISO_DATE = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})(?!\d)""")
private val NUMERIC_DATE = Regex("""(\d{1,2})[-/.](\d{1,2})[-/.](\d{4}|\d{2})(?!\d)""")
private val DAY_MONTH_NAME = Regex(
    """(?i)(\d{1,2})(?:st|nd|rd|th)?[\s-]*($MONTH)[a-z]*\.?(?:,?[\s-]*(\d{4}|\d{2})(?![\d:]))?""",
)
private val MONTH_NAME_DAY = Regex(
    """(?i)($MONTH)[a-z]*\.?\s*(\d{1,2})(?:st|nd|rd|th)?(?![\d:])(?:,?\s*(\d{4}))?""",
)
private val DAY_MONTH = Regex("""(\d{1,2})[/-](\d{1,2})(?![\d/-]|\.\d)""")
private val ORDINAL_DAY = Regex("""(?i)(\d{1,2})(?:st|nd|rd|th)\b""")

private val COMPLETED = Regex(
    """(?i)\b(?:(?:payment|amount)\b[^\n]{0,40}\b(?:received|credited|successful)|paid|payment (?:is |was )?(?:successful|received|done|processed)|(?:we(?:'ve| have) )?received your payment|""" +
        """thank you for (?:your )?payment|successfully (?:paid|recharged))\b""",
)
private val PROMOTION = Regex(
    """(?i)\b(?:offers?|sale|discounts?|coupon|win|lucky|pre-?approved|shop now|buy now|limited[- ]time|\d+\s?% off)\b""",
)
private val DUE_CONTEXT = Regex(
    """(?i)\bdue\b|payment|\bpay (?:by|before|now|your)\b|\bbill|expir\w*|renew\w*|recharge|\bemi\b|instal+ment|""" +
        """auto-?(?:debit|pay)|premium|subscription""",
)

private val EMI = Regex("""(?i)\bemi\b|instal+ment""")
private val CARD =
    Regex(
        """(?i)credit ?card|card ?(?:statement|payment|bill)|barclaycard|min(?:imum)? (?:amount |payment )?due|statement""",
    )
private val RECHARGE = Regex("""(?i)recharge|prepaid|\bvalidity\b|data pack|talktime|(?:plan|pack) (?:will )?expire""")
private val SUBSCRIPTION =
    Regex("""(?i)subscription|renew(?:s|al)?|membership|premium|auto-?renew|netflix|spotify|prime|hotstar""")
private val BILL =
    Regex(
        """(?i)bill|electricity|power|\bgas\b|water|broadband|postpaid|fib(?:re|er)|\bdth\b|utility|invoice|outstanding""",
    )

private val TOTAL_LABEL = Regex("""(?i)total(?:\W+amount)?\W+(?:due|payable)(?:\W+(?:is|of))*\W*$""")
private val MINIMUM_LABEL =
    Regex("""(?i)min(?:imum)?(?:\W+(?:amount|payment))?\W+(?:due|payable)(?:\W+(?:is|of))*\W*$""")
private val NOT_THE_AMOUNT =
    Regex("""(?i)(?:late fee|penalty|fees?|charges?|limit|bal(?:ance)?|cashback|rewards?)\W*$""")

/**
 * Reads a bill, card payment, EMI, recharge expiry or renewal that is still to come, or returns null.
 *
 * It looks for a date after a cue such as "due on", "pay by", "expires on", "valid till", "renews on"
 * or "auto-debit on". Dates may be `18-12-2026`, `18/12`, `18 Dec 2026`, `Dec 18`, `20-Dec-26`, `2026-12-18`
 * or just `5th`. Numeric dates are day first unless the second number cannot be a day (`12/18`).
 * A date without a year takes the year of [receivedAt], or the next year when that date is more than
 * 30 days in the past; a bare day such as `5th` means the next such day from [receivedAt].
 * Completed payments, offers and one-time codes give null. For cards the total due is preferred
 * over the minimum due.
 */
fun parseDue(body: String, receivedAt: LocalDate): Due? {
    if (isOneTimeCodeMessage(body) || COMPLETED.containsMatchIn(body) || PROMOTION.containsMatchIn(body)) return null
    if (!DUE_CONTEXT.containsMatchIn(body)) return null
    val date = findDate(body, receivedAt) ?: return null
    val money = dueAmount(body)
    return Due(kindOf(body), money?.value, money?.currency, date)
}

private fun kindOf(body: String): DueKind = when {
    EMI.containsMatchIn(body) -> DueKind.Emi
    CARD.containsMatchIn(body) -> DueKind.CardPayment
    RECHARGE.containsMatchIn(body) -> DueKind.Recharge
    SUBSCRIPTION.containsMatchIn(body) -> DueKind.Subscription
    BILL.containsMatchIn(body) -> DueKind.Bill
    else -> DueKind.Other
}

private fun dueAmount(body: String): Money? {
    val labelled = Currencies.findMoney(body).mapNotNull { m ->
        val before = body.substring(maxOf(0, m.range.first - 40), m.range.first)
        if (NOT_THE_AMOUNT.containsMatchIn(
                before,
            )
        ) {
            null
        } else {
            Triple(m, TOTAL_LABEL.containsMatchIn(before), MINIMUM_LABEL.containsMatchIn(before))
        }
    }
    return (
        labelled.firstOrNull { it.second } ?: labelled.firstOrNull { !it.third } ?: labelled.firstOrNull()
        )?.first
}

private fun findDate(body: String, receivedAt: LocalDate): LocalDate? {
    for (cue in DATE_CUE.findAll(body)) {
        val start = FILLER.matchAt(body, cue.range.last + 1)?.range?.last?.plus(1) ?: (cue.range.last + 1)
        dateAt(body, start, receivedAt)?.let { return it }
    }
    return null
}

private fun dateAt(text: String, at: Int, received: LocalDate): LocalDate? {
    ISO_DATE.matchAt(text, at)?.let { m ->
        return safeDate(m.int(1), m.int(2), m.int(3))
    }
    NUMERIC_DATE.matchAt(text, at)?.let { m ->
        val (a, b) = m.int(1) to m.int(2)
        val (day, month) = if (a <= 12 && b > 12) b to a else a to b
        return safeDate(fullYear(m.groupValues[3]), month, day)
    }
    DAY_MONTH_NAME.matchAt(text, at)?.let { m ->
        return withYear(monthOf(m.groupValues[2]), m.int(1), m.groupValues[3], received)
    }
    MONTH_NAME_DAY.matchAt(text, at)?.let { m ->
        return withYear(monthOf(m.groupValues[1]), m.int(2), m.groupValues[3], received)
    }
    DAY_MONTH.matchAt(text, at)?.let { m ->
        val (a, b) = m.int(1) to m.int(2)
        val (day, month) = if (a <= 12 && b > 12) b to a else a to b
        return withYear(month, day, "", received)
    }
    ORDINAL_DAY.matchAt(text, at)?.let { m -> return nextDayOfMonth(m.int(1), received) }
    return null
}

private fun MatchResult.int(group: Int) = groupValues[group].toInt()

private fun fullYear(text: String) = text.toInt().let { if (text.length == 2) 2000 + it else it }

private fun monthOf(name: String) = Month.entries.first { it.name.startsWith(name.take(3).uppercase()) }.value

private fun safeDate(year: Int, month: Int, day: Int): LocalDate? =
    runCatching { LocalDate.of(year, month, day) }.getOrNull()

private fun withYear(month: Int, day: Int, yearText: String, received: LocalDate): LocalDate? {
    if (yearText.isNotEmpty()) return safeDate(fullYear(yearText), month, day)
    val thisYear = safeDate(received.year, month, day)
    return when {
        thisYear == null -> null
        thisYear.isBefore(received.minusDays(ROLL_OVER_AFTER_DAYS)) -> safeDate(received.year + 1, month, day)
        else -> thisYear
    }
}

private fun nextDayOfMonth(day: Int, received: LocalDate): LocalDate? {
    val thisMonth = safeDate(received.year, received.monthValue, day)
    if (thisMonth != null && !thisMonth.isBefore(received)) return thisMonth
    val next = received.withDayOfMonth(1).plusMonths(1)
    return safeDate(next.year, next.monthValue, day)
}
