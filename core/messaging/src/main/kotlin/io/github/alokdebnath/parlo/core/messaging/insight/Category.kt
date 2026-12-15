@file:Suppress("ktlint:standard:max-line-length")

package io.github.alokdebnath.parlo.core.messaging.insight

/** The kind of message, used to sort an inbox. */
enum class MessageCategory { Personal, OneTimeCode, Transaction, Update, Promotion }

private val MARKETING = Regex(
    """(?i)\b(?:offers?|sale|discounts?|deals?|coupon|promo\w*|exclusive|hurry|limited[- ]time|shop now|buy now|""" +
        """order now|""" +
        """t&cs?|tnc|unsubscribe|opt[- ]?out|""" +
        """(?:reply|text|txt|send) stop|stop to (?:opt[- ]?out|unsubscribe|end|cancel)|""" +
        """msg (?:&|and) data rates|win|click|bogo|black friday|clearance|flat \d+|get\b[^.\n]{0,30}\bfree|free (?:gift|trial|sample|recharge|data)|""" +
        """cashback (?:offer|of|up ?to)|\d+\s?% (?:off|discount|cashback))\b""",
)
private val MONEY_WORDS =
    Regex("""(?i)\b(?:debited|credited|spent|withdrawn|deposited|txn|transaction|refund(?:ed)?|upi ref)\b""")

/** True when [body] reads like marketing: offers, discounts, "Reply STOP to opt out" and similar. */
internal fun looksLikeMarketing(body: String) = MARKETING.containsMatchIn(body)

/**
 * Sorts a message into a [MessageCategory].
 *
 * - Contacts are always [MessageCategory.Personal].
 * - A phone number that is not a contact is Personal too, unless the text holds a one-time code
 *   (some services send codes from ordinary numbers), then it is [MessageCategory.OneTimeCode].
 * - Business senders and short codes: Indian `-P` ids are Promotion; a one-time code is OneTimeCode;
 *   a payment (or a `-T` id with money words) is Transaction; `-S`, `-G` and other ids are Update.
 *   Ids with no suffix fall back to marketing words, which make them Promotion.
 */
fun categorize(address: String, body: String, fromContact: Boolean): MessageCategory {
    if (fromContact) return MessageCategory.Personal
    val sender = parseSender(address)
    if (sender is Sender.Phone) {
        return if (isOneTimeCodeMessage(body)) MessageCategory.OneTimeCode else MessageCategory.Personal
    }
    val kind = (sender as? Sender.Business)?.kind
    return when {
        kind == SenderKind.Promotional -> MessageCategory.Promotion

        isOneTimeCodeMessage(body) -> MessageCategory.OneTimeCode

        parseTransaction(body) != null -> MessageCategory.Transaction

        kind == SenderKind.Transactional && MONEY_WORDS.containsMatchIn(body) && !isUpcomingOrPromotional(body) ->
            MessageCategory.Transaction

        kind == SenderKind.Service || kind == SenderKind.Government || kind == SenderKind.Transactional -> MessageCategory.Update

        looksLikeMarketing(body) -> MessageCategory.Promotion

        else -> MessageCategory.Update
    }
}
