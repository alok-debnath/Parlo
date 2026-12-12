package io.github.alokdebnath.parlo.core.data.contacts

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization as OrganizationKind
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.Relation
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Profile
import android.provider.ContactsContract.RawContacts
import io.github.alokdebnath.parlo.core.model.LabeledValue

/**
 * Writes a [ContactDraft] to the provider in one batch, so a contact is never half-saved.
 *
 * Editing replaces the raw contact's rows of every kind Parlo edits; rows of other kinds (for
 * example a messaging app's) are left alone. Blocking: call from a background thread.
 */
internal class ContactWriter(private val resolver: () -> ContentResolver) {

    /** Saves [draft] and returns the contact id it belongs to. */
    fun save(draft: ContactDraft): Long? {
        val ops = ArrayList<ContentProviderOperation>()
        val rawContactsUri = if (draft.isProfile) Profile.CONTENT_RAW_CONTACTS_URI else RawContacts.CONTENT_URI
        val dataUri = if (draft.isProfile) PROFILE_DATA_URI else Data.CONTENT_URI
        val existingRawId = draft.rawContactId

        if (existingRawId == null) {
            ops += ContentProviderOperation.newInsert(rawContactsUri)
                .withValue(RawContacts.ACCOUNT_NAME, draft.account?.name)
                .withValue(RawContacts.ACCOUNT_TYPE, draft.account?.type)
                .withValue(RawContacts.STARRED, if (draft.starred) 1 else 0)
                .build()
        } else {
            val managed =
                MANAGED_KINDS + if (draft.photo != PhotoChange.Keep) listOf(Photo.CONTENT_ITEM_TYPE) else emptyList()
            ops += ContentProviderOperation.newDelete(dataUri)
                .withSelection(
                    "${Data.RAW_CONTACT_ID} = ? AND ${Data.MIMETYPE} IN (${managed.joinToString(",") { "?" }})",
                    arrayOf(existingRawId.toString()) + managed,
                )
                .build()
            ops += ContentProviderOperation.newUpdate(ContentUris.withAppendedId(rawContactsUri, existingRawId))
                .withValue(RawContacts.STARRED, if (draft.starred) 1 else 0)
                .build()
        }

        fun row(mime: String, values: ContentValues.() -> Unit) {
            val builder = ContentProviderOperation.newInsert(dataUri)
            if (existingRawId == null) {
                builder.withValueBackReference(Data.RAW_CONTACT_ID, 0)
            } else {
                builder.withValue(Data.RAW_CONTACT_ID, existingRawId)
            }
            builder.withValue(Data.MIMETYPE, mime)
            builder.withValues(ContentValues().apply(values))
            ops += builder.build()
        }

        if (!draft.name.isEmpty) {
            row(StructuredName.CONTENT_ITEM_TYPE) {
                put(StructuredName.PREFIX, draft.name.prefix.trim())
                put(StructuredName.GIVEN_NAME, draft.name.given.trim())
                put(StructuredName.MIDDLE_NAME, draft.name.middle.trim())
                put(StructuredName.FAMILY_NAME, draft.name.family.trim())
                put(StructuredName.SUFFIX, draft.name.suffix.trim())
                put(StructuredName.PHONETIC_GIVEN_NAME, draft.name.phoneticGiven.trim())
                put(StructuredName.PHONETIC_FAMILY_NAME, draft.name.phoneticFamily.trim())
            }
        }
        if (draft.nickname.isNotBlank()) row(Nickname.CONTENT_ITEM_TYPE) { put(Nickname.NAME, draft.nickname.trim()) }
        draft.phones.clean().forEach { row(Phone.CONTENT_ITEM_TYPE) { labeled(it) } }
        draft.emails.clean().forEach { row(Email.CONTENT_ITEM_TYPE) { labeled(it) } }
        draft.addresses.clean().forEach { row(StructuredPostal.CONTENT_ITEM_TYPE) { labeled(it) } }
        draft.events.clean().forEach { row(Event.CONTENT_ITEM_TYPE) { labeled(it) } }
        draft.relations.clean().forEach { row(Relation.CONTENT_ITEM_TYPE) { labeled(it) } }
        draft.websites.map(String::trim).filter(String::isNotEmpty).forEach {
            row(Website.CONTENT_ITEM_TYPE) {
                put(Website.URL, it)
                put(Website.TYPE, Website.TYPE_HOMEPAGE)
            }
        }
        if (!draft.organization.isEmpty) {
            row(OrganizationKind.CONTENT_ITEM_TYPE) {
                put(OrganizationKind.COMPANY, draft.organization.company.trim())
                put(OrganizationKind.TITLE, draft.organization.title.trim())
                put(OrganizationKind.DEPARTMENT, draft.organization.department.trim())
            }
        }
        if (draft.note.isNotBlank()) row(Note.CONTENT_ITEM_TYPE) { put(Note.NOTE, draft.note.trim()) }
        if (!draft.isProfile) {
            draft.groupIds.forEach { row(GroupMembership.CONTENT_ITEM_TYPE) { put(GroupMembership.GROUP_ROW_ID, it) } }
        }
        (draft.photo as? PhotoChange.Set)?.let { photo ->
            row(Photo.CONTENT_ITEM_TYPE) {
                put(Photo.PHOTO, photo.jpeg)
                put(Data.IS_SUPER_PRIMARY, 1)
            }
        }

        val results = resolver().applyBatch(ContactsContract.AUTHORITY, ops)
        val rawId = existingRawId ?: results.firstOrNull()?.uri?.let(ContentUris::parseId) ?: return null
        return contactIdOf(rawId, rawContactsUri)
    }

    /** Updates columns of the aggregated contact, such as starred or the ringtone. */
    fun updateContact(contactId: Long, values: ContentValues.() -> Unit) {
        resolver().update(
            ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId),
            ContentValues().apply(values),
            null,
            null,
        )
    }

    private fun contactIdOf(rawId: Long, rawContactsUri: Uri): Long? = resolver().query(
        ContentUris.withAppendedId(rawContactsUri, rawId),
        arrayOf(RawContacts.CONTACT_ID),
        null,
        null,
        null,
    )
        ?.use { if (it.moveToFirst()) it.getLong(0) else null }

    private fun List<LabeledValue>.clean() = map { it.copy(value = it.value.trim()) }.filter { it.value.isNotEmpty() }

    /** DATA1 value, DATA2 type, DATA3 custom label: the same columns for every labelled kind. */
    private fun ContentValues.labeled(value: LabeledValue) {
        put(Data.DATA1, value.value)
        put(Data.DATA2, value.type)
        if (value.label != null) put(Data.DATA3, value.label)
        if (value.isPrimary) put(Data.IS_PRIMARY, 1)
    }

    private companion object {
        val PROFILE_DATA_URI: Uri = Uri.withAppendedPath(Profile.CONTENT_URI, "data")
        val MANAGED_KINDS = arrayOf(
            StructuredName.CONTENT_ITEM_TYPE,
            Nickname.CONTENT_ITEM_TYPE,
            Phone.CONTENT_ITEM_TYPE,
            Email.CONTENT_ITEM_TYPE,
            StructuredPostal.CONTENT_ITEM_TYPE,
            Event.CONTENT_ITEM_TYPE,
            Relation.CONTENT_ITEM_TYPE,
            Website.CONTENT_ITEM_TYPE,
            OrganizationKind.CONTENT_ITEM_TYPE,
            Note.CONTENT_ITEM_TYPE,
            GroupMembership.CONTENT_ITEM_TYPE,
        )
    }
}
