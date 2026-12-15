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
import io.github.alokdebnath.parlo.core.database.model.ScheduledMessageEntity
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
}
