package io.github.alokdebnath.parlo.core.data.contacts

import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.DuplicateReason
import org.junit.Assert.assertEquals
import org.junit.Test

class DuplicatesTest {
    private fun contact(id: Long, name: String) =
        ContactSummary(id, "k$id", name, name, null, starred = false, hasPhoneNumber = true)

    @Test
    fun sameNameIgnoringCaseAndSpaces() {
        val sets =
            findDuplicates(
                listOf(contact(1, "Ada Lovelace"), contact(2, " ada lovelace "), contact(3, "Grace")),
                emptyList(),
            )

        assertEquals(1, sets.size)
        assertEquals(DuplicateReason.SameName, sets.single().reason)
        assertEquals(listOf(1L, 2L), sets.single().contacts.map { it.id })
    }

    @Test
    fun sameNumberWithDifferentPrefixes() {
        val contacts = listOf(contact(1, "Ada"), contact(2, "A. Lovelace"))
        val phones =
            listOf(ContactPhone(1, "+91 98765 43210", "919876543210"), ContactPhone(2, "098765 43210", "09876543210"))

        val sets = findDuplicates(contacts, phones)

        assertEquals(DuplicateReason.SameNumber, sets.single().reason)
    }

    @Test
    fun aContactIsInOnlyOneSet() {
        val contacts = listOf(contact(1, "Ada"), contact(2, "Ada"), contact(3, "Other"))
        val phones = listOf(ContactPhone(1, "5551234567", "5551234567"), ContactPhone(3, "5551234567", "5551234567"))

        val sets = findDuplicates(contacts, phones)

        assertEquals(1, sets.size)
        assertEquals(DuplicateReason.SameName, sets.single().reason)
    }
}
