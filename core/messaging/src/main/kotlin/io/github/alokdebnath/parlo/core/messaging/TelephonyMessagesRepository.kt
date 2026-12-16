package io.github.alokdebnath.parlo.core.messaging

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.Telephony.BaseMmsColumns
import android.provider.Telephony.Mms
import android.provider.Telephony.MmsSms
import android.provider.Telephony.Sms
import android.provider.Telephony.TextBasedSmsColumns
import android.provider.Telephony.Threads
import android.util.Log
import android.util.LruCache
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.archive.DeleteResult
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.repository.DeferredDeletes
import io.github.alokdebnath.parlo.core.data.util.PermissionsChanged
import io.github.alokdebnath.parlo.core.data.util.isGranted
import io.github.alokdebnath.parlo.core.data.util.observe
import io.github.alokdebnath.parlo.core.data.util.queryList
import io.github.alokdebnath.parlo.core.database.dao.MessagingDao
import io.github.alokdebnath.parlo.core.database.model.MessageDraftEntity
import io.github.alokdebnath.parlo.core.model.Conversation
import io.github.alokdebnath.parlo.core.model.DeliveryState
import io.github.alokdebnath.parlo.core.model.Message
import io.github.alokdebnath.parlo.core.model.MessageAttachment
import io.github.alokdebnath.parlo.core.model.MessageBox
import io.github.alokdebnath.parlo.core.model.MessageHit
import io.github.alokdebnath.parlo.core.model.MessageKey
import io.github.alokdebnath.parlo.core.model.MessageKind
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.withContext

/**
 * Reads and changes the system's SMS/MMS store (the Telephony provider), the one source of truth for
 * messages: other apps and a restored backup see exactly what Parlo shows. Writes only take effect
 * while Parlo is the default SMS app; the provider ignores them otherwise.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
internal class TelephonyMessagesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope appScope: CoroutineScope,
    private val permissions: PermissionsChanged,
    private val dao: MessagingDao,
) : MessagesRepository {
    private val resolver get() = context.contentResolver

    // Message deletes wait a few seconds so they can be undone; what waits is hidden meanwhile.
    private val messageDeletes = DeferredDeletes(appScope, delete = { id ->
        val uri = if (id <
            0
        ) {
            ContentUris.withAppendedId(Mms.CONTENT_URI, -id)
        } else {
            ContentUris.withAppendedId(Sms.CONTENT_URI, id)
        }
        withContext(Dispatchers.IO) { write { resolver.delete(uri, null, null) } }
        DeleteResult.Deleted
    })

    /** An MMS's addresses never change once stored, so they are read once per message. */
    private val mmsSenders = LruCache<Long, String>(MMS_SENDER_CACHE)

    private val conversations = permissions.changes.map { canRead() }.distinctUntilChanged().flatMapLatest { granted ->
        if (!granted) return@flatMapLatest flowOf(null)
        var first = true
        resolver.observe(*WATCHED) { readConversations() }.transform { rows ->
            // On first open, the threads table already knows which rows are unread. Don't
            // hold up the inbox for two more queries over the entire SMS and MMS stores.
            if (first && rows.any { it.unread }) emit(rows)
            first = false
            emit(if (rows.any { it.unread }) rows.withUnreadCounts(unreadCounts()) else rows)
        }.flowOn(Dispatchers.IO)
    }

    /** The store's conversations with Parlo's own marks on them. */
    private val marked: Flow<List<Conversation>?> =
        combine(conversations, dao.observeMeta(), dao.observeDrafts()) { all, metas, drafts ->
            if (all == null) return@combine null
            val meta = metas.associateBy { it.threadId }
            val draft = drafts.associate { it.threadId to it.text }
            val now = System.currentTimeMillis()
            all.map { conversation ->
                val m = meta[conversation.threadId]
                conversation.copy(
                    // Archived or trashed, a conversation leaves the top; its pin comes back with it.
                    pinned = m?.pinnedAtMillis != null && !m.archived && m.trashedAtMillis == null,
                    archived = m?.archived == true,
                    muted = (m?.mutedUntilMillis ?: 0) > now,
                    draft = draft[conversation.threadId],
                    trashedAtMillis = m?.trashedAtMillis,
                    notSpam = m?.notSpam == true,
                    theme = m?.theme,
                )
            }.sortedWith(
                compareByDescending<Conversation> {
                    if (it.pinned) meta[it.threadId]?.pinnedAtMillis ?: 0 else Long.MIN_VALUE
                }
                    .thenByDescending { it.dateMillis },
            )
        }.distinctUntilChanged()
            .flowOn(Dispatchers.Default)
            // The tab badge, inbox and open chat share the sorted list including drafts and pins.
            .shareIn(appScope, SharingStarted.WhileSubscribed(SHARE_KEEP_ALIVE_MS, 0), replay = 1)

    override fun observeConversations(): Flow<List<Conversation>?> =
        marked.map { all -> all?.filter { it.trashedAtMillis == null } }

    override fun observeTrash(): Flow<List<Conversation>?> =
        marked.map { all -> all?.filter { it.trashedAtMillis != null }?.sortedByDescending { it.trashedAtMillis } }

    override fun observeMessages(threadId: Long, limit: Int): Flow<List<Message>> = combine(
        permissions.changes.flatMapLatest {
            resolver.observe(*WATCHED) { if (canRead()) readMessages(threadId, limit) else emptyList() }
        },
        messageDeletes.hidden,
    ) { all, hidden -> if (hidden.isEmpty()) all else all.filter { it.key.deleteId() !in hidden } }

    override suspend fun threadIdFor(addresses: Collection<String>): Long = withContext(Dispatchers.IO) {
        Threads.getOrCreateThreadId(context, addresses.toSet())
    }

    override suspend fun addressesOf(threadId: Long): List<String> = withContext(Dispatchers.IO) {
        if (!canRead()) return@withContext emptyList()
        val ids = resolver.queryList(
            SIMPLE_THREADS,
            arrayOf(Threads.RECIPIENT_IDS),
            "${Threads._ID} = ?",
            arrayOf("$threadId"),
        ) {
            it.getString(0)
        }.firstOrNull()?.let(::recipientIds).orEmpty()
        val known = canonicalAddresses(ids)
        ids.mapNotNull(known::get)
    }

    override suspend fun markRead(threadId: Long) {
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put(TextBasedSmsColumns.READ, 1)
                put(TextBasedSmsColumns.SEEN, 1)
            }
            val unread = "${TextBasedSmsColumns.THREAD_ID} = ? AND " +
                "(${TextBasedSmsColumns.READ} = 0 OR ${TextBasedSmsColumns.SEEN} = 0)"
            val args = arrayOf("$threadId")
            write { resolver.update(Sms.CONTENT_URI, values, unread, args) }
            write { resolver.update(Mms.CONTENT_URI, values, unread, args) }
        }
        // Read in the app, it needs no notification any more.
        MessageNotifications.cancel(context, threadId)
    }

    override fun deleteMessages(keys: Collection<MessageKey>) = messageDeletes.schedule(keys.map { it.deleteId() })

    override fun undoDeleteMessages() = messageDeletes.undo()

    override suspend fun setPinned(threadIds: Collection<Long>, pinned: Boolean) {
        val now = System.currentTimeMillis()
        threadIds.forEach { id -> dao.updateMeta(id) { it.copy(pinnedAtMillis = if (pinned) now else null) } }
    }

    override suspend fun setArchived(threadIds: Collection<Long>, archived: Boolean) {
        threadIds.forEach { id ->
            dao.updateMeta(id) {
                it.copy(archived = archived)
            }
        }
    }

    override suspend fun setMuted(threadId: Long, untilMillis: Long?) {
        dao.updateMeta(threadId) { it.copy(mutedUntilMillis = untilMillis) }
        if (untilMillis != null) MessageNotifications.cancel(context, threadId)
    }

    override suspend fun setNotSpam(threadId: Long, notSpam: Boolean) = dao.updateMeta(threadId) {
        it.copy(notSpam = notSpam)
    }

    override suspend fun setTheme(threadId: Long, theme: Int?) = dao.updateMeta(threadId) { it.copy(theme = theme) }

    override suspend fun isMuted(threadId: Long): Boolean =
        (dao.meta(threadId)?.mutedUntilMillis ?: 0) > System.currentTimeMillis()

    override suspend fun trashConversations(threadIds: Collection<Long>) {
        val now = System.currentTimeMillis()
        threadIds.forEach { id ->
            dao.updateMeta(id) { it.copy(trashedAtMillis = now) }
            MessageNotifications.cancel(context, id)
        }
    }

    override suspend fun restoreConversations(threadIds: Collection<Long>) {
        threadIds.forEach { id -> dao.updateMeta(id) { it.copy(trashedAtMillis = null) } }
    }

    override suspend fun deleteForever(threadIds: Collection<Long>) {
        if (threadIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            threadIds.forEach { id ->
                write { resolver.delete(ContentUris.withAppendedId(Threads.CONTENT_URI, id), null, null) }
                MessageNotifications.forget(context, id)
                dao.deleteDraft(id)
            }
            dao.deleteMeta(threadIds.toList())
            dao.unstarThreads(threadIds.toList())
        }
    }

    override suspend fun emptyOldTrash() {
        val cutoff = System.currentTimeMillis() - MessagesRepository.TRASH_DAYS * DAY_MILLIS
        deleteForever(dao.trashedBefore(cutoff))
    }

    override suspend fun draft(threadId: Long): String? = dao.draft(threadId)?.text

    override suspend fun saveDraft(threadId: Long, text: String) {
        if (text.isBlank()) {
            dao.deleteDraft(threadId)
        } else {
            dao.saveDraft(MessageDraftEntity(threadId, text, System.currentTimeMillis()))
        }
    }

    override suspend fun search(query: String, limit: Int): List<MessageHit> = withContext(Dispatchers.IO) {
        val text = query.trim()
        if (text.length < MIN_SEARCH_LENGTH || !canRead()) return@withContext emptyList()
        textHits(listOf(like(text)), null, limit) { true }
    }

    override suspend fun searchBy(filter: MessageFilter, query: String, limit: Int): List<MessageHit> =
        withContext(Dispatchers.IO) {
            if (!canRead()) return@withContext emptyList()
            val text = query.trim()
            val must = text.takeIf { it.isNotEmpty() }?.let(::like)
            when (filter) {
                MessageFilter.Links -> textHits(MessageLinks.LINK_LIKES, must, limit, MessageLinks::hasLink)

                MessageFilter.Places -> textHits(MessageLinks.PLACE_LIKES, must, limit, MessageLinks::hasPlace)

                MessageFilter.Images -> mediaHits("image/%", text, limit)

                MessageFilter.Videos -> mediaHits("video/%", text, limit)

                MessageFilter.Starred -> dao.observeStarred().first().asSequence()
                    .filter { text.isEmpty() || it.body.contains(text, ignoreCase = true) }
                    .mapNotNull { row ->
                        val kind = MessageKind.entries.firstOrNull { it.name.equals(row.kind, ignoreCase = true) }
                        kind?.let {
                            MessageHit(
                                row.threadId,
                                MessageKey(it, row.messageId),
                                row.address,
                                row.body,
                                row.dateMillis,
                            )
                        }
                    }
                    .sortedByDescending { it.dateMillis }.take(limit).toList()
            }
        }

    /** A LIKE pattern for text containing [text]. */
    private fun like(text: String) = "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"

    /**
     * Messages whose text matches any of [anyLike] (and [must], when given) and passes [accept]: SMS by body,
     * MMS by their text parts. Reads up to [limit] rows of each before [accept] prunes them.
     */
    private fun textHits(
        anyLike: List<String>,
        must: String?,
        limit: Int,
        accept: (String) -> Boolean,
    ): List<MessageHit> {
        fun clause(column: String) = "(" + anyLike.joinToString(" OR ") { "$column LIKE ? ESCAPE '\\'" } + ")" +
            if (must != null) " AND $column LIKE ? ESCAPE '\\'" else ""
        val args = (anyLike + listOfNotNull(must)).toTypedArray()
        val fetch = if (anyLike.size == 1) limit else limit * FILTER_OVERFETCH
        val sms = resolver.queryList(
            Sms.CONTENT_URI,
            arrayOf(
                Sms._ID,
                TextBasedSmsColumns.THREAD_ID,
                TextBasedSmsColumns.ADDRESS,
                TextBasedSmsColumns.BODY,
                TextBasedSmsColumns.DATE,
            ),
            "${clause(TextBasedSmsColumns.BODY)} AND " +
                "${TextBasedSmsColumns.TYPE} != ${TextBasedSmsColumns.MESSAGE_TYPE_DRAFT}",
            args,
            "${TextBasedSmsColumns.DATE} DESC LIMIT $fetch",
        ) {
            MessageHit(
                it.getLong(1),
                MessageKey(MessageKind.Sms, it.getLong(0)),
                it.getString(2).orEmpty(),
                it.getString(3).orEmpty(),
                it.getLong(4),
            )
        }.filter { accept(it.body) }
        // MMS text lives in its parts: find the parts, then their messages.
        val parts = resolver.queryList(
            MMS_PART,
            arrayOf(Mms.Part.MSG_ID, Mms.Part.TEXT),
            "${Mms.Part.CONTENT_TYPE} = 'text/plain' AND ${clause(Mms.Part.TEXT)}",
            args,
            "${Mms.Part._ID} DESC LIMIT $fetch",
        ) { it.getLong(0) to it.getString(1).orEmpty() }.filter { accept(it.second) }.take(limit).toMap()
        return (sms + mmsHits(parts)).sortedByDescending { it.dateMillis }.take(limit)
    }

    /** The newest MMS with a part of type [typeLike], whose text (if [text] is set) contains it. */
    private fun mediaHits(typeLike: String, text: String, limit: Int): List<MessageHit> {
        val ids = resolver.queryList(
            MMS_PART,
            arrayOf(Mms.Part.MSG_ID),
            "${Mms.Part.CONTENT_TYPE} LIKE ?",
            arrayOf(typeLike),
            "${Mms.Part._ID} DESC LIMIT ${limit * FILTER_OVERFETCH}",
        ) { it.getLong(0) }.distinct()
        if (ids.isEmpty()) return emptyList()
        val texts = mmsParts(ids.take(MAX_SQL_ARGS)).mapValues { (_, parts) ->
            parts.filter { it.isText }.joinToString("\n") { it.text.orEmpty() }.trim()
        }
        val wanted = ids.take(MAX_SQL_ARGS).filter {
            text.isEmpty() ||
                texts[it].orEmpty().contains(text, ignoreCase = true)
        }
        return mmsHits(wanted.associateWith { texts[it].orEmpty() }).sortedByDescending { it.dateMillis }.take(limit)
    }

    /** The MMS with these ids (to their text), as search hits. */
    private fun mmsHits(texts: Map<Long, String>): List<MessageHit> {
        if (texts.isEmpty()) return emptyList()
        return resolver.queryList(
            Mms.CONTENT_URI,
            arrayOf(Mms._ID, BaseMmsColumns.THREAD_ID, BaseMmsColumns.DATE, BaseMmsColumns.MESSAGE_BOX),
            "${Mms._ID} IN (${texts.keys.joinToString(",")}) AND " +
                "${BaseMmsColumns.MESSAGE_BOX} != ${BaseMmsColumns.MESSAGE_BOX_DRAFTS}",
        ) {
            val id = it.getLong(0)
            MessageHit(
                it.getLong(1),
                MessageKey(MessageKind.Mms, id),
                mmsAddress(id, incoming = it.getInt(3) == BaseMmsColumns.MESSAGE_BOX_INBOX),
                texts[id].orEmpty(),
                it.getLong(2) * 1000,
            )
        }
    }

    /** One number for either kind: an MMS's id is negated, as SMS and MMS ids overlap. */
    private fun MessageKey.deleteId(): Long = if (kind == MessageKind.Mms) -id else id

    /** The newest [limit] messages of a conversation, read once. */
    suspend fun recent(threadId: Long, limit: Int): List<Message> =
        withContext(Dispatchers.IO) { if (canRead()) readMessages(threadId, limit) else emptyList() }

    /** The conversation a stored SMS or MMS belongs to. */
    suspend fun threadOf(message: Uri): Long? = withContext(Dispatchers.IO) {
        resolver.queryList(message, arrayOf(TextBasedSmsColumns.THREAD_ID)) { it.getLong(0) }.firstOrNull()
    }

    private fun readConversations(): List<Conversation> {
        val threads = resolver.queryList(
            SIMPLE_THREADS,
            THREAD_PROJECTION,
            "${Threads.MESSAGE_COUNT} > 0",
            null,
            "${Threads.DATE} DESC",
        ) {
            ThreadRow(
                it.getLong(0),
                it.getLong(1),
                recipientIds(it.getString(2)),
                it.getString(3).orEmpty(),
                it.getInt(4) != 0,
                it.getInt(5) != 0,
                it.getInt(6) != 0,
            )
        }
        if (threads.isEmpty()) return emptyList()
        val addresses = canonicalAddresses(null)
        return threads.map { row ->
            Conversation(
                threadId = row.id,
                addresses = row.recipients.mapNotNull(addresses::get),
                snippet = row.snippet,
                dateMillis = row.date,
                unreadCount = if (row.read) 0 else null,
                hasError = row.error,
                hasAttachment = row.attachment,
            )
        }
    }

    private class ThreadRow(
        val id: Long,
        val date: Long,
        val recipients: List<Long>,
        val snippet: String,
        val error: Boolean,
        val attachment: Boolean,
        val read: Boolean,
    )

    private fun recipientIds(raw: String?): List<Long> = raw.orEmpty().split(' ').mapNotNull(String::toLongOrNull)

    /** Canonical address ids to the addresses they stand for; [ids] null reads them all. */
    private fun canonicalAddresses(ids: List<Long>?): Map<Long, String> {
        if (ids != null && ids.isEmpty()) return emptyMap()
        val selection = ids?.let { "_id IN (${it.joinToString(",")})" }
        return resolver.queryList(CANONICAL_ADDRESSES, arrayOf("_id", "address"), selection) {
            it.getLong(0) to it.getString(1).orEmpty()
        }.toMap()
    }

    /** Unread incoming messages per thread. */
    private fun unreadCounts(): Map<Long, Int> {
        val sms = resolver.queryList(
            Sms.CONTENT_URI,
            arrayOf(TextBasedSmsColumns.THREAD_ID),
            "${TextBasedSmsColumns.READ} = 0 AND " +
                "${TextBasedSmsColumns.TYPE} = ${TextBasedSmsColumns.MESSAGE_TYPE_INBOX}",
        ) { it.getLong(0) }
        val mms = resolver.queryList(
            Mms.CONTENT_URI,
            arrayOf(BaseMmsColumns.THREAD_ID),
            "${BaseMmsColumns.READ} = 0 AND ${BaseMmsColumns.MESSAGE_BOX} = ${BaseMmsColumns.MESSAGE_BOX_INBOX}",
        ) { it.getLong(0) }
        return (sms.asSequence() + mms.asSequence()).groupingBy { it }.eachCount()
    }

    private fun readMessages(threadId: Long, limit: Int): List<Message> {
        val args = arrayOf("$threadId")
        val sms = resolver.queryList(
            Sms.CONTENT_URI,
            SMS_PROJECTION,
            "${TextBasedSmsColumns.THREAD_ID} = ? AND " +
                "${TextBasedSmsColumns.TYPE} != ${TextBasedSmsColumns.MESSAGE_TYPE_DRAFT}",
            args,
            "${TextBasedSmsColumns.DATE} DESC LIMIT $limit",
        ) { it.toSms() }.filterNotNull()
        val mmsRows = resolver.queryList(
            Mms.CONTENT_URI,
            MMS_PROJECTION,
            "${BaseMmsColumns.THREAD_ID} = ? AND ${BaseMmsColumns.MESSAGE_BOX} != ${BaseMmsColumns.MESSAGE_BOX_DRAFTS}",
            args,
            "${BaseMmsColumns.DATE} DESC LIMIT $limit",
        ) { it.toMmsRow() }.filterNotNull()
        val parts = mmsParts(mmsRows.map { it.id })
        val mms = mmsRows.map { it.toMessage(threadId, parts[it.id].orEmpty()) }
        return (sms + mms).sortedByDescending { it.dateMillis }.take(limit).asReversed()
    }

    private fun Cursor.toSms(): Message? {
        val box = when (getInt(SMS_TYPE)) {
            TextBasedSmsColumns.MESSAGE_TYPE_INBOX -> MessageBox.Inbox
            TextBasedSmsColumns.MESSAGE_TYPE_SENT -> MessageBox.Sent
            TextBasedSmsColumns.MESSAGE_TYPE_OUTBOX -> MessageBox.Outbox
            TextBasedSmsColumns.MESSAGE_TYPE_QUEUED -> MessageBox.Queued
            TextBasedSmsColumns.MESSAGE_TYPE_FAILED -> MessageBox.Failed
            else -> return null
        }
        return Message(
            key = MessageKey(MessageKind.Sms, getLong(SMS_ID)),
            threadId = getLong(SMS_THREAD),
            box = box,
            address = getString(SMS_ADDRESS).orEmpty(),
            body = getString(SMS_BODY).orEmpty(),
            dateMillis = getLong(SMS_DATE),
            sentAtMillis = getLong(SMS_DATE_SENT).takeIf { it > 0 },
            isRead = getInt(SMS_READ) != 0,
            delivery = when (val status = getInt(SMS_STATUS)) {
                TextBasedSmsColumns.STATUS_NONE -> DeliveryState.None
                TextBasedSmsColumns.STATUS_COMPLETE -> DeliveryState.Delivered
                else -> if (status >= TextBasedSmsColumns.STATUS_FAILED) DeliveryState.Failed else DeliveryState.Pending
            },
            subscriptionId = getInt(SMS_SUB).takeIf { it >= 0 },
        )
    }

    private class MmsRow(
        val id: Long,
        val box: MessageBox,
        val date: Long,
        val dateSent: Long,
        val read: Boolean,
        val subId: Int?,
        val subject: String?,
        val notDownloaded: Boolean,
    )

    private fun Cursor.toMmsRow(): MmsRow? {
        val box = when (getInt(MMS_BOX)) {
            BaseMmsColumns.MESSAGE_BOX_INBOX -> MessageBox.Inbox
            BaseMmsColumns.MESSAGE_BOX_SENT -> MessageBox.Sent
            BaseMmsColumns.MESSAGE_BOX_OUTBOX -> MessageBox.Outbox
            BaseMmsColumns.MESSAGE_BOX_FAILED -> MessageBox.Failed
            else -> return null
        }
        return MmsRow(
            id = getLong(MMS_ID),
            box = box,
            date = getLong(MMS_DATE) * 1000,
            dateSent = getLong(MMS_DATE_SENT) * 1000,
            read = getInt(MMS_READ) != 0,
            subId = getInt(MMS_SUB).takeIf { it >= 0 },
            subject = MmsText.decode(getString(MMS_SUBJECT), getInt(MMS_SUBJECT_CHARSET))?.takeIf { it.isNotBlank() },
            notDownloaded = getInt(MMS_TYPE) == MESSAGE_TYPE_NOTIFICATION_IND,
        )
    }

    private fun MmsRow.toMessage(threadId: Long, parts: List<Part>): Message = Message(
        key = MessageKey(MessageKind.Mms, id),
        threadId = threadId,
        box = box,
        address = mmsAddress(id, incoming = box == MessageBox.Inbox),
        body = parts.filter { it.isText }.joinToString("\n") { it.text.orEmpty() }.trim(),
        dateMillis = date,
        sentAtMillis = dateSent.takeIf { it > 0 },
        isRead = read,
        delivery = DeliveryState.None,
        subscriptionId = subId,
        attachments = parts.filter { it.isMedia }.map {
            MessageAttachment(ContentUris.withAppendedId(MMS_PART, it.id).toString(), it.type, it.name)
        },
        subject = subject,
        awaitingDownload = notDownloaded,
    )

    private class Part(val id: Long, val messageId: Long, val type: String, val text: String?, val name: String?) {
        val isText get() = type == "text/plain"
        val isMedia get() = !isText && type != "application/smil"
    }

    private fun mmsParts(ids: List<Long>): Map<Long, List<Part>> {
        if (ids.isEmpty()) return emptyMap()
        return ids.chunked(MAX_SQL_ARGS).flatMap { chunk ->
            resolver.queryList(
                MMS_PART,
                arrayOf(
                    Mms.Part._ID,
                    Mms.Part.MSG_ID,
                    Mms.Part.CONTENT_TYPE,
                    Mms.Part.TEXT,
                    Mms.Part.NAME,
                    Mms.Part.FILENAME,
                    Mms.Part.CONTENT_LOCATION,
                ),
                "${Mms.Part.MSG_ID} IN (${chunk.joinToString(",")})",
                null,
                "${Mms.Part.SEQ} ASC",
            ) {
                val id = it.getLong(0)
                val type = it.getString(2).orEmpty().lowercase()
                // Big text parts are kept as a file rather than in the text column.
                val text = if (type == "text/plain") it.getString(3) ?: readPart(id) else null
                Part(id, it.getLong(1), type, text, it.getString(4) ?: it.getString(5) ?: it.getString(6))
            }
        }.groupBy { it.messageId }
    }

    private fun readPart(id: Long): String? = runCatching {
        resolver.openInputStream(ContentUris.withAppendedId(MMS_PART, id))?.use { it.readBytes().decodeToString() }
    }.getOrNull()

    /** The sender of an incoming MMS, or everyone it went to for a sent one; neither changes once stored. */
    private fun mmsAddress(id: Long, incoming: Boolean): String {
        mmsSenders.get(id)?.let { return it }
        val rows = resolver.queryList(
            "content://mms/$id/addr".toUri(),
            arrayOf(Mms.Addr.ADDRESS, Mms.Addr.TYPE),
        ) { it.getString(0).orEmpty() to it.getInt(1) }
        val found = if (incoming) {
            rows.firstOrNull { it.second == ADDR_FROM }?.first.orEmpty()
        } else {
            rows.filter { it.second == ADDR_TO || it.second == ADDR_CC }.joinToString(",") { it.first }
        }
        if (found.isNotEmpty()) mmsSenders.put(id, found)
        return found
    }

    private fun canRead() = context.isGranted(Manifest.permission.READ_SMS)

    /** A write the provider refused (Parlo is not the default SMS app) changes nothing; it is not an error. */
    private inline fun write(block: () -> Unit) {
        try {
            block()
        } catch (e: SecurityException) {
            Log.w(TAG, "Message store refused a change", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Message store refused a change", e)
        }
    }

    private companion object {
        const val TAG = "MessagesRepository"
        const val SHARE_KEEP_ALIVE_MS = 5_000L
        const val MAX_SQL_ARGS = 500
        const val MIN_SEARCH_LENGTH = 2
        const val FILTER_OVERFETCH = 4
        const val DAY_MILLIS = 24 * 60 * 60 * 1000L
        const val MMS_SENDER_CACHE = 512

        /** PduHeaders values: m-notification-ind, and the From, To and Cc address types. */
        const val MESSAGE_TYPE_NOTIFICATION_IND = 0x82
        const val ADDR_FROM = 0x89
        const val ADDR_TO = 0x97
        const val ADDR_CC = 0x82

        val SIMPLE_THREADS: Uri = Threads.CONTENT_URI.buildUpon().appendQueryParameter("simple", "true").build()
        val CANONICAL_ADDRESSES: Uri = "content://mms-sms/canonical-addresses".toUri()
        val MMS_PART: Uri = "content://mms/part".toUri()
        val WATCHED = arrayOf(Sms.CONTENT_URI, Mms.CONTENT_URI, MmsSms.CONTENT_URI)

        val THREAD_PROJECTION = arrayOf(
            Threads._ID,
            Threads.DATE,
            Threads.RECIPIENT_IDS,
            Threads.SNIPPET,
            Threads.ERROR,
            Threads.HAS_ATTACHMENT,
            Threads.READ,
        )

        val SMS_PROJECTION = arrayOf(
            Sms._ID,
            TextBasedSmsColumns.THREAD_ID,
            TextBasedSmsColumns.ADDRESS,
            TextBasedSmsColumns.BODY,
            TextBasedSmsColumns.DATE,
            TextBasedSmsColumns.DATE_SENT,
            TextBasedSmsColumns.TYPE,
            TextBasedSmsColumns.READ,
            TextBasedSmsColumns.STATUS,
            TextBasedSmsColumns.SUBSCRIPTION_ID,
        )
        const val SMS_ID = 0
        const val SMS_THREAD = 1
        const val SMS_ADDRESS = 2
        const val SMS_BODY = 3
        const val SMS_DATE = 4
        const val SMS_DATE_SENT = 5
        const val SMS_TYPE = 6
        const val SMS_READ = 7
        const val SMS_STATUS = 8
        const val SMS_SUB = 9

        val MMS_PROJECTION = arrayOf(
            Mms._ID,
            BaseMmsColumns.MESSAGE_BOX,
            BaseMmsColumns.DATE,
            BaseMmsColumns.DATE_SENT,
            BaseMmsColumns.READ,
            BaseMmsColumns.SUBSCRIPTION_ID,
            BaseMmsColumns.SUBJECT,
            BaseMmsColumns.SUBJECT_CHARSET,
            BaseMmsColumns.MESSAGE_TYPE,
        )
        const val MMS_ID = 0
        const val MMS_BOX = 1
        const val MMS_DATE = 2
        const val MMS_DATE_SENT = 3
        const val MMS_READ = 4
        const val MMS_SUB = 5
        const val MMS_SUBJECT = 6
        const val MMS_SUBJECT_CHARSET = 7
        const val MMS_TYPE = 8
    }
}

internal fun List<Conversation>.withUnreadCounts(counts: Map<Long, Int>) = map { row ->
    val count = counts[row.threadId] ?: 0
    if (row.unreadCount == count) row else row.copy(unreadCount = count)
}
