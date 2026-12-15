@file:Suppress("ktlint:standard:max-line-length")

package io.github.alokdebnath.parlo.core.messaging.insight

import java.math.BigDecimal

/** Whether money left the account or came in. */
enum class TransactionDirection { Debit, Credit }

/**
 * A completed payment read from a bank, card or wallet message.
 *
 * [currency] is an ISO code such as `INR` or `USD`, or null when the text names none.
 * [accountTail] is the last 3 or 4 digits of the account or card.
 */
data class Transaction(
    val amount: BigDecimal,
    val currency: String?,
    val direction: TransactionDirection,
    val accountTail: String? = null,
    val counterparty: String? = null,
    val availableBalance: BigDecimal? = null,
    val reference: String? = null,
)

private val STRONG_DEBIT = Regex(
    """(?i)\b(?:debited|spent|paid|sent|withdrawn|withdrawal|purchased?|deducted|charged|you (?:made|bought))\b""",
)
private val STRONG_CREDIT = Regex(
    """(?i)\b(?:credited|received|deposited|refund(?:ed)?|cashback|reversed|(?:paid|sent|pays|sends) you)\b""",
)
private val WEAK_DEBIT = Regex(
    """(?i)\b(?:txn of|transaction of|transaction (?:was )?(?:made|posted|approved)|payment of|(?:was|were) used at|card (?:was )?used)\b""",
)
private val UPCOMING_OR_PROMO = Regex(
    """(?i)\b(?:will be (?:debited|credited|deducted|charged|auto-?debited)|(?:is|are) due|due (?:on|by|date)|""" +
        """payment due|""" +
        """min(?:imum)? (?:amount )?due|total (?:amount )?due|overdue|""" +
        """pay (?:now|before|by|using)|reminder|offers?|win|up ?to|upto|""" +
        """lucky|pre-?approved|eligible|failed|declined|unsuccessful|has requested|requested you|collect request|approve|promo)\b""" +
        """|\b(?:get|win|earn|avail(?!\s*bal)|enjoy|claim)\b[^.\n]{0,40}?(?:[$€£₹]|\b(?:rs|inr|usd|eur|gbp)\b)""",
)
private val BALANCE = Regex("""(?i)\bbal(?:ance)?\b[\s:.\-=]*(?:is\s*)?(?:[^\d\s]{1,4}\s*)?(\d[\d.,]*)""")
private val LIMIT_CUE = Regex("""(?i)\b(?:lmt|limit|outstanding|due)\b[\s:.\-=]*(?:is\s*|of\s*)?$""")
private val AMOUNT_AFTER_VERB = Regex(
    """(?i)\b(?:debited|credited|withdrawn|deposited|spent|paid|sent)\s+(?:by|for|with|of)\s+(\d[\d.,]*)""",
)
private val ACCOUNT = Regex(
    """(?i)\b(?:a/?c|acct?|account|card)\.?\s*(?:no\.?|number|ending(?:\s+with|\s+in)?|last\s*4(?:\s*digits)?)?\s*[:#]?\s*[x*.…•]*\s*(\d{3,12})\b""",
)
private val MASKED_TAIL = Regex(
    """(?i)(?:\bending(?:\s+(?:with|in))?\s*[x*.…•]*\s*|(?<![A-Za-z0-9])(?:x+|\*+|•+))(\d{3,4})\b""",
)
private val REFERENCES = listOf(
    Regex(
        """(?i)\b(?:upi\s*)?(?:ref(?:erence)?|rrn|utr|txn\s*id|imps\s*ref)\.?(?:\s*(?:no\.?|number|id))?\s*[:#\-]?\s*""" +
            """(?=[A-Za-z0-9]*\d)([A-Za-z0-9]{6,})""",
    ),
    Regex("""(?i)\bupi\s*[:/]\s*(?:[a-z0-9]+/)?(\d{9,})"""),
    Regex("""^([A-Z0-9]{10})\s+Confirmed"""),
)

private const val NAME = """([A-Za-z][A-Za-z0-9 &'_*-]{1,40}?)"""
private const val END_OF_NAME =
    """(?=\s+(?:on|ref\w*|via|using|upi|from|to|was|were|is|txn|avl|avail\w*|bal\w*|for|dt|dated|if|not|call|thank\w*|info|utr|rrn)\b|[.,;(\n/]|\s*$)"""
private val VPA = Regex("""(?i)\b(?:to|from|by)\s+(?:vpa\s+)?([A-Za-z0-9._-]+@[A-Za-z][A-Za-z0-9]*)""")
private val UPI_PATH_NAME = Regex("""(?i)\bupi/[a-z0-9]+/\d+/$NAME$END_OF_NAME""")
private val YOU_PAID = Regex("""(?i)\byou paid\s+([A-Za-z][A-Za-z .'-]{1,40}?)\s+(?=[$€£¥₹])""")
private val PAID_YOU = Regex("""(?:^|:\s*)([A-Z][A-Za-z.'-]*(?: [A-Z][A-Za-z.'-]*){0,3}) (?:paid|sent) you\b""")
private val DEBIT_TARGET = Regex("""(?i)\b(?:to|at|towards)\s+$NAME$END_OF_NAME""")
private val CREDIT_SOURCE = Regex("""(?i)\bfrom\s+$NAME$END_OF_NAME""")
private val NOT_A_NAME = Regex("""(?i)^(?:your|a/?c|acct?|account|card|bank|you|the|my|us|this|vpa|upi)\b""")
private val TRAILING_PHONE = Regex("""\s+\+?\d[\d\s-]{6,}$""")

/**
 * True for messages that talk about money without a finished payment: bill reminders, "will be
 * debited", failed payments, payment requests and offers such as "get Rs 500 cashback".
 */
internal fun isUpcomingOrPromotional(body: String) = UPCOMING_OR_PROMO.containsMatchIn(body)

/**
 * Reads a completed payment from a bank, card, UPI or wallet message, or returns null when the
 * text is a one-time code, an offer, a reminder, a failure or has no amount.
 *
 * Amounts may use any common currency and both `1,234.56` and `1.234,56` styles. The direction
 * comes from the first debit or credit word, and "X paid you" counts as a credit.
 */
fun parseTransaction(body: String): Transaction? {
    if (isOneTimeCodeMessage(body) || isUpcomingOrPromotional(body)) return null
    val direction = directionOf(body) ?: return null
    val balance = BALANCE.find(body)
    val money = Currencies.findMoney(body).firstOrNull { m ->
        (balance == null || m.range.first !in balance.range) &&
            !LIMIT_CUE.containsMatchIn(body.substring(maxOf(0, m.range.first - 24), m.range.first))
    }
    val amount =
        money?.value ?: AMOUNT_AFTER_VERB.find(body)?.let { Currencies.parseAmount(it.groupValues[1]) } ?: return null
    return Transaction(
        amount = amount,
        currency = money?.currency,
        direction = direction,
        accountTail = accountTail(body),
        counterparty = counterparty(body, direction),
        availableBalance = balance?.let { Currencies.parseAmount(it.groupValues[1]) },
        reference = REFERENCES.firstNotNullOfOrNull { it.find(body)?.groupValues?.get(1) },
    )
}

private fun directionOf(body: String): TransactionDirection? {
    val debit = STRONG_DEBIT.find(body)?.range?.first
    val credit = STRONG_CREDIT.find(body)?.range?.first
    return when {
        credit != null && (debit == null || credit <= debit) -> TransactionDirection.Credit
        debit != null -> TransactionDirection.Debit
        else -> if (WEAK_DEBIT.containsMatchIn(body)) TransactionDirection.Debit else null
    }
}

private fun accountTail(body: String): String? =
    (ACCOUNT.find(body) ?: MASKED_TAIL.find(body))?.groupValues?.get(1)?.takeLast(4)

private fun counterparty(body: String, direction: TransactionDirection): String? {
    VPA.find(body)?.let { return it.groupValues[1] }
    UPI_PATH_NAME.find(body)?.let { return clean(it.groupValues[1]) }
    if (direction == TransactionDirection.Debit) YOU_PAID.find(body)?.let { return clean(it.groupValues[1]) }
    if (direction == TransactionDirection.Credit) PAID_YOU.find(body)?.let { return clean(it.groupValues[1]) }
    val pattern = if (direction == TransactionDirection.Debit) DEBIT_TARGET else CREDIT_SOURCE
    return pattern.findAll(body).map { clean(it.groupValues[1]) }.firstOrNull { !NOT_A_NAME.containsMatchIn(it) }
}

private fun clean(name: String) = name.replace(TRAILING_PHONE, "").trim()
