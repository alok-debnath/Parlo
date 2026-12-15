package io.github.alokdebnath.parlo.core.messaging.insight

import java.math.BigDecimal

/** An amount found in text. [currency] is an ISO code, or null when the text names none. */
internal data class Money(val value: BigDecimal, val currency: String?, val range: IntRange)

/** Currency symbols and codes, and amount reading for both `1,234.56` and `1.234,56` styles. */
internal object Currencies {
    private val SYMBOLS = mapOf(
        "US$" to "USD", "A$" to "AUD", "C$" to "CAD", "S$" to "SGD", "R$" to "BRL", "MX$" to "MXN",
        "NZ$" to "NZD", "HK$" to "HKD", "$" to "USD", "€" to "EUR", "£" to "GBP", "¥" to "JPY",
        "₹" to "INR", "₱" to "PHP", "৳" to "BDT", "₦" to "NGN",
    )
    private val WORDS = mapOf(
        "rs" to "INR",
        "rp" to "IDR",
        "rm" to "MYR",
        "ksh" to "KES",
        "kshs" to "KES",
        "dhs" to "AED",
        "dh" to "AED",
    )
    private val CODES = (
        "AED AUD BDT BRL CAD CHF CNY EGP EUR GBP GHS HKD IDR INR JPY KES KWD LKR MXN MYR NGN NPR NZD PHP PKR " +
            "QAR SAR SGD THB TZS UGX USD ZAR"
        ).split(' ').toSet()

    private fun alternation(tokens: Collection<String>) =
        tokens.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }

    private val symbolAlt = alternation(SYMBOLS.keys)
    private val wordAlt = alternation(WORDS.keys + CODES)
    private const val NUMBER = """\d[\d.,]*"""
    private val prefixed =
        Regex("""(?<![A-Za-z])($symbolAlt|$wordAlt)\.?\s*($NUMBER)""", RegexOption.IGNORE_CASE)
    private val trailing =
        Regex("""(?<![\d.,])($NUMBER)\s*(${alternation(CODES)}|€)(?![A-Za-z])""", RegexOption.IGNORE_CASE)
    private val endsWithCurrency =
        Regex("""(?<![A-Za-z])(?:$symbolAlt|$wordAlt)\.?\s*[:\-]?\s*$""", RegexOption.IGNORE_CASE)
    private val startsWithCurrency =
        Regex("""^\s*(?:${alternation(CODES)}|€|${Regex.escape("Rs")})(?![A-Za-z])""", RegexOption.IGNORE_CASE)

    /** True when [before] ends in a currency symbol or code, so a number that follows is money. */
    fun endsWithCurrency(before: String) = endsWithCurrency.containsMatchIn(before)

    /** True when [after] starts with a currency code, so a number before it is money. */
    fun startsWithCurrency(after: String) = startsWithCurrency.containsMatchIn(after)

    private fun codeOf(token: String): String? =
        SYMBOLS[token] ?: SYMBOLS[token.uppercase()] ?: WORDS[token.lowercase()]
            ?: token.uppercase().takeIf { it in CODES }

    /** Every amount with a currency in [text], in reading order. */
    fun findMoney(text: String): List<Money> {
        val found = prefixed.findAll(text).mapNotNull { m ->
            parseAmount(m.groupValues[2])?.let { Money(it, codeOf(m.groupValues[1]), m.range) }
        }.toMutableList()
        trailing.findAll(text).forEach { m ->
            if (found.none { m.range.first <= it.range.last && it.range.first <= m.range.last }) {
                parseAmount(m.groupValues[1])?.let { found += Money(it, codeOf(m.groupValues[2]), m.range) }
            }
        }
        return found.sortedBy { it.range.first }
    }

    /**
     * Reads `1,234.56`, `1.234,56`, `1,00,000`, `12,50` and `500`. A single separator followed by
     * exactly three digits counts as a thousands mark; any other single separator is a decimal point.
     */
    fun parseAmount(raw: String): BigDecimal? {
        val s = raw.trimEnd('.', ',')
        if (s.isEmpty()) return null
        val dot = s.lastIndexOf('.')
        val comma = s.lastIndexOf(',')
        val normalized = when {
            dot >= 0 && comma >= 0 -> {
                val decimalAt = maxOf(dot, comma)
                s.substring(0, decimalAt).filter { it.isDigit() } + "." + s.substring(decimalAt + 1)
            }

            dot >= 0 || comma >= 0 -> {
                val sep = if (dot >= 0) '.' else ','
                val parts = s.split(sep)
                if (parts.size > 2 ||
                    (parts.last().length == 3 && parts[0] != "0")
                ) {
                    s.filter { it.isDigit() }
                } else {
                    parts[0] + "." +
                        parts[1]
                }
            }

            else -> s
        }
        return normalized.toBigDecimalOrNull()
    }
}
