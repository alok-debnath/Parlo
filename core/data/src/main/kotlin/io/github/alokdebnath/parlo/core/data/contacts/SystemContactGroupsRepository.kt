package io.github.alokdebnath.parlo.core.data.contacts

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Groups
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.util.observe
import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.ContactGroup
import io.github.alokdebnath.parlo.core.model.ContactSummary
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

@Singleton
internal class SystemContactGroupsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val contacts: ContactsRepository,
) : ContactGroupsRepository {
    private val resolver get() = context.contentResolver

    override fun observeGroups(): Flow<List<ContactGroup>> = resolver.observe(Groups.CONTENT_SUMMARY_URI) {
        runCatching {
            resolver.query(
                Groups.CONTENT_SUMMARY_URI,
                arrayOf(Groups._ID, Groups.TITLE, Groups.ACCOUNT_NAME, Groups.ACCOUNT_TYPE, Groups.SUMMARY_COUNT),
                "${Groups.DELETED} = 0 AND ${Groups.TITLE} IS NOT NULL AND ${Groups.AUTO_ADD} = 0",
                null,
                "${Groups.TITLE} COLLATE LOCALIZED ASC",
            )?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val accountName = cursor.getString(2)
                        add(
                            ContactGroup(
                                id = cursor.getLong(0),
                                title = cursor.getString(1),
                                account = ContactAccount(accountName, cursor.getString(3), accountName.orEmpty()),
                                memberCount = cursor.getInt(4),
                            ),
                        )
                    }
                }
            }
        }.getOrNull().orEmpty()
    }

    override fun observeMembers(groupId: Long): Flow<List<ContactSummary>> {
        val memberIds = resolver.observe(Data.CONTENT_URI) {
            runCatching {
                resolver.query(
                    Data.CONTENT_URI,
                    arrayOf(Data.CONTACT_ID),
                    "${Data.MIMETYPE} = ? AND ${GroupMembership.GROUP_ROW_ID} = ?",
                    arrayOf(GroupMembership.CONTENT_ITEM_TYPE, groupId.toString()),
                    null,
                )?.use { cursor -> buildSet { while (cursor.moveToNext()) add(cursor.getLong(0)) } }
            }.getOrNull().orEmpty()
        }
        return combine(contacts.observeContacts(), memberIds) { all, ids -> all.filter { it.id in ids } }
    }

    override suspend fun create(title: String, account: ContactAccount?): Long? = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(Groups.TITLE, title.trim())
            put(Groups.ACCOUNT_NAME, account?.name)
            put(Groups.ACCOUNT_TYPE, account?.type)
            put(Groups.GROUP_VISIBLE, 1)
        }
        runCatching { resolver.insert(Groups.CONTENT_URI, values)?.let(ContentUris::parseId) }.getOrNull()
    }

    override suspend fun rename(groupId: Long, title: String) = withContext(Dispatchers.IO) {
        resolver.update(
            ContentUris.withAppendedId(Groups.CONTENT_URI, groupId),
            ContentValues().apply { put(Groups.TITLE, title.trim()) },
            null,
            null,
        )
        Unit
    }

    override suspend fun delete(groupId: Long) = withContext(Dispatchers.IO) {
        resolver.delete(ContentUris.withAppendedId(Groups.CONTENT_URI, groupId), null, null)
        Unit
    }

    override suspend fun addMembers(groupId: Long, contactIds: Collection<Long>) = withContext(Dispatchers.IO) {
        val rawIds = contactIds.flatMap(::firstRawContact)
        val ops = rawIds.map { rawId ->
            ContentProviderOperation.newInsert(Data.CONTENT_URI)
                .withValue(Data.RAW_CONTACT_ID, rawId)
                .withValue(Data.MIMETYPE, GroupMembership.CONTENT_ITEM_TYPE)
                .withValue(GroupMembership.GROUP_ROW_ID, groupId)
                .build()
        }
        if (ops.isNotEmpty()) resolver.applyBatch(ContactsContract.AUTHORITY, ArrayList(ops))
        Unit
    }

    override suspend fun removeMembers(groupId: Long, contactIds: Collection<Long>) = withContext(Dispatchers.IO) {
        contactIds.forEach { contactId ->
            resolver.delete(
                Data.CONTENT_URI,
                "${Data.CONTACT_ID} = ? AND ${Data.MIMETYPE} = ? AND ${GroupMembership.GROUP_ROW_ID} = ?",
                arrayOf(contactId.toString(), GroupMembership.CONTENT_ITEM_TYPE, groupId.toString()),
            )
        }
    }

    private fun firstRawContact(contactId: Long): List<Long> = runCatching {
        resolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            "${ContactsContract.RawContacts.CONTACT_ID} = ? AND ${ContactsContract.RawContacts.DELETED} = 0",
            arrayOf(contactId.toString()),
            null,
        )?.use { if (it.moveToFirst()) listOf(it.getLong(0)) else emptyList() }
    }.getOrNull().orEmpty()
}
