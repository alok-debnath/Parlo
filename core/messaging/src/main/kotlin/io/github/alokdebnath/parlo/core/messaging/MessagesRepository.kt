package io.github.alokdebnath.parlo.core.messaging

import io.github.alokdebnath.parlo.core.model.Conversation
import io.github.alokdebnath.parlo.core.model.Message
import io.github.alokdebnath.parlo.core.model.MessageHit
import io.github.alokdebnath.parlo.core.model.MessageKey
import kotlinx.coroutines.flow.Flow

/**
 * The phone's SMS and MMS store, as conversations and their messages, with what Parlo adds to them:
 * pinned, archived, muted, drafts and the trash.
 */
interface MessagesRepository {
    /**
     * Every conversation with at least one message and not in the trash: pinned first, then newest
     * first. Archived ones are included, marked. Null without permission to read messages.
     */
    fun observeConversations(): Flow<List<Conversation>?>

    /** The conversations in the trash, most recently trashed first. Null without read permission. */
    fun observeTrash(): Flow<List<Conversation>?>

    /** The newest [limit] messages of a conversation, oldest first, as a chat shows them. */
    fun observeMessages(threadId: Long, limit: Int = DEFAULT_PAGE): Flow<List<Message>>

    /** Messages whose text contains [query], newest first, from every conversation. */
    suspend fun search(query: String, limit: Int = SEARCH_LIMIT): List<MessageHit>

    /**
     * Messages of one [filter] kind, newest first, from every conversation; a non-blank [query] narrows
     * them to those whose text contains it.
     */
    suspend fun searchBy(filter: MessageFilter, query: String = "", limit: Int = SEARCH_LIMIT): List<MessageHit>

    /** The conversation with exactly these people, created if there is none yet. */
    suspend fun threadIdFor(addresses: Collection<String>): Long

    /** The people in a conversation, read straight from the store. */
    suspend fun addressesOf(threadId: Long): List<String>

    /** Marks every message in the conversation read and seen. */
    suspend fun markRead(threadId: Long)

    suspend fun setPinned(threadIds: Collection<Long>, pinned: Boolean)

    suspend fun setArchived(threadIds: Collection<Long>, archived: Boolean)

    /** Silences a conversation's notifications until [untilMillis] (Long.MAX_VALUE: for good); null unmutes. */
    suspend fun setMuted(threadId: Long, untilMillis: Long?)

    /** Marks a conversation as not spam (or takes the mark back): no scam warning, never filed as likely spam. */
    suspend fun setNotSpam(threadId: Long, notSpam: Boolean)

    /** Sets a conversation's chat theme (an index into the chat themes); null for the default. */
    suspend fun setTheme(threadId: Long, theme: Int?)

    /** Whether a conversation is muted right now. */
    suspend fun isMuted(threadId: Long): Boolean

    /** Moves conversations to the trash; they are deleted for good after [TRASH_DAYS] days. */
    suspend fun trashConversations(threadIds: Collection<Long>)

    /** Takes conversations back out of the trash. */
    suspend fun restoreConversations(threadIds: Collection<Long>)

    /** Deletes conversations and every message in them now; no undo. */
    suspend fun deleteForever(threadIds: Collection<Long>)

    /** Deletes what has been in the trash longer than [TRASH_DAYS] days. */
    suspend fun emptyOldTrash()

    /** Hides the messages at once and deletes them a few seconds later, unless [undoDeleteMessages] comes first. */
    fun deleteMessages(keys: Collection<MessageKey>)

    /** Brings back the last batch [deleteMessages] hid. */
    fun undoDeleteMessages()

    suspend fun draft(threadId: Long): String?

    /** Keeps [text] as the conversation's draft; blank text removes it. */
    suspend fun saveDraft(threadId: Long, text: String)

    companion object {
        const val DEFAULT_PAGE = 400
        const val SEARCH_LIMIT = 60
        const val TRASH_DAYS = 30
    }
}
