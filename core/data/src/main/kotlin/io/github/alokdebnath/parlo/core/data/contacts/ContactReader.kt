package io.github.alokdebnath.parlo.core.data.contacts

import android.content.ContentResolver
import android.content.ContentUris
import android.database.Cursor
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization as OrganizationKind
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Relation
import android.provider.ContactsContract.CommonDataKinds.StructuredName as NameKind
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Profile
import android.provider.ContactsContract.RawContacts
import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.ContactDetails
import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.LabeledValue
import io.github.alokdebnath.parlo.core.model.Organization
import io.github.alokdebnath.parlo.core.model.RawContactRef
import io.github.alokdebnath.parlo.core.model.StructuredName

/** Reads contacts from the provider. Blocking: call from a background thread. */
internal class ContactReader(private val resolver: () -> ContentResolver) {

    fun contacts(): List<ContactSummary> = query(
        Contacts.CONTENT_URI,
        arrayOf(
            Contacts._ID,
            Contacts.LOOKUP_KEY,
            Contacts.DISPLAY_NAME_PRIMARY,
            Contacts.DISPLAY_NAME_ALTERNATIVE,
            Contacts.PHOTO_THUMBNAIL_URI,
            Contacts.STARRED,
            Contacts.HAS_PHONE_NUMBER,
            Contacts.PHONETIC_NAME,
        ),
        selection = "${Contacts.DISPLAY_NAME_PRIMARY} IS NOT NULL",
        sort = "${Contacts.SORT_KEY_PRIMARY} COLLATE LOCALIZED ASC",
    ) { it.toSummary() }

    /** Every contact's accounts, from its raw contacts. */
    fun accountsByContact(): Map<Long, Set<ContactAccount>> = query(
        RawContacts.CONTENT_URI,
        arrayOf(RawContacts.CONTACT_ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
        selection = "${RawContacts.DELETED} = 0 AND ${RawContacts.CONTACT_ID} IS NOT NULL",
    ) { cursor ->
        val name = cursor.getString(1)
        cursor.getLong(0) to ContactAccount(name, cursor.getString(2), name.orEmpty())
    }.groupBy({ it.first }, { it.second }).mapValues { (_, accounts) -> accounts.toSet() }

    fun phones(): List<ContactPhone> = query(
        Phone.CONTENT_URI,
        arrayOf(Phone.CONTACT_ID, Phone.NUMBER, Phone.NORMALIZED_NUMBER),
    ) { cursor ->
        val number = cursor.getString(1).orEmpty()
        ContactPhone(cursor.getLong(0), number, (cursor.getString(2) ?: number).filter(Char::isDigit))
    }

    fun profile(): ContactSummary? = query(
        Profile.CONTENT_URI,
        arrayOf(
            Contacts._ID,
            Contacts.LOOKUP_KEY,
            Contacts.DISPLAY_NAME_PRIMARY,
            Contacts.DISPLAY_NAME_ALTERNATIVE,
            Contacts.PHOTO_THUMBNAIL_URI,
            Contacts.STARRED,
            Contacts.HAS_PHONE_NUMBER,
            Contacts.PHONETIC_NAME,
        ),
    ) { it.toSummary() }.firstOrNull()

    fun rawContactIds(contactId: Long): List<Long> = query(
        RawContacts.CONTENT_URI,
        arrayOf(RawContacts._ID),
        selection = "${RawContacts.CONTACT_ID} = ? AND ${RawContacts.DELETED} = 0",
        args = arrayOf(contactId.toString()),
    ) { it.getLong(0) }

    fun details(contactId: Long): ContactDetails? {
        val contact = query(
            ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId),
            arrayOf(
                Contacts.LOOKUP_KEY,
                Contacts.DISPLAY_NAME_PRIMARY,
                Contacts.PHOTO_URI,
                Contacts.STARRED,
                Contacts.CUSTOM_RINGTONE,
                Contacts.SEND_TO_VOICEMAIL,
            ),
        ) { cursor ->
            ContactHeader(
                lookupKey = cursor.getString(0).orEmpty(),
                displayName = cursor.getString(1).orEmpty(),
                photoUri = cursor.getString(2),
                starred = cursor.getInt(3) == 1,
                ringtone = cursor.getString(4),
                sendToVoicemail = cursor.getInt(5) == 1,
            )
        }.firstOrNull() ?: return null

        val raw = query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts._ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
            selection = "${RawContacts.CONTACT_ID} = ? AND ${RawContacts.DELETED} = 0",
            args = arrayOf(contactId.toString()),
        ) { cursor ->
            val name = cursor.getString(1)
            RawContactRef(cursor.getLong(0), ContactAccount(name, cursor.getString(2), name.orEmpty()))
        }

        val rows = dataRows("${Data.CONTACT_ID} = ?", arrayOf(contactId.toString()))
        return ContactDetails(
            id = contactId,
            lookupKey = contact.lookupKey,
            displayName = contact.displayName,
            name = rows.structuredName(),
            nickname = rows.firstOf(Nickname.CONTENT_ITEM_TYPE)?.data(1).orEmpty(),
            photoUri = contact.photoUri,
            starred = contact.starred,
            ringtoneUri = contact.ringtone,
            sendToVoicemail = contact.sendToVoicemail,
            phones = rows.labeled(Phone.CONTENT_ITEM_TYPE).distinctBy { it.value.filter(Char::isDigit) },
            emails = rows.labeled(Email.CONTENT_ITEM_TYPE).distinctBy { it.value.lowercase() },
            addresses = rows.labeled(StructuredPostal.CONTENT_ITEM_TYPE).distinctBy { it.value },
            events = rows.labeled(Event.CONTENT_ITEM_TYPE).distinctBy { it.value to it.type },
            websites = rows.allOf(Website.CONTENT_ITEM_TYPE).mapNotNull { it.data(1) }.distinct(),
            relations = rows.labeled(Relation.CONTENT_ITEM_TYPE),
            organization = rows.organization(),
            note = rows.allOf(Note.CONTENT_ITEM_TYPE).mapNotNull { it.data(1) }.joinToString("\n"),
            groupIds = rows.allOf(GroupMembership.CONTENT_ITEM_TYPE).mapNotNull { it.data(1)?.toLongOrNull() }.toSet(),
            rawContacts = raw,
        )
    }

    /** The editable draft: data from the contact's first raw contact only. */
    fun draft(contactId: Long): ContactDraft? {
        val details = details(contactId) ?: return null
        val raw = details.rawContacts.firstOrNull() ?: return null
        val rows = dataRows("${Data.RAW_CONTACT_ID} = ?", arrayOf(raw.id.toString()))
        return ContactDraft(
            rawContactId = raw.id,
            account = raw.account.takeUnless { it.isDevice },
            name = rows.structuredName(),
            nickname = rows.firstOf(Nickname.CONTENT_ITEM_TYPE)?.data(1).orEmpty(),
            phones = rows.labeled(Phone.CONTENT_ITEM_TYPE),
            emails = rows.labeled(Email.CONTENT_ITEM_TYPE),
            addresses = rows.labeled(StructuredPostal.CONTENT_ITEM_TYPE),
            events = rows.labeled(Event.CONTENT_ITEM_TYPE),
            websites = rows.allOf(Website.CONTENT_ITEM_TYPE).mapNotNull { it.data(1) },
            relations = rows.labeled(Relation.CONTENT_ITEM_TYPE),
            organization = rows.organization(),
            note = rows.allOf(Note.CONTENT_ITEM_TYPE).mapNotNull { it.data(1) }.joinToString("\n"),
            groupIds = rows.allOf(GroupMembership.CONTENT_ITEM_TYPE).mapNotNull { it.data(1)?.toLongOrNull() }.toSet(),
            starred = details.starred,
        )
    }

    /** The full-size photo, for vCard export. */
    fun photoBytes(contactId: Long): ByteArray? = runCatching {
        Contacts.openContactPhotoInputStream(
            resolver(),
            ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId),
            true,
        )
            ?.use { it.readBytes() }
    }.getOrNull()

    private class ContactHeader(
        val lookupKey: String,
        val displayName: String,
        val photoUri: String?,
        val starred: Boolean,
        val ringtone: String?,
        val sendToVoicemail: Boolean,
    )

    /** One row of the Data table: its MIME type, DATA1–DATA10, and primary flag. */
    private class DataRow(val mime: String, private val values: Array<String?>, val isPrimary: Boolean) {
        fun data(index: Int): String? = values.getOrNull(index - 1)?.takeIf { it.isNotEmpty() }
    }

    private fun dataRows(selection: String, args: Array<String>): List<DataRow> = query(
        Data.CONTENT_URI,
        arrayOf(Data.MIMETYPE, Data.IS_PRIMARY) + DATA_COLUMNS,
        selection,
        args,
    ) { cursor ->
        DataRow(
            mime = cursor.getString(0).orEmpty(),
            values = Array(DATA_COLUMNS.size) { cursor.getString(it + 2) },
            isPrimary = cursor.getInt(1) == 1,
        )
    }

    private fun List<DataRow>.allOf(mime: String) = filter { it.mime == mime }

    private fun List<DataRow>.firstOf(mime: String) = firstOrNull { it.mime == mime }

    /** DATA1 is the value, DATA2 the type and DATA3 the custom label, for every labelled kind. */
    private fun List<DataRow>.labeled(mime: String): List<LabeledValue> = allOf(mime).mapNotNull { row ->
        val value = row.data(1) ?: return@mapNotNull null
        LabeledValue(value, row.data(2)?.toIntOrNull() ?: 0, row.data(3), row.isPrimary)
    }

    private fun List<DataRow>.structuredName(): StructuredName = firstOf(NameKind.CONTENT_ITEM_TYPE)?.let { row ->
        // StructuredName: DATA2 given, DATA3 family, DATA4 prefix, DATA5 middle, DATA6 suffix,
        // DATA7 phonetic given, DATA9 phonetic family.
        StructuredName(
            prefix = row.data(4).orEmpty(),
            given = row.data(2).orEmpty(),
            middle = row.data(5).orEmpty(),
            family = row.data(3).orEmpty(),
            suffix = row.data(6).orEmpty(),
            phoneticGiven = row.data(7).orEmpty(),
            phoneticFamily = row.data(9).orEmpty(),
        )
    } ?: StructuredName()

    private fun List<DataRow>.organization(): Organization = firstOf(OrganizationKind.CONTENT_ITEM_TYPE)?.let { row ->
        // Organization: DATA1 company, DATA4 title, DATA5 department.
        Organization(company = row.data(1).orEmpty(), title = row.data(4).orEmpty(), department = row.data(5).orEmpty())
    } ?: Organization()

    private fun Cursor.toSummary() = ContactSummary(
        id = getLong(0),
        lookupKey = getString(1).orEmpty(),
        name = getString(2).orEmpty(),
        nameAlternative = getString(3) ?: getString(2).orEmpty(),
        photoUri = getString(4)?.takeIf { it.isNotBlank() },
        starred = getInt(5) == 1,
        hasPhoneNumber = getInt(6) == 1,
        phoneticName = getString(7).orEmpty(),
    )

    private fun <T> query(
        uri: android.net.Uri,
        projection: Array<String>,
        selection: String? = null,
        args: Array<String>? = null,
        sort: String? = null,
        map: (Cursor) -> T,
    ): List<T> = runCatching {
        resolver().query(uri, projection, selection, args, sort)?.use { cursor ->
            buildList(cursor.count) { while (cursor.moveToNext()) add(map(cursor)) }
        }
    }.getOrNull().orEmpty()

    private companion object {
        val DATA_COLUMNS = arrayOf(
            Data.DATA1, Data.DATA2, Data.DATA3, Data.DATA4, Data.DATA5,
            Data.DATA6, Data.DATA7, Data.DATA8, Data.DATA9, Data.DATA10,
        )
    }
}
