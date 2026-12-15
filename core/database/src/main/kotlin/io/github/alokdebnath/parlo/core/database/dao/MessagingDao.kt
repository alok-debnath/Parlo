package io.github.alokdebnath.parlo.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import io.github.alokdebnath.parlo.core.database.model.ConversationMetaEntity
import io.github.alokdebnath.parlo.core.database.model.MessageBlockRuleEntity
import io.github.alokdebnath.parlo.core.database.model.MessageDraftEntity
import io.github.alokdebnath.parlo.core.database.model.MessageReminderEntity
import io.github.alokdebnath.parlo.core.database.model.QuickReplyEntity
import io.github.alokdebnath.parlo.core.database.model.ScheduledMessageEntity
import io.github.alokdebnath.parlo.core.database.model.StarredMessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class MessagingDao {
    // Conversations

    @Query("SELECT * FROM conversation_meta")
    abstract fun observeMeta(): Flow<List<ConversationMetaEntity>>

    @Query("SELECT * FROM conversation_meta WHERE thread_id = :threadId")
    abstract suspend fun meta(threadId: Long): ConversationMetaEntity?

    @Upsert
    abstract suspend fun upsertMeta(meta: ConversationMetaEntity)

    /** Changes one conversation's row with [change], creating it if needed; a row back at its defaults goes. */
    @Transaction
    open suspend fun updateMeta(threadId: Long, change: (ConversationMetaEntity) -> ConversationMetaEntity) {
        val next = change(meta(threadId) ?: ConversationMetaEntity(threadId))
        if (next == ConversationMetaEntity(threadId)) deleteMeta(listOf(threadId)) else upsertMeta(next)
    }

    @Query("DELETE FROM conversation_meta WHERE thread_id IN (:threadIds)")
    abstract suspend fun deleteMeta(threadIds: List<Long>)

    @Query("SELECT thread_id FROM conversation_meta WHERE trashed_at IS NOT NULL AND trashed_at < :before")
    abstract suspend fun trashedBefore(before: Long): List<Long>

    // Drafts

    @Query("SELECT * FROM message_drafts")
    abstract fun observeDrafts(): Flow<List<MessageDraftEntity>>

    @Query("SELECT * FROM message_drafts WHERE thread_id = :threadId")
    abstract suspend fun draft(threadId: Long): MessageDraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun saveDraft(draft: MessageDraftEntity)

    @Query("DELETE FROM message_drafts WHERE thread_id = :threadId")
    abstract suspend fun deleteDraft(threadId: Long)

    // Scheduled

    @Query("SELECT * FROM scheduled_messages ORDER BY send_at")
    abstract fun observeScheduled(): Flow<List<ScheduledMessageEntity>>

    @Query("SELECT * FROM scheduled_messages ORDER BY send_at")
    abstract suspend fun scheduled(): List<ScheduledMessageEntity>

    @Query("SELECT * FROM scheduled_messages WHERE id = :id")
    abstract suspend fun scheduled(id: Long): ScheduledMessageEntity?

    @Insert
    abstract suspend fun insertScheduled(message: ScheduledMessageEntity): Long

    /** Removes a scheduled message; 1 if this call removed it, 0 if it was gone already. */
    @Query("DELETE FROM scheduled_messages WHERE id = :id")
    abstract suspend fun deleteScheduled(id: Long): Int

    // Block rules

    @Query("SELECT * FROM message_block_rules ORDER BY created_at")
    abstract fun observeBlockRules(): Flow<List<MessageBlockRuleEntity>>

    @Query("SELECT * FROM message_block_rules")
    abstract suspend fun blockRules(): List<MessageBlockRuleEntity>

    @Insert
    abstract suspend fun insertBlockRule(rule: MessageBlockRuleEntity): Long

    @Query("DELETE FROM message_block_rules WHERE id = :id")
    abstract suspend fun deleteBlockRule(id: Long)

    // Starred

    @Query("SELECT * FROM starred_messages ORDER BY starred_at DESC")
    abstract fun observeStarred(): Flow<List<StarredMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun star(message: StarredMessageEntity)

    @Query("DELETE FROM starred_messages WHERE kind = :kind AND message_id = :messageId")
    abstract suspend fun unstar(kind: String, messageId: Long)

    @Query("SELECT message_id FROM starred_messages WHERE kind = 'sms'")
    abstract suspend fun starredSmsIds(): List<Long>

    @Query("DELETE FROM starred_messages WHERE thread_id IN (:threadIds)")
    abstract suspend fun unstarThreads(threadIds: List<Long>)

    // Quick replies

    @Query("SELECT * FROM quick_replies ORDER BY position, id")
    abstract fun observeQuickReplies(): Flow<List<QuickReplyEntity>>

    @Query("SELECT * FROM quick_replies")
    abstract suspend fun quickReplies(): List<QuickReplyEntity>

    @Query("SELECT COUNT(*) FROM quick_replies")
    abstract suspend fun quickReplyCount(): Int

    @Insert
    abstract suspend fun insertQuickReply(reply: QuickReplyEntity): Long

    @Insert
    abstract suspend fun insertQuickReplies(replies: List<QuickReplyEntity>)

    @Query("DELETE FROM quick_replies WHERE id = :id")
    abstract suspend fun deleteQuickReply(id: Long)

    // Reminders

    @Query("SELECT * FROM message_reminders ORDER BY remind_at")
    abstract fun observeReminders(): Flow<List<MessageReminderEntity>>

    @Query("SELECT * FROM message_reminders ORDER BY remind_at")
    abstract suspend fun reminders(): List<MessageReminderEntity>

    @Query("SELECT * FROM message_reminders WHERE id = :id")
    abstract suspend fun reminder(id: Long): MessageReminderEntity?

    @Insert
    abstract suspend fun insertReminder(reminder: MessageReminderEntity): Long

    @Query("DELETE FROM message_reminders WHERE id = :id")
    abstract suspend fun deleteReminder(id: Long): Int
}
