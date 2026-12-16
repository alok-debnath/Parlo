package io.github.alokdebnath.parlo.feature.contacts

import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.MatchKind
import io.github.alokdebnath.parlo.core.model.SearchQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactMatchTest {
    private fun contact(id: Long, name: String, alternative: String = name, phonetic: String = "") = ContactSummary(
        id,
        "k$id",
        name,
        alternative,
        null,
        starred = false,
        hasPhoneNumber = true,
        phoneticName = phonetic,
    )

    private fun phone(id: Long, number: String) = ContactPhone(id, number, number.filter(Char::isDigit))

    private val contacts = listOf(
        contact(1, "Ada Lovelace", "Lovelace, Ada"),
        contact(2, "Grace Hopper", "Hopper, Grace", phonetic = "Greis Hoper"),
        contact(3, "Alan Turing", "Turing, Alan"),
        contact(4, "Zed Alxn"),
    )
    private val phones = mapOf(
        1L to listOf(phone(1, "+44 20 7946 0000")),
        3L to listOf(phone(3, "555 1234"), phone(3, "555 9876")),
    )

    private fun matchContacts(
        contacts: List<ContactSummary>,
        phones: Map<Long, List<ContactPhone>>,
        query: SearchQuery,
        displayName: (ContactSummary) -> String,
    ) = ContactIndex(contacts, displayName).match(phones, query)

    private fun search(text: String, family: Boolean = false) = matchContacts(
        contacts,
        phones,
        SearchQuery.parse(text)!!,
    ) { if (family) it.nameAlternative else it.name }

    @Test
    fun rankedByKindThenShorterNameThenAlphabetical() {
        assertEquals(listOf("Alan Turing", "Zed Alxn"), search("alan").map { it.contact.name })
        assertEquals(listOf(MatchKind.Prefix, MatchKind.Fuzzy), search("alan").map { it.kind })
    }

    @Test
    fun highlightsTheShownName() {
        assertEquals(listOf(4..7), search("love").single().nameRanges)
        // In "Lovelace, Ada" the same word sits at the start.
        assertEquals(listOf(0..3), search("love", family = true).single().nameRanges)
    }

    @Test
    fun matchesPhoneticNameAndShowsItUnderTheName() {
        val hit = search("greis").single()
        assertEquals("Grace Hopper", hit.contact.name)
        assertEquals("Greis Hoper", hit.detail)
        assertEquals(listOf(0..4), hit.detailRanges)
        assertTrue(hit.nameRanges.isEmpty())
    }

    @Test
    fun matchesNumbersAndShowsTheMatchedOne() {
        val hit = search("9876").single()
        assertEquals(MatchKind.Number, hit.kind)
        assertEquals("555 9876", hit.detail)
        assertEquals(listOf(4..7), hit.detailRanges)
    }

    @Test
    fun nameMatchShowsNoDetail() {
        assertNull(search("ada").single().detail)
    }

    @Test
    fun numbersRankAfterNames() {
        val withNumberName = contacts + contact(5, "5559 Cafe")
        val hits = matchContacts(withNumberName, phones, SearchQuery.parse("555")!!) { it.name }
        assertEquals(listOf("5559 Cafe", "Alan Turing"), hits.map { it.contact.name })
    }

    @Test
    fun shortDigitQueriesFindNoNumbers() {
        assertTrue(search("55").isEmpty())
    }

    @Test
    fun aPhoneticMatchOutranksNothingAboveANameMatch() {
        val list = listOf(
            contact(1, "Zed Pgreis", phonetic = ""),
            contact(2, "Ann Lee", phonetic = "Greis Li"),
        )
        // Name Substring ("greis" inside "Zed Pgreis") still ranks above a phonetic Prefix.
        val hits = matchContacts(list, emptyMap(), SearchQuery.parse("greis")!!) { it.name }
        assertEquals(listOf("Zed Pgreis", "Ann Lee"), hits.map { it.contact.name })
        assertEquals(listOf(MatchKind.Substring, MatchKind.Prefix), hits.map { it.kind })
    }

    @Test
    fun dialsTheMatchedNumberOnlyForNumberMatches() {
        assertEquals("555 9876", search("9876").single().dialNumber("555 1234"))
        assertEquals("555 1234", search("alan").first().dialNumber("555 1234"))
        assertEquals("555 1234", search("greis").single().dialNumber("555 1234"))
        assertNull(search("greis").single().dialNumber(null))
    }

    @Test
    fun aNameMatchKeepsTheFirstNumberEvenWhenAnotherHoldsTheDigits() {
        val list = listOf(contact(1, "Alan 555"))
        val numbers = mapOf(1L to listOf(phone(1, "100 2000"), phone(1, "555 1234")))
        val hit = matchContacts(list, numbers, SearchQuery.parse("555")!!) { it.name }.single()
        assertNull(hit.number)
        assertEquals("100 2000", hit.dialNumber("100 2000"))
    }

    @Test
    fun withSeveralNumbersTheFirstOneMatchingIsUsed() {
        val list = listOf(contact(1, "Zoe"))
        val numbers = mapOf(1L to listOf(phone(1, "555 1111"), phone(1, "555 2222")))
        val hit = matchContacts(list, numbers, SearchQuery.parse("555")!!) { it.name }.single()
        assertEquals("555 1111", hit.number)
        assertEquals("555 1111", hit.dialNumber("555 1111"))
        val second = matchContacts(list, numbers, SearchQuery.parse("2222")!!) { it.name }.single()
        assertEquals("555 2222", second.dialNumber("555 1111"))
    }
}
