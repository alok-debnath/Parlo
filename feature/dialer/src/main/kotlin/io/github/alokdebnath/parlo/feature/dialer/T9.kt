package io.github.alokdebnath.parlo.feature.dialer

import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.digitsOnly
import java.text.Normalizer

/** A contact number that matches what was typed on the keypad. */
data class KeypadMatch(
    val contact: ContactSummary,
    val number: String,
    val matchedName: Boolean,
    /** For a number match: which digits of [number] the typed digits cover, to highlight. */
    val digitRange: IntRange? = null,
)

private val LETTER_DIGITS: Map<Char, Char> = buildMap {
    "2abc 3def 4ghi 5jkl 6mno 7pqrs 8tuv 9wxyz".split(" ").forEach { group ->
        group.drop(1).forEach { letter -> put(letter, group[0]) }
    }
}

/** The keypad digits a name spells: "Ada Lovelace" -> ["232", "56835223"], one per word. */
internal fun t9Words(name: String): List<String> = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFD)
    .split(' ', '-', '.', ',')
    .map { word -> word.mapNotNull { LETTER_DIGITS[it] ?: it.takeIf(Char::isDigit) }.joinToString("") }
    .filter { it.isNotEmpty() }

/**
 * Which characters of [name] the keypad [typed] digits spell, for highlighting: the letters from
 * the matching word onwards, one per digit, skipping spaces and punctuation. Empty when the name
 * doesn't match.
 */
internal fun t9MatchedIndices(name: String, typed: String): List<Int> {
    val digits = typed.digitsOnly()
    if (digits.isEmpty()) return emptyList()
    // (index in name, keypad digit) for every letter or digit, grouped into words.
    val words = mutableListOf<MutableList<Pair<Int, Char>>>(mutableListOf())
    name.forEachIndexed { i, c ->
        if (c in WORD_BREAKS) {
            if (words.last().isNotEmpty()) words += mutableListOf<Pair<Int, Char>>()
        } else {
            val base = Normalizer.normalize(c.lowercase(), Normalizer.Form.NFD).first()
            val digit = LETTER_DIGITS[base] ?: base.takeIf(Char::isDigit)
            if (digit != null) words.last() += i to digit
        }
    }
    for (start in words.indices) {
        val run = words.drop(start).flatten()
        if (run.size >= digits.length && run.take(digits.length).map { it.second }.joinToString("") == digits) {
            return run.take(digits.length).map { it.first }
        }
    }
    return emptyList()
}

private val WORD_BREAKS = charArrayOf(' ', '-', '.', ',')

/** Why a contact matched what was typed, best first. Lower is better. */
internal enum class MatchKind {
    /** The digits spell the start of the whole name ("666" for "Mom"). */
    NAME_START,

    /** The digits spell the start of a later word, or a run of words. */
    NAME_WORD,

    /** The digits are the start of a number, with or without its country code or trunk 0. */
    NUMBER_START,

    /** The digits appear somewhere inside a number. */
    NUMBER_INSIDE,
}

/** Fewest typed digits that count as the start of a number; fewer are too common to mean it. */
private const val MIN_NUMBER_START_DIGITS = 3

/** Fewest typed digits that count as part of a number. */
private const val MIN_NUMBER_INSIDE_DIGITS = 2

/**
 * One way to start dialling a number: [digits] is [lead] extra digits (trunk 0, country code)
 * followed by the saved number's digits from [restAt] on.
 */
internal class StartForm(val digits: String, val lead: Int, val restAt: Int) {
    /**
     * Where [typedLength] typed digits (a prefix of [digits]) sit among the digits of [saved]. The
     * lead is covered only when [saved] has it too; otherwise only the digits after it count.
     */
    fun highlight(saved: String, typedLength: Int): IntRange? {
        val leadSaved = restAt >= lead && saved.regionMatches(restAt - lead, digits, 0, lead)
        val range = if (leadSaved) {
            (restAt - lead) until (restAt - lead + typedLength)
        } else {
            restAt until (restAt + typedLength - lead)
        }
        return range.takeUnless { it.isEmpty() }
    }
}

/**
 * The ways a number can be started: as saved, its national number ("9876543210"), with the trunk
 * 0 ("09876543210"), with the country code ("919876543210", "00919876543210"). [region] is the
 * country a number saved without a country code belongs to. Codes and dial strings (`*#,;`)
 * and numbers that don't parse are started only as saved.
 */
internal fun numberStartForms(number: String, region: String): List<StartForm> {
    val saved = number.digitsOnly()
    val asSaved = StartForm(saved, 0, 0)
    if (number.any { it in ",;*#" }) return listOf(asSaved)
    val util = PhoneNumberUtil.getInstance()
    // "00" is the international prefix nearly everywhere, so it is read as "+" before parsing.
    val normalised = number.trim().let { if (it.startsWith("00")) "+" + it.drop(2) else it }
    val parsed = try {
        util.parse(normalised, region)
    } catch (_: NumberParseException) {
        return listOf(asSaved)
    }
    val national = util.getNationalSignificantNumber(parsed)
    val nationalAt = saved.indexOf(national)
    if (national.isEmpty() || nationalAt < 0) return listOf(asSaved)
    val code = parsed.countryCode.toString()
    return listOf(
        asSaved,
        StartForm(national, 0, nationalAt),
        StartForm("0$national", 1, nationalAt),
        StartForm(code + national, code.length, nationalAt),
        StartForm("00$code$national", code.length + 2, nationalAt),
    ).distinctBy { it.digits }
}

/**
 * Everything keypad matching needs, worked out once per contacts change so that a key press only
 * compares digits: the keypad digits each name spells from each word onwards, and the numbers by
 * contact with the forms each can be started with ([region] is the phone's country).
 */
internal class KeypadIndex(private val contacts: List<ContactSummary>, phones: List<ContactPhone>, region: String) {
    private class Entry(val phone: ContactPhone, val starts: List<StartForm>)

    private val entriesByContact: Map<Long, List<Entry>> =
        phones.map { Entry(it, numberStartForms(it.number, region)) }.groupBy { it.phone.contactId }
    private val nameSuffixes: List<List<String>> = contacts.map { contact ->
        val words = t9Words(contact.name)
        words.indices.map { start -> words.drop(start).joinToString("") }
    }

    private class Candidate(val match: KeypadMatch, val kind: MatchKind, val nameLength: Int, val starred: Boolean)

    /**
     * Contacts matching [typed], best first:
     * 1. a name starting with the digits ("666" -> Mom), shorter names first;
     * 2. a later word of a name starting with them;
     * 3. a number starting with them (3+ digits), country code and trunk 0 optional;
     * 4. a number containing them (2+ digits).
     * Within a kind a starred contact comes first, then the list's own order.
     */
    fun matches(typed: String, limit: Int = 20): List<KeypadMatch> {
        val digits = typed.digitsOnly()
        if (digits.isEmpty()) return emptyList()

        val found = mutableListOf<Candidate>()
        contacts.forEachIndexed { i, contact ->
            val entries = entriesByContact[contact.id].orEmpty()
            val suffixes = nameSuffixes[i]
            val fullName = suffixes.firstOrNull()
            val nameKind = when {
                fullName?.startsWith(digits) == true -> MatchKind.NAME_START
                suffixes.any { it.startsWith(digits) } -> MatchKind.NAME_WORD
                else -> null
            }
            if (nameKind != null) {
                val length = fullName?.length ?: 0
                entries.forEach {
                    found += Candidate(KeypadMatch(contact, it.phone.number, true), nameKind, length, contact.starred)
                }
            } else {
                entries.forEach { entry ->
                    val (kind, range) = numberMatch(entry, digits) ?: return@forEach
                    found += Candidate(KeypadMatch(contact, entry.phone.number, false, range), kind, 0, contact.starred)
                }
            }
        }

        return found
            .sortedWith(compareBy<Candidate> { it.kind }.thenBy { it.nameLength }.thenBy { !it.starred })
            .map { it.match }
            .distinctBy { it.contact.id to it.number.digitsOnly() }
            .take(limit)
    }

    /** How [digits] match the number and which of its digits they cover, or null when they don't. */
    private fun numberMatch(entry: Entry, digits: String): Pair<MatchKind, IntRange?>? {
        val saved = entry.phone.digits
        if (digits.length >= MIN_NUMBER_START_DIGITS) {
            val start = entry.starts.firstOrNull { it.digits.startsWith(digits) }
            if (start != null) return MatchKind.NUMBER_START to start.highlight(saved, digits.length)
        }
        val at = saved.indexOf(digits)
        return if (digits.length >= MIN_NUMBER_INSIDE_DIGITS && at >= 0) {
            MatchKind.NUMBER_INSIDE to (at until at + digits.length)
        } else {
            null
        }
    }
}
