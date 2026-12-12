package io.github.alokdebnath.parlo.core.data.contacts

import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.DuplicateReason
import io.github.alokdebnath.parlo.core.model.DuplicateSet

/** Digits compared for "same number": the last 9, so "+91 98765 43210" matches "098765 43210". */
private const val NUMBER_SUFFIX = 9

/**
 * Finds contacts that look like the same person: the same name, or the same phone number.
 * A contact appears in at most one set, preferring same-name matches.
 */
fun findDuplicates(contacts: List<ContactSummary>, phones: List<ContactPhone>): List<DuplicateSet> {
    val byId = contacts.associateBy { it.id }
    val used = mutableSetOf<Long>()
    val sets = mutableListOf<DuplicateSet>()

    contacts.groupBy { it.name.trim().lowercase() }
        .filterKeys { it.isNotEmpty() }
        .values
        .filter { it.size > 1 }
        .forEach { group ->
            sets += DuplicateSet(group, DuplicateReason.SameName)
            used += group.map { it.id }
        }

    phones.filter { it.digits.length >= 6 }
        .groupBy { it.digits.takeLast(NUMBER_SUFFIX) }
        .values
        .map { entries -> entries.map { it.contactId }.distinct().filter { it !in used }.mapNotNull(byId::get) }
        .filter { it.size > 1 }
        .forEach { group ->
            sets += DuplicateSet(group, DuplicateReason.SameNumber)
            used += group.map { it.id }
        }
    return sets
}
