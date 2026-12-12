package io.github.alokdebnath.parlo.core.data.contacts

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import io.github.alokdebnath.parlo.core.model.ContactDetails
import io.github.alokdebnath.parlo.core.model.LabeledValue
import io.github.alokdebnath.parlo.core.model.Organization
import io.github.alokdebnath.parlo.core.model.StructuredName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VCardConverterTest {
    private val converter = VCardConverter()

    private val ada = ContactDetails(
        id = 1,
        lookupKey = "k",
        displayName = "Ada Lovelace",
        name = StructuredName(given = "Ada", family = "Lovelace"),
        nickname = "Countess",
        photoUri = null,
        starred = true,
        ringtoneUri = null,
        sendToVoicemail = false,
        phones = listOf(
            LabeledValue("+44 20 7946 0000", Phone.TYPE_MOBILE),
            LabeledValue("020 7946 0001", Phone.TYPE_WORK),
        ),
        emails = listOf(LabeledValue("ada@example.com", Email.TYPE_WORK)),
        addresses = emptyList(),
        events = emptyList(),
        websites = listOf("example.com"),
        relations = emptyList(),
        organization = Organization(company = "Analytical Engines", title = "Programmer"),
        note = "First programmer",
        groupIds = emptySet(),
        rawContacts = emptyList(),
    )

    @Test
    fun contactSurvivesARoundTrip() {
        val text = converter.toVCardText(listOf(converter.toVCard(ada, photo = null)))
        val draft = converter.toDraft(converter.parse(text.byteInputStream()).single())

        assertEquals("Ada", draft.name.given)
        assertEquals("Lovelace", draft.name.family)
        assertEquals("Countess", draft.nickname)
        assertEquals(listOf("+44 20 7946 0000", "020 7946 0001"), draft.phones.map { it.value })
        assertEquals(listOf(Phone.TYPE_MOBILE, Phone.TYPE_WORK), draft.phones.map { it.type })
        assertEquals(Email.TYPE_WORK, draft.emails.single().type)
        assertEquals("Analytical Engines", draft.organization.company)
        assertEquals("Programmer", draft.organization.title)
        assertEquals(listOf("example.com"), draft.websites)
        assertEquals("First programmer", draft.note)
        assertTrue("favourite star is kept", draft.starred)
    }

    @Test
    fun cardWithOnlyAFormattedNameKeepsTheName() {
        val text = "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Grace Hopper\r\nTEL;TYPE=CELL:555\r\nEND:VCARD\r\n"
        val draft = converter.toDraft(converter.parse(text.byteInputStream()).single())

        assertEquals("Grace Hopper", draft.name.given)
        assertEquals(Phone.TYPE_MOBILE, draft.phones.single().type)
    }
}
