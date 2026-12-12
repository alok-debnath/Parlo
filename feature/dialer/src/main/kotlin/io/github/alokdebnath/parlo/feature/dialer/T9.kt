package io.github.alokdebnath.parlo.feature.dialer

import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSummary
import java.text.Normalizer

/** A contact number that matches what was typed on the keypad. */
data class KeypadMatch(val contact: ContactSummary, val number: String, val matchedName: Boolean)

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
    val digits = typed.filter(Char::isDigit)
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

/**
 * Everything keypad matching needs, worked out once per contacts change so that a key press only
 * compares digits: the keypad digits each name spells from each word onwards, and the numbers by
 * contact.
 */
internal class KeypadIndex(private val contacts: List<ContactSummary>, private val phones: List<ContactPhone>) {
    private val byId = contacts.associateBy { it.id }
    private val phonesByContact = phones.groupBy { it.contactId }
    private val nameSuffixes: List<List<String>> = contacts.map { contact ->
        val words = t9Words(contact.name)
        words.indices.map { start -> words.drop(start).joinToString("") }
    }

    /**
     * Contacts matching [typed]: names whose word (or run of words) starts with the T9 digits,
     * then numbers containing the digits. Name matches come first, as on One UI.
     */
    fun matches(typed: String, limit: Int = 20): List<KeypadMatch> {
        val digits = typed.filter(Char::isDigit)
        if (digits.isEmpty()) return emptyList()

        val nameMatches = contacts.indices.filter { i -> nameSuffixes[i].any { it.startsWith(digits) } }
            .flatMap { i ->
                val contact = contacts[i]
                phonesByContact[contact.id].orEmpty().map { KeypadMatch(contact, it.number, matchedName = true) }
            }

        val numberMatches = if (digits.length < 2) {
            emptyList()
        } else {
            phones.filter { it.digits.contains(digits) }.mapNotNull { phone ->
                byId[phone.contactId]?.let { KeypadMatch(it, phone.number, matchedName = false) }
            }
        }

        return (nameMatches + numberMatches)
            .distinctBy { it.contact.id to it.number.filter(Char::isDigit) }
            .take(limit)
    }
}
