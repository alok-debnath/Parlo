package io.github.alokdebnath.parlo.core.model

/** One conversation: a thread in the system's message store, with everyone in it. */
data class Conversation(
    val threadId: Long,
    /** The other people's numbers (or a business sender's name), in the order the store keeps them. */
    val addresses: List<String>,
    /** The newest message's text, or its subject or an attachment's name for an MMS. */
    val snippet: String,
    val dateMillis: Long,
    /** Null when the thread is unread and its exact count is still being fetched. */
    val unreadCount: Int?,
    /** The newest outgoing message failed to send. */
    val hasError: Boolean,
    val hasAttachment: Boolean,
    /** Kept at the top of the list. */
    val pinned: Boolean = false,
    /** Moved out of the main list into Archived. */
    val archived: Boolean = false,
    /** New messages arrive without a notification. */
    val muted: Boolean = false,
    /** Text typed and not sent yet. */
    val draft: String? = null,
    /** When it went to the trash, in epoch millis; null when it isn't there. */
    val trashedAtMillis: Long? = null,
    /** The user said it isn't spam, so it never gets a scam warning. */
    val notSpam: Boolean = false,
    /** The chat theme chosen for it (an index into the chat themes); null for the default. */
    val theme: Int? = null,
) {
    val isGroup: Boolean get() = addresses.size > 1
    val unread: Boolean get() = unreadCount != 0
}

/** A message found by a search through every conversation. */
data class MessageHit(
    val threadId: Long,
    val key: MessageKey,
    val address: String,
    val body: String,
    val dateMillis: Long,
)

enum class MessageKind { Sms, Mms }

/** Identifies a message: SMS and MMS ids are counted separately, so the kind is part of the key. */
data class MessageKey(val kind: MessageKind, val id: Long)

/** Where a message sits in the store. Drafts are not listed. */
enum class MessageBox { Inbox, Sent, Outbox, Queued, Failed }

/** What the network said about a sent message's delivery. */
enum class DeliveryState { None, Pending, Delivered, Failed }

/** A file sent with an MMS. [uri] is a content URI the app can read. */
data class MessageAttachment(val uri: String, val mimeType: String, val name: String?)

data class Message(
    val key: MessageKey,
    val threadId: Long,
    val box: MessageBox,
    /** Who sent it for an incoming message; for an outgoing one, who it went to. */
    val address: String,
    val body: String,
    /** When it was received, or when it was sent for an outgoing message. */
    val dateMillis: Long,
    /** When the sender's network sent it, for an incoming message; null when unknown. */
    val sentAtMillis: Long?,
    val isRead: Boolean,
    val delivery: DeliveryState,
    /** The SIM it came in on or went out from; null on a single-SIM phone or when unknown. */
    val subscriptionId: Int?,
    val attachments: List<MessageAttachment> = emptyList(),
    val subject: String? = null,
    /** An MMS that is announced but not downloaded yet. */
    val awaitingDownload: Boolean = false,
) {
    val isIncoming: Boolean get() = box == MessageBox.Inbox
    val isSending: Boolean get() = box == MessageBox.Outbox || box == MessageBox.Queued
    val failed: Boolean get() = box == MessageBox.Failed || delivery == DeliveryState.Failed
}
