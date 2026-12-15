package io.github.alokdebnath.parlo.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * What Parlo adds to a conversation of the system's message store, which has no room for it:
 * pinned, archived, muted. A conversation with nothing set has no row.
 */
@Entity(tableName = "conversation_meta")
data class ConversationMetaEntity(
    @PrimaryKey @ColumnInfo(name = "thread_id") val threadId: Long,
    /** When it was pinned, in epoch millis; pinned conversations sort by it. Null when not pinned. */
    @ColumnInfo(name = "pinned_at") val pinnedAtMillis: Long? = null,
    @ColumnInfo(name = "archived") val archived: Boolean = false,
    /** Notifications are off until this time (epoch millis); Long.MAX_VALUE for always. Null when not muted. */
    @ColumnInfo(name = "muted_until") val mutedUntilMillis: Long? = null,
    /** When it went to the trash (epoch millis); it is deleted for good 30 days later. Null when not in the trash. */
    @ColumnInfo(name = "trashed_at") val trashedAtMillis: Long? = null,
)

/** Text typed in a conversation and not sent yet. */
@Entity(tableName = "message_drafts")
data class MessageDraftEntity(
    @PrimaryKey @ColumnInfo(name = "thread_id") val threadId: Long,
    @ColumnInfo(name = "text") val text: String,
    @ColumnInfo(name = "saved_at") val savedAtMillis: Long,
)

/** A message waiting to be sent at a chosen time. */
@Entity(tableName = "scheduled_messages", indices = [Index("thread_id"), Index("send_at")])
data class ScheduledMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "thread_id") val threadId: Long,
    /** The people it goes to, separated by [SEPARATOR]. */
    @ColumnInfo(name = "addresses") val addresses: String,
    @ColumnInfo(name = "text") val text: String,
    /** Attachment content URIs (copied into the app's own storage), separated by [SEPARATOR]; empty for none. */
    @ColumnInfo(name = "attachments") val attachments: String,
    @ColumnInfo(name = "subscription_id") val subscriptionId: Int?,
    @ColumnInfo(name = "send_at") val sendAtMillis: Long,
) {
    companion object {
        const val SEPARATOR = "\n"
    }
}

/** A rule that keeps unwanted messages out of sight: a word, a pattern, or a sender. */
@Entity(tableName = "message_block_rules")
data class MessageBlockRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** "keyword", "regex" or "sender". */
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "pattern") val pattern: String,
    @ColumnInfo(name = "created_at") val createdAtMillis: Long,
)
