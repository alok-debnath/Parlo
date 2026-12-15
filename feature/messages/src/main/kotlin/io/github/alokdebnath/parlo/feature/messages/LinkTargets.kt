package io.github.alokdebnath.parlo.feature.messages

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale
import java.util.regex.Matcher
import java.util.regex.Pattern

/** What a tappable stretch of a message opens. */
internal sealed interface LinkTarget {
    data class Web(val url: String) : LinkTarget

    data class Email(val address: String) : LinkTarget

    /** [number] is digits, with a leading plus when the text had one. */
    data class Phone(val number: String) : LinkTarget

    /** A date, with its time when the text gave one ([allDay] otherwise). */
    data class Date(val start: LocalDateTime, val allDay: Boolean) : LinkTarget
}

/** The characters [start] until [end] of a text, and what they open. */
internal data class LinkSpan(val start: Int, val end: Int, val target: LinkTarget)

/**
 * The links in [text], in order and never overlapping: web addresses, email addresses, dates and
 * times, and phone numbers. [reference] is the day the text was written, for "tomorrow 5pm" and
 * for a date that names no year. One-time codes, amounts and account numbers are left alone: a
 * phone number needs a shape only phone numbers have (a plus, a Indian mobile's ten digits, a
 * toll-free 1800 number, a separated group of digits). A numeric date such as 3/4/2026 reads day
 * first unless [monthFirst] (the device's own order, by default).
 */
internal fun findLinks(
    text: String,
    reference: LocalDate,
    monthFirst: Boolean = localeIsMonthFirst(),
): List<LinkSpan> {
    val spans = ArrayList<LinkSpan>()
    fun add(start: Int, end: Int, target: LinkTarget) {
        if (end <= start || spans.any { it.start < end && start < it.end }) return
        spans += LinkSpan(start, end, target)
    }
    for (m in EMAIL.matcher(text).hits()) add(m.start(), m.end(), LinkTarget.Email(m.group()))
    for (m in WEB.matcher(text).hits()) {
        val url = trimTrailingPunctuation(m.group())
        if (isBareAmbiguousHost(url)) continue
        add(m.start(), m.start() + url.length, LinkTarget.Web(if (url.contains("://")) url else "https://$url"))
    }
    for (span in findDates(text, reference, monthFirst)) add(span.start, span.end, span.target)
    for (m in PHONE.matcher(text).hits()) {
        val before = text.substring(maxOf(0, m.start() - CUE_WINDOW), m.start())
        // Digits that follow the number ("9876543210 2 times") are not part of it.
        var found = m.group()
        while (!isPhoneNumber(found, before)) {
            val cut = found.lastIndexOfAny(charArrayOf(' ', '-'))
            if (cut < 0) break
            found = found.substring(0, cut).trimEnd()
        }
        if (isPhoneNumber(found, before)) {
            val digits = found.filter(Char::isDigit)
            add(
                m.start(),
                m.start() + found.length,
                LinkTarget.Phone(if (found.startsWith("+")) "+$digits" else digits),
            )
        }
    }
    return spans.sortedBy { it.start }
}

private fun Matcher.hits(): Sequence<Matcher> = generateSequence { if (find()) this else null }

private fun trimTrailingPunctuation(url: String): String {
    var end = url.length
    while (end > 0) {
        val last = url[end - 1]
        val unbalancedBracket = last == ')' && url.count { it == ')' } > url.count { it == '(' }
        if (last in ".,;:!?'\"]}" || unbalancedBracket) end-- else break
    }
    return url.substring(0, end)
}

// region Phone numbers

private const val CUE_WINDOW = 24
private val PHONE = Pattern.compile("""(?<![\w.,/+:-])\+?\d[\d \-()]{5,20}\d(?!\w)""")
private val MONEY_CUE = Regex("""(?:rs|inr|usd|eur|₹|\$|€|£)\.?\s*$""", RegexOption.IGNORE_CASE)
private val ACCOUNT_CUE = Regex(
    """(?<![A-Za-z])(?:a/?c|acct|account|ref|txn|utr|card|order|id)(?:\s*(?:no|number|num|#))?\W*$""",
    RegexOption.IGNORE_CASE,
)

/** Whether [found] (digits with spaces, dashes and brackets) is a phone number, given the text [before] it. */
internal fun isPhoneNumber(found: String, before: String): Boolean {
    if (MONEY_CUE.containsMatchIn(before) || ACCOUNT_CUE.containsMatchIn(before)) return false
    val digits = found.filter(Char::isDigit)
    val formatted = found.any { it == ' ' || it == '-' || it == '(' }
    return when {
        found.startsWith("+") -> digits.length in 8..15
        digits.startsWith("1800") || digits.startsWith("1860") -> digits.length in 10..12
        digits.length == 10 -> digits[0] in '6'..'9' || formatted
        digits.length == 11 -> digits[0] == '0'
        digits.length == 12 -> digits.startsWith("91") && digits[2] in '6'..'9'
        else -> false
    }
}

// endregion

// region Web and email

private val AMBIGUOUS_TLDS = setOf("me", "in", "co", "app")

/**
 * A bare "Thanks.me", "log.in" or "ok.co": these endings are also ordinary words after a full stop, so
 * they only count as addresses with a scheme, "www.", or a path.
 */
private fun isBareAmbiguousHost(url: String): Boolean {
    if ("://" in url || url.startsWith("www.", ignoreCase = true) || url.any { it in "/?#" }) return false
    return url.substringBefore(':').substringAfterLast('.').lowercase(Locale.ROOT) in AMBIGUOUS_TLDS
}

private val EMAIL = Pattern.compile("""[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+""")
private const val TLDS = "com|org|net|edu|gov|in|io|co|app|dev|me|info|biz|ly|link|xyz|online|site|store|shop|page|uk"
private val WEB = Pattern.compile(
    """(?<![\w@./-])(?:https?://[^\s<>"]+|(?:www\.)?(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\.)+(?:$TLDS)\b""" +
        """(?::\d+)?(?:[/?#][^\s<>"]*)?)""",
    Pattern.CASE_INSENSITIVE,
)

// endregion

// region Dates

private const val MONTHS = "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|" +
    "sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"
private const val WEEKDAYS = "mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|" +
    "sat(?:urday)?|sun(?:day)?"

private val IGNORE = Pattern.CASE_INSENSITIVE
private val ISO_DATE = Pattern.compile("""\b(20\d\d)-(\d\d)-(\d\d)(?!\d)""")
private val NUMERIC_DATE = Pattern.compile("""(?<![\d/.-])(\d{1,2})[/-](\d{1,2})[/-](\d{4}|\d{2})(?![\d/-])""")
private val DAY_MONTH = Pattern.compile(
    """(?<![\d/.-])(\d{1,2})(?:st|nd|rd|th)?[ -]?($MONTHS)\b\.?(?:[ ,]+(20\d\d)(?!\d))?""",
    IGNORE,
)
private val MONTH_DAY = Pattern.compile(
    """(?<![A-Za-z])($MONTHS)\b\.?[ -]?(\d{1,2})(?:st|nd|rd|th)?(?!\d)(?:,?\s+(20\d\d)(?!\d))?""",
    IGNORE,
)
private val RELATIVE_DAY = Pattern.compile(
    """\b(today|tonight|tomorrow|tmrw|tmr|day after tomorrow|(?:(next|this|coming)\s+)?($WEEKDAYS))\b""",
    IGNORE,
)

/** What may sit between a date and its time: "Dec 15 at 5 PM", "13 Dec, 17:30", "2026-12-13T17:30". */
private val TIME = Pattern.compile(
    """\s*(?:,|@|-|at|by|before|t)?\s*""" +
        """(?:(1[0-2]|0?[1-9])(?:[:.]([0-5]\d))?\s?([ap])\.?m\b\.?|([01]?\d|2[0-3]):([0-5]\d)(?!\d))""",
    IGNORE,
)

private fun findDates(text: String, reference: LocalDate, monthFirst: Boolean): List<LinkSpan> {
    val spans = ArrayList<LinkSpan>()
    fun add(m: Matcher, date: LocalDate?, timeRequired: Boolean = false) {
        if (date == null) return
        val time = timeAfter(text, m.end())
        if (time == null && timeRequired) return
        val end = time?.end ?: m.end()
        spans += LinkSpan(m.start(), end, LinkTarget.Date(date.atTime(time?.value ?: LocalTime.MIDNIGHT), time == null))
    }
    ISO_DATE.matcher(text).hits().forEach { m ->
        add(m, dateOf(m.group(1).toInt(), m.group(2).toInt(), m.group(3).toInt()))
    }
    NUMERIC_DATE.matcher(text).hits().forEach { m ->
        val year = m.group(3).toInt().let { if (it < 100) 2000 + it else it }
        val (first, second) = m.group(1).toInt() to m.group(2).toInt()
        add(m, if (monthFirst) dateOf(year, first, second) else dateOf(year, second, first))
    }
    DAY_MONTH.matcher(text).hits().forEach { m ->
        add(
            m,
            namedDate(reference, m.group(3), m.group(2), m.group(1)),
            timeRequired = isLoneMay(m.group(2), m.group(3)),
        )
    }
    MONTH_DAY.matcher(text).hits().forEach { m ->
        add(
            m,
            namedDate(reference, m.group(3), m.group(1), m.group(2)),
            timeRequired = isLoneMay(m.group(1), m.group(3)),
        )
    }
    RELATIVE_DAY.matcher(text).hits().forEach { m ->
        // "tomorrow" or "Friday" alone is just a word; with a time it is an appointment.
        add(m, relativeDate(reference, m.group(1).lowercase(Locale.ROOT), m.group(2), m.group(3)), timeRequired = true)
    }
    return spans
}

/** "may 10" is as likely the verb; "May 10" or "may 10 2027" is a date. */
private fun isLoneMay(month: String, year: String?) = month == "may" && year == null

/** Whether the device writes 12/31/2026 (month first, as in the US) rather than 31/12/2026. */
internal fun localeIsMonthFirst(locale: Locale = Locale.getDefault()): Boolean {
    val pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(
        FormatStyle.SHORT,
        null,
        IsoChronology.INSTANCE,
        locale,
    )
    val month = pattern.indexOf('M')
    val day = pattern.indexOf('d')
    return month in 0 until (if (day < 0) Int.MAX_VALUE else day)
}

private class TimeMatch(val value: LocalTime, val end: Int)

private fun timeAfter(text: String, from: Int): TimeMatch? {
    val m = TIME.matcher(text).region(from, text.length)
    if (!m.lookingAt()) return null
    val value = if (m.group(1) != null) {
        val hour = m.group(1).toInt() % 12 + if (m.group(3).equals("p", ignoreCase = true)) 12 else 0
        LocalTime.of(hour, m.group(2)?.toInt() ?: 0)
    } else {
        LocalTime.of(m.group(4).toInt(), m.group(5).toInt())
    }
    return TimeMatch(value, m.end())
}

private fun dateOf(year: Int, month: Int, day: Int): LocalDate? = runCatching {
    LocalDate.of(year, month, day)
}.getOrNull()

/** A date written with a month name; without a year it is the next one that isn't long past. */
private fun namedDate(reference: LocalDate, year: String?, month: String, day: String): LocalDate? {
    val monthNumber = MONTH_NAMES.indexOf(month.take(3).lowercase(Locale.ROOT)) + 1
    if (year != null) return dateOf(year.toInt(), monthNumber, day.toInt())
    val date = dateOf(reference.year, monthNumber, day.toInt()) ?: return null
    return if (date.isBefore(reference.minusMonths(PAST_MONTHS))) date.plusYears(1) else date
}

private fun relativeDate(reference: LocalDate, word: String, modifier: String?, weekday: String?): LocalDate? {
    if (weekday != null) {
        val target = WEEKDAY_NAMES.indexOf(weekday.take(3).lowercase(Locale.ROOT))
        if (target < 0) return null
        val ahead = (target + 1 - reference.dayOfWeek.value + DAYS_IN_WEEK) % DAYS_IN_WEEK
        val nextWeek = modifier.equals("next", ignoreCase = true) && ahead == 0
        return reference.plusDays((if (nextWeek) DAYS_IN_WEEK else ahead).toLong())
    }
    return when (word) {
        "today", "tonight" -> reference
        "day after tomorrow" -> reference.plusDays(2)
        else -> reference.plusDays(1)
    }
}

private val MONTH_NAMES = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
private val WEEKDAY_NAMES = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

/** A named date with no year this many months before the text's day is read as next year's. */
private const val PAST_MONTHS = 6L
private const val DAYS_IN_WEEK = 7

// endregion
