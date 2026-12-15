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
    /** The user said it isn't spam: no scam warning, and never filed as likely spam. */
    @ColumnInfo(name = "not_spam", defaultValue = "0") val notSpam: Boolean = false,
    /** The chat's bubble colour, as an index into the app's chat themes; null for the default. */
    @ColumnInfo(name = "theme") val theme: Int? = null,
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
    /** Held for a few seconds after Send so it can be taken back, rather than scheduled by the user. */
    @ColumnInfo(name = "held", defaultValue = "0") val held: Boolean = false,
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

/** A message the user starred, with enough of it kept to list it without reading the store. */
@Entity(tableName = "starred_messages", primaryKeys = ["kind", "message_id"], indices = [Index("thread_id")])
data class StarredMessageEntity(
    /** "sms" or "mms": the two kinds count their ids separately. */
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "message_id") val messageId: Long,
    @ColumnInfo(name = "thread_id") val threadId: Long,
    @ColumnInfo(name = "address") val address: String,
    @ColumnInfo(name = "body") val body: String,
    @ColumnInfo(name = "date") val dateMillis: Long,
    @ColumnInfo(name = "starred_at") val starredAtMillis: Long,
)

/** A ready-made reply offered above the keyboard. */
@Entity(tableName = "quick_replies")
data class QuickReplyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "text") val text: String,
    @ColumnInfo(name = "position") val position: Int,
)

/** A reminder for a bill or due date found in a message. */
@Entity(tableName = "message_reminders", indices = [Index("remind_at")])
data class MessageReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "thread_id") val threadId: Long,
    /** What it is about, as shown in the notification. */
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "detail") val detail: String,
    @ColumnInfo(name = "remind_at") val remindAtMillis: Long,
)
