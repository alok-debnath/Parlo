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
 * Contacts matching [typed]: names whose word (or run of words) starts with the T9 digits,
 * then numbers containing the digits. Name matches come first, as on One UI.
 */
internal fun keypadMatches(
    typed: String,
    contacts: List<ContactSummary>,
    phones: List<ContactPhone>,
    limit: Int = 20,
): List<KeypadMatch> {
    val digits = typed.filter(Char::isDigit)
    if (digits.isEmpty()) return emptyList()
    val byId = contacts.associateBy { it.id }
    val phonesByContact = phones.groupBy { it.contactId }

    val nameMatches = contacts.filter { contact ->
        val words = t9Words(contact.name)
        words.indices.any { start -> words.drop(start).joinToString("").startsWith(digits) }
    }.flatMap { contact ->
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
