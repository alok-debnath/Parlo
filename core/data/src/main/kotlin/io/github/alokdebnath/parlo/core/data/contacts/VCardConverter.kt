package io.github.alokdebnath.parlo.core.data.contacts

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import ezvcard.VCard
import ezvcard.VCardVersion
import ezvcard.io.text.VCardReader
import ezvcard.io.text.VCardWriter
import ezvcard.parameter.AddressType
import ezvcard.parameter.EmailType
import ezvcard.parameter.ImageType
import ezvcard.parameter.TelephoneType
import ezvcard.property.Address
import ezvcard.property.Anniversary
import ezvcard.property.Birthday
import ezvcard.property.Organization
import ezvcard.property.Photo
import ezvcard.property.StructuredName
import ezvcard.property.Telephone
import io.github.alokdebnath.parlo.core.model.ContactDetails
import io.github.alokdebnath.parlo.core.model.LabeledValue
import io.github.alokdebnath.parlo.core.model.Organization as ParloOrganization
import io.github.alokdebnath.parlo.core.model.StructuredName as ParloName
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

/** Converts between Parlo's contacts and vCard 3.0, the format every contacts app reads. */
internal class VCardConverter {
    fun parse(input: InputStream): List<VCard> = runCatching {
        VCardReader(input).use { it.readAll() }
    }.getOrDefault(emptyList())

    fun write(cards: List<VCard>, output: OutputStream) {
        VCardWriter(output, VCardVersion.V3_0).use { writer ->
            writer.isAddProdId = false
            cards.forEach(writer::write)
        }
    }

    fun toVCardText(cards: List<VCard>): String = ByteArrayOutputStream().use { out ->
        write(cards, out)
        out.toString(Charsets.UTF_8.name())
    }

    fun toVCard(contact: ContactDetails, photo: ByteArray?): VCard = VCard().apply {
        setFormattedName(contact.displayName)
        structuredName = StructuredName().apply {
            given = contact.name.given.ifBlank { null }
            family = contact.name.family.ifBlank { null }
            if (contact.name.prefix.isNotBlank()) prefixes += contact.name.prefix
            if (contact.name.middle.isNotBlank()) additionalNames += contact.name.middle
            if (contact.name.suffix.isNotBlank()) suffixes += contact.name.suffix
        }
        if (contact.nickname.isNotBlank()) setNickname(contact.nickname)
        contact.phones.forEach { addTelephoneNumber(it.value, *phoneTypes(it.type)) }
        contact.emails.forEach { addEmail(it.value, *emailTypes(it.type)) }
        contact.addresses.forEach { value ->
            addAddress(
                Address().apply {
                    label = value.value
                    streetAddress = value.value
                    types +=
                        addressTypes(value.type)
                },
            )
        }
        contact.events.forEach { event ->
            when (event.type) {
                Event.TYPE_BIRTHDAY -> birthday = Birthday(event.value)
                Event.TYPE_ANNIVERSARY -> anniversary = Anniversary(event.value)
            }
        }
        contact.websites.forEach(::addUrl)
        if (!contact.organization.isEmpty) {
            organization = Organization().apply {
                values +=
                    listOf(contact.organization.company, contact.organization.department).filter { it.isNotBlank() }
            }
            if (contact.organization.title.isNotBlank()) addTitle(contact.organization.title)
        }
        if (contact.note.isNotBlank()) addNote(contact.note)
        photo?.let { addPhoto(Photo(it, ImageType.JPEG)) }
        if (contact.starred) addExtendedProperty(STARRED_PROPERTY, "1")
    }

    fun toDraft(card: VCard): ContactDraft {
        val structured = card.structuredName
        val formatted = card.formattedName?.value.orEmpty()
        val name = if (structured != null) {
            ParloName(
                prefix = structured.prefixes.joinToString(" "),
                given = structured.given.orEmpty(),
                middle = structured.additionalNames.joinToString(" "),
                family = structured.family.orEmpty(),
                suffix = structured.suffixes.joinToString(" "),
            )
        } else {
            ParloName(given = formatted)
        }
        val organization = card.organization
        return ContactDraft(
            name = if (name.isEmpty) ParloName(given = formatted) else name,
            nickname = card.nickname?.values?.firstOrNull().orEmpty(),
            phones = card.telephoneNumbers.mapNotNull { tel -> tel.text?.let { LabeledValue(it, phoneType(tel)) } },
            emails = card.emails.mapNotNull { email ->
                email.value?.let {
                    LabeledValue(
                        it,
                        if (EmailType.WORK in
                            email.types
                        ) {
                            Email.TYPE_WORK
                        } else {
                            Email.TYPE_HOME
                        },
                    )
                }
            },
            addresses = card.addresses.mapNotNull { address ->
                val text =
                    address.label
                        ?: listOfNotNull(
                            address.streetAddress,
                            address.locality,
                            address.region,
                            address.postalCode,
                            address.country,
                        )
                            .filter { it.isNotBlank() }.joinToString(", ").ifBlank { null }
                text?.let {
                    LabeledValue(
                        it,
                        if (AddressType.WORK in
                            address.types
                        ) {
                            StructuredPostal.TYPE_WORK
                        } else {
                            StructuredPostal.TYPE_HOME
                        },
                    )
                }
            },
            events = listOfNotNull(
                card.birthday?.let { date ->
                    date.text ?: date.date?.toString()
                }?.let { LabeledValue(it, Event.TYPE_BIRTHDAY) },
                card.anniversary?.let { date ->
                    date.text ?: date.date?.toString()
                }?.let { LabeledValue(it, Event.TYPE_ANNIVERSARY) },
            ),
            websites = card.urls.mapNotNull { it.value },
            organization = ParloOrganization(
                company = organization?.values?.getOrNull(0).orEmpty(),
                department = organization?.values?.getOrNull(1).orEmpty(),
                title = card.titles.firstOrNull()?.value.orEmpty(),
            ),
            note = card.notes.joinToString("\n") { it.value.orEmpty() },
            photo = card.photos.firstOrNull()?.data?.let { PhotoChange.Set(it) } ?: PhotoChange.Keep,
            starred = card.getExtendedProperty(STARRED_PROPERTY)?.value == "1",
        )
    }

    private companion object {
        /** Keeps a contact's favourite star through the trash and Parlo-to-Parlo exports. */
        const val STARRED_PROPERTY = "X-PARLO-STARRED"
    }

    private fun phoneTypes(type: Int): Array<TelephoneType> = when (type) {
        Phone.TYPE_MOBILE -> arrayOf(TelephoneType.CELL)
        Phone.TYPE_HOME -> arrayOf(TelephoneType.HOME, TelephoneType.VOICE)
        Phone.TYPE_WORK -> arrayOf(TelephoneType.WORK, TelephoneType.VOICE)
        Phone.TYPE_FAX_WORK -> arrayOf(TelephoneType.WORK, TelephoneType.FAX)
        Phone.TYPE_FAX_HOME -> arrayOf(TelephoneType.HOME, TelephoneType.FAX)
        Phone.TYPE_PAGER -> arrayOf(TelephoneType.PAGER)
        else -> arrayOf(TelephoneType.VOICE)
    }

    private fun phoneType(tel: Telephone): Int = when {
        TelephoneType.CELL in tel.types -> Phone.TYPE_MOBILE
        TelephoneType.FAX in tel.types && TelephoneType.WORK in tel.types -> Phone.TYPE_FAX_WORK
        TelephoneType.FAX in tel.types -> Phone.TYPE_FAX_HOME
        TelephoneType.WORK in tel.types -> Phone.TYPE_WORK
        TelephoneType.HOME in tel.types -> Phone.TYPE_HOME
        TelephoneType.PAGER in tel.types -> Phone.TYPE_PAGER
        else -> Phone.TYPE_MOBILE
    }

    private fun emailTypes(type: Int): Array<EmailType> = if (type ==
        Email.TYPE_WORK
    ) {
        arrayOf(EmailType.WORK, EmailType.INTERNET)
    } else {
        arrayOf(EmailType.HOME, EmailType.INTERNET)
    }

    private fun addressTypes(type: Int): List<AddressType> = if (type ==
        StructuredPostal.TYPE_WORK
    ) {
        listOf(AddressType.WORK)
    } else {
        listOf(AddressType.HOME)
    }
}
