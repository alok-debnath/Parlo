package io.github.alokdebnath.parlo.core.messaging.insight

/** Who a text message came from, as far as the address alone can tell. */
sealed interface Sender {
    /** A real phone number, such as `+91 98765 43210`. */
    data class Phone(val number: String) : Sender

    /** A short code such as `57575` or `32665`, used by services. */
    data class ShortCode(val code: String) : Sender

    /**
     * A business sender id. [header] is the brand part in upper case (`HDFCBK`, `GOOGLE`).
     * [prefix] and [kind] only exist for Indian DLT ids like `VM-HDFCBK-S`; elsewhere they are null.
     */
    data class Business(val prefix: String?, val header: String, val kind: SenderKind?) : Sender
}

/** The Indian DLT traffic class a sender id suffix stands for. */
enum class SenderKind(val suffix: Char) {
    Transactional('T'),
    Service('S'),
    Promotional('P'),
    Government('G'),
}

private val PHONE_CHARS = Regex("""[+\d\s\-()]+""")
private val DLT_ID = Regex("""([A-Za-z]{2})-([A-Za-z0-9]{3,9})(?:-([TSPGtspg]))?""")
private val BARE_DLT_ID = Regex("""([A-Za-z0-9]{3,9})-([TSPGtspg])""")

/**
 * Sorts an address into [Sender.Phone] (8 or more digits, or digits with `+`, spaces, dashes or
 * brackets), [Sender.ShortCode] (3 to 7 plain digits) or [Sender.Business] (anything else).
 */
fun parseSender(address: String): Sender {
    val text = address.trim()
    if (PHONE_CHARS.matches(text)) {
        val digits = text.count { it.isDigit() }
        return if (digits < 8 && text.all { it.isDigit() } &&
            digits >= 3
        ) {
            Sender.ShortCode(text)
        } else {
            Sender.Phone(text)
        }
    }
    DLT_ID.matchEntire(text)?.let { m ->
        return Sender.Business(m.groupValues[1].uppercase(), m.groupValues[2].uppercase(), kindOf(m.groupValues[3]))
    }
    BARE_DLT_ID.matchEntire(text)?.let { m ->
        return Sender.Business(null, m.groupValues[1].uppercase(), kindOf(m.groupValues[2]))
    }
    return Sender.Business(null, text.uppercase(), null)
}

private fun kindOf(suffix: String): SenderKind? =
    suffix.firstOrNull()?.uppercaseChar()?.let { c -> SenderKind.entries.first { it.suffix == c } }
