package io.github.alokdebnath.parlo.core.data.contacts

import android.net.Uri
import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.ContactDetails
import io.github.alokdebnath.parlo.core.model.ContactGroup
import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSource
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.DuplicateSet
import io.github.alokdebnath.parlo.core.model.TrashedContact
import kotlinx.coroutines.flow.Flow

/** Android's contacts, read and written through the contacts provider. */
interface ContactsRepository {
    /** Every contact, sorted by name; updates when contacts change. Empty without READ_CONTACTS. */
    fun observeContacts(): Flow<List<ContactSummary>>

    /** Every phone number with its contact, for search and keypad matching. */
    fun observePhones(): Flow<List<ContactPhone>>

    /** Each contact's accounts, for hiding accounts from the list. */
    fun observeAccountsByContact(): Flow<Map<Long, Set<ContactAccount>>>

    /** The accounts that hold contacts, with how many each holds. */
    fun observeSources(): Flow<List<ContactSource>>

    fun observeContact(id: Long): Flow<ContactDetails?>

    /** The user's own card ("My profile"), if they have one. */
    fun observeProfile(): Flow<ContactSummary?>

    /** The editable fields of a contact, from its first raw contact. */
    suspend fun loadDraft(contactId: Long): ContactDraft?

    /**
     * The draft [loadDraft] read for [contactId] a moment ago, or null. It lets the editor open with the real
     * form on its first frame; the editor still reads again and replaces it if the contact has changed.
     */
    fun cachedDraft(contactId: Long): ContactDraft?

    /** Creates or updates a contact; returns its contact id. */
    suspend fun save(draft: ContactDraft): Long?

    suspend fun setStarred(contactId: Long, starred: Boolean)

    suspend fun setRingtone(contactId: Long, ringtoneUri: String?)

    /**
     * Moves contacts to Parlo's trash, then deletes them from the phone. Returns the trash ids of
     * the contacts it moved (empty when nothing could be deleted), for undoing exactly this delete.
     */
    suspend fun delete(contactIds: Collection<Long>): List<Long>

    /** Places new contacts can be saved: the device and any writable account. */
    suspend fun writableAccounts(): List<ContactAccount>

    /** Contacts that look like the same person. */
    fun observeDuplicates(): Flow<List<DuplicateSet>>

    /** Links contacts so Android shows them as one. */
    suspend fun merge(contactIds: Collection<Long>)

    /** Reads contacts from a vCard file into [account]; returns how many were imported. */
    suspend fun importVCard(uri: Uri, account: ContactAccount?): Int

    /** Writes [contactIds] (or every contact when empty) to a vCard file; returns how many. */
    suspend fun exportVCard(uri: Uri, contactIds: Collection<Long> = emptyList()): Int

    /** The vCard text for one contact, for sharing. */
    suspend fun vCardOf(contactId: Long): String?

    /** The phone number a contact picker result ([uri], a phone data row) points at, or null when it can't be read. */
    suspend fun phoneNumberAt(uri: Uri): String?
}

/** Contact groups (labels), such as "Family" or "Work". */
interface ContactGroupsRepository {
    fun observeGroups(): Flow<List<ContactGroup>>

    fun observeMembers(groupId: Long): Flow<List<ContactSummary>>

    suspend fun create(title: String, account: ContactAccount?): Long?

    suspend fun rename(groupId: Long, title: String)

    suspend fun delete(groupId: Long)

    suspend fun addMembers(groupId: Long, contactIds: Collection<Long>)

    suspend fun removeMembers(groupId: Long, contactIds: Collection<Long>)
}

/** Deleted contacts, kept for 30 days as One UI does. */
interface ContactTrashRepository {
    fun observeTrash(): Flow<List<TrashedContact>>

    suspend fun restore(ids: Collection<Long>)

    suspend fun deleteForever(ids: Collection<Long>)

    /** Removes entries older than 30 days. */
    suspend fun purgeExpired()
}
