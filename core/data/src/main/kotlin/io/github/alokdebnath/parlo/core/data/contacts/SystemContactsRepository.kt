package io.github.alokdebnath.parlo.core.data.contacts

import android.Manifest
import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.ContactsContract
import android.provider.ContactsContract.AggregationExceptions
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Profile
import android.provider.ContactsContract.RawContacts
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.util.observe
import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.ContactDetails
import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSource
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.DuplicateSet
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
internal class SystemContactsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trash: RoomContactTrashRepository,
) : ContactsRepository {
    private val resolver: ContentResolver get() = context.contentResolver
    private val reader = ContactReader { context.contentResolver }
    private val writer = ContactWriter { context.contentResolver }
    private val vCards = VCardConverter()

    override fun observeContacts(): Flow<List<ContactSummary>> =
        if (canRead()) resolver.observe(Contacts.CONTENT_URI) { reader.contacts() } else flowOf(emptyList())

    override fun observePhones(): Flow<List<ContactPhone>> =
        if (canRead()) resolver.observe(Phone.CONTENT_URI) { reader.phones() } else flowOf(emptyList())

    override fun observeAccountsByContact(): Flow<Map<Long, Set<ContactAccount>>> = if (canRead()) {
        resolver.observe(RawContacts.CONTENT_URI) { reader.accountsByContact() }
    } else {
        flowOf(emptyMap())
    }

    override fun observeSources(): Flow<List<ContactSource>> = observeAccountsByContact().map { byContact ->
        byContact.values.flatten().groupingBy { it }.eachCount()
            .map { (account, count) -> ContactSource(account, count) }
            .sortedWith(compareBy({ !it.account.isDevice }, { it.account.label.lowercase() }))
    }

    override fun observeContact(id: Long): Flow<ContactDetails?> =
        if (canRead()) resolver.observe(Contacts.CONTENT_URI) { reader.details(id) } else flowOf(null)

    override fun observeProfile(): Flow<ContactSummary?> =
        if (canRead()) resolver.observe(Profile.CONTENT_URI) { reader.profile() } else flowOf(null)

    private class CachedDraft(val contactId: Long, val draft: ContactDraft, val readAt: Long)

    @Volatile private var lastDraft: CachedDraft? = null

    override suspend fun loadDraft(contactId: Long): ContactDraft? = withContext(Dispatchers.IO) {
        val draft = if (canRead()) reader.draft(contactId) else null
        lastDraft = draft?.let { CachedDraft(contactId, it, SystemClock.elapsedRealtime()) }
        draft
    }

    override fun cachedDraft(contactId: Long): ContactDraft? = lastDraft
        ?.takeIf { it.contactId == contactId && SystemClock.elapsedRealtime() - it.readAt < DRAFT_CACHE_MS }
        ?.draft

    override suspend fun save(draft: ContactDraft): Long? = withContext(Dispatchers.IO) {
        lastDraft = null
        if (!canWrite()) return@withContext null
        runCatching { writer.save(draft) }.getOrNull()
    }

    override suspend fun setStarred(contactId: Long, starred: Boolean) = withContext(Dispatchers.IO) {
        if (canWrite()) writer.updateContact(contactId) { put(Contacts.STARRED, if (starred) 1 else 0) }
    }

    override suspend fun setRingtone(contactId: Long, ringtoneUri: String?) = withContext(Dispatchers.IO) {
        if (canWrite()) writer.updateContact(contactId) { put(Contacts.CUSTOM_RINGTONE, ringtoneUri) }
    }

    override suspend fun delete(contactIds: Collection<Long>): List<Long> = withContext(Dispatchers.IO) {
        if (!canWrite()) return@withContext emptyList()
        lastDraft = null
        contactIds.mapNotNull { id ->
            val details = reader.details(id) ?: return@mapNotNull null
            val trashId = trash.add(
                details.displayName,
                vCards.toVCardText(listOf(vCards.toVCard(details, reader.photoBytes(id)))),
            )
            resolver.delete(ContentUris.withAppendedId(Contacts.CONTENT_URI, id), null, null)
            trashId
        }
    }

    override suspend fun writableAccounts(): List<ContactAccount> = withContext(Dispatchers.IO) {
        val manager = AccountManager.get(context)
        val writableTypes = ContentResolver.getSyncAdapterTypes()
            .filter { it.authority == ContactsContract.AUTHORITY && it.supportsUploading() }
            .map { it.accountType }
            .toSet()
        val accounts = runCatching { manager.accounts.toList() }.getOrDefault(emptyList())
            .filter { it.type in writableTypes }
            .map { ContactAccount(it.name, it.type, it.name) }
        listOf(ContactAccount.Device) + accounts
    }

    override fun observeDuplicates(): Flow<List<DuplicateSet>> =
        combine(observeContacts(), observePhones()) { contacts, phones -> findDuplicates(contacts, phones) }

    override suspend fun merge(contactIds: Collection<Long>) = withContext(Dispatchers.IO) {
        if (!canWrite() || contactIds.size < 2) return@withContext
        val rawIds = contactIds.flatMap(reader::rawContactIds)
        val ops = ArrayList<ContentProviderOperation>()
        for (i in rawIds.indices) {
            for (j in i + 1 until rawIds.size) {
                ops += ContentProviderOperation.newUpdate(AggregationExceptions.CONTENT_URI)
                    .withValue(AggregationExceptions.TYPE, AggregationExceptions.TYPE_KEEP_TOGETHER)
                    .withValue(AggregationExceptions.RAW_CONTACT_ID1, rawIds[i])
                    .withValue(AggregationExceptions.RAW_CONTACT_ID2, rawIds[j])
                    .build()
            }
        }
        resolver.applyBatch(ContactsContract.AUTHORITY, ops)
        Unit
    }

    override suspend fun importVCard(uri: Uri, account: ContactAccount?): Int = withContext(Dispatchers.IO) {
        if (!canWrite()) return@withContext 0
        val cards = resolver.openInputStream(uri)?.use(vCards::parse).orEmpty()
        cards.count { card ->
            runCatching { writer.save(vCards.toDraft(card).copy(account = account)) }.getOrNull() !=
                null
        }
    }

    override suspend fun exportVCard(uri: Uri, contactIds: Collection<Long>): Int = withContext(Dispatchers.IO) {
        if (!canRead()) return@withContext 0
        val ids = contactIds.ifEmpty { reader.contacts().map { it.id } }
        val cards = ids.mapNotNull { id -> reader.details(id)?.let { vCards.toVCard(it, reader.photoBytes(id)) } }
        resolver.openOutputStream(uri)?.use { vCards.write(cards, it) }
        cards.size
    }

    override suspend fun phoneNumberAt(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            resolver.query(uri, arrayOf(Phone.NUMBER), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()
    }

    override suspend fun vCardOf(contactId: Long): String? = withContext(Dispatchers.IO) {
        reader.details(contactId)?.let { vCards.toVCardText(listOf(vCards.toVCard(it, null))) }
    }

    private fun canRead() = granted(Manifest.permission.READ_CONTACTS)

    private fun canWrite() = granted(Manifest.permission.WRITE_CONTACTS)

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

/** How long a read draft may open the editor's first frame; after this the editor waits for a fresh read. */
private const val DRAFT_CACHE_MS = 30_000L
