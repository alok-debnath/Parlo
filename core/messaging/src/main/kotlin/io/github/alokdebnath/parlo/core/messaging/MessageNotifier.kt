package io.github.alokdebnath.parlo.core.messaging

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.LocusIdCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.messaging.insight.MessageCategory
import io.github.alokdebnath.parlo.core.messaging.insight.Sender
import io.github.alokdebnath.parlo.core.messaging.insight.categorize
import io.github.alokdebnath.parlo.core.messaging.insight.findOneTimeCode
import io.github.alokdebnath.parlo.core.messaging.insight.parseSender
import io.github.alokdebnath.parlo.core.messaging.insight.spamVerdict
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.Message
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Message notifications: one per conversation, in Android's conversation style, with Reply and
 * Mark as read and Remind in 1 hr. Each conversation also gets a sharing shortcut, which is what lets Android show it
 * in the Conversations section and let the user make it a priority conversation.
 */
@Singleton
internal class MessageNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val messages: TelephonyMessagesRepository,
    private val callers: CallerInfoRepository,
    private val active: ActiveConversation,
    private val settings: SettingsRepository,
) {
    private val channelCreated = AtomicBoolean(false)

    /** A message arrived: shows or updates its conversation's notification. */
    suspend fun notifyIncoming(message: Uri) {
        val threadId = messages.threadOf(message) ?: return
        // A new message brings its conversation back from Archived or the trash.
        messages.restoreConversations(listOf(threadId))
        messages.setArchived(listOf(threadId), false)
        if (active.isOpen(threadId)) {
            messages.markRead(threadId)
            return
        }
        if (messages.isMuted(threadId)) return
        show(threadId)
    }

    /** Re-reads a conversation's unread messages and shows them, or clears the notification when none are left. */
    private suspend fun show(threadId: Long) {
        val unread = messages.recent(threadId, RECENT_LOOKBACK).filter {
            it.isIncoming && !it.isRead
        }.takeLast(MAX_SHOWN)
        if (unread.isEmpty() || !canNotify()) {
            cancel(threadId)
            return
        }
        val addresses = messages.addressesOf(threadId).ifEmpty { unread.map { it.address }.distinct() }
        val people = addresses.associateWith { callers.lookup(it) }
        val group = addresses.size > 1
        val title = people.values.joinToString(", ") { it.displayName() }
        val me = Person.Builder().setName(context.getString(R.string.core_messaging_you)).setKey(SELF_KEY).build()
        val style = NotificationCompat.MessagingStyle(me).setGroupConversation(group)
        if (group) style.setConversationTitle(title)
        val senders = HashMap<String, Person>()
        unread.forEach { message ->
            val sender = senders.getOrPut(message.address) {
                person(people[message.address] ?: callers.lookup(message.address))
            }
            style.addMessage(previewText(message), message.dateMillis, sender)
        }
        val shortcutId = pushShortcut(threadId, title, senders.values.firstOrNull() ?: me, group)
        val latest = unread.last()
        val fromContact = people.values.any { it.contactId != null }
        val channel = channelFor(latest.address, latest.body, fromContact, group)
        val code = findOneTimeCode(latest.body)?.takeIf { settings.messagingSettings.first().copyCodes }
        val notification = NotificationCompat.Builder(context, channel(channel))
            .setSmallIcon(R.drawable.core_messaging_ic_notification)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setShortcutId(shortcutId)
            .setLocusId(LocusIdCompat(shortcutId))
            .setContentIntent(openConversation(threadId))
            .setAutoCancel(true)
            .setNumber(unread.size)
            .setWhen(unread.last().dateMillis)
            // Android shows three actions. A code's Copy takes the place of Reply; Mark as read and
            // Remind in 1 hr stay either way.
            .apply {
                if (code != null) {
                    addAction(copyCodeAction(threadId, code))
                } else if (addresses.all(::canReplyTo)) {
                    addAction(replyAction(threadId))
                }
            }
            .addAction(markReadAction(threadId))
            .addAction(remindAction(threadId, title, previewText(latest)))
            .build()
        post(MessageNotifications.TAG_MESSAGE, threadId, notification)
    }

    fun cancel(threadId: Long) = MessageNotifications.cancel(context, threadId)

    /** An outgoing message could not be sent. */
    suspend fun notifySendFailed(message: Uri) {
        val threadId = messages.threadOf(message) ?: return
        if (active.isOpen(threadId) || !canNotify()) return
        val names = messages.addressesOf(threadId).map { callers.lookup(it).displayName() }
        val notification = NotificationCompat.Builder(context, channel(MessageNotifications.CHANNEL))
            .setSmallIcon(R.drawable.core_messaging_ic_notification)
            .setContentTitle(context.getString(R.string.core_messaging_not_sent))
            .setContentText(context.getString(R.string.core_messaging_not_sent_to, names.joinToString(", ")))
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setContentIntent(openConversation(threadId))
            .setAutoCancel(true)
            .build()
        post(MessageNotifications.TAG_FAILED, threadId, notification)
    }

    /** Whether a notification can be shown right now. */
    fun canShowNotifications(): Boolean = canNotify()

    /** A reminder set from a message is due. */
    fun notifyReminder(reminder: MessageReminder) {
        if (!canNotify()) return
        val channel = MessageNotifications.CHANNEL_REMINDERS.also {
            if (channelCreated.compareAndSet(false, true)) MessageNotifications.createChannel(context)
        }
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.core_messaging_ic_notification)
            .setContentTitle(reminder.title)
            .setContentText(reminder.detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.detail))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openConversation(reminder.threadId))
            .setAutoCancel(true)
            .build()
        post(MessageNotifications.TAG_REMINDER, reminder.id, notification)
    }

    /**
     * A flash (class 0) message: meant to show at once rather than wait in an inbox. It is kept like
     * any other, and shown in full, at the top, straight away.
     */
    suspend fun notifyFlash(message: Uri, sender: String, text: String) {
        val threadId = messages.threadOf(message) ?: return
        // A muted conversation, or one that reads like spam, gets the ordinary (quiet) treatment.
        val from = callers.lookup(sender)
        if (messages.isMuted(threadId) || spamVerdict(sender, text, from.contactId != null).likelySpam) {
            notifyIncoming(message)
            return
        }
        messages.restoreConversations(listOf(threadId))
        messages.setArchived(listOf(threadId), false)
        if (!canNotify()) return
        val notification = NotificationCompat.Builder(context, channel(MessageNotifications.CHANNEL))
            .setSmallIcon(R.drawable.core_messaging_ic_notification)
            .setContentTitle(
                context.getString(R.string.core_messaging_flash) + " · " + from.displayName(),
            )
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setContentIntent(openConversation(threadId))
            .setAutoCancel(true)
            .build()
        post(MessageNotifications.TAG_MESSAGE, threadId, notification)
    }

    /** A scheduled message couldn't be sent; its text waits as the conversation's draft. */
    suspend fun notifyScheduledFailed(threadId: Long) {
        if (!canNotify()) return
        val names = messages.addressesOf(threadId).map { callers.lookup(it).displayName() }
        val notification = NotificationCompat.Builder(context, channel(MessageNotifications.CHANNEL))
            .setSmallIcon(R.drawable.core_messaging_ic_notification)
            .setContentTitle(context.getString(R.string.core_messaging_scheduled_not_sent))
            .setContentText(context.getString(R.string.core_messaging_scheduled_not_sent_to, names.joinToString(", ")))
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setContentIntent(openConversation(threadId))
            .setAutoCancel(true)
            .build()
        post(MessageNotifications.TAG_FAILED, threadId, notification)
    }

    private fun previewText(message: Message): CharSequence = when {
        message.body.isNotBlank() -> message.body
        message.awaitingDownload -> context.getString(R.string.core_messaging_mms_waiting)
        message.attachments.any { it.mimeType.startsWith("image/") } -> context.getString(R.string.core_messaging_photo)
        message.attachments.any { it.mimeType.startsWith("video/") } -> context.getString(R.string.core_messaging_video)
        message.attachments.any { it.mimeType.startsWith("audio/") } -> context.getString(R.string.core_messaging_audio)
        message.attachments.isNotEmpty() -> context.getString(R.string.core_messaging_attachment)
        else -> message.subject.orEmpty()
    }

    private fun CallerInfo.displayName(): String = name ?: number

    private fun person(info: CallerInfo): Person = Person.Builder()
        .setName(info.displayName())
        .setKey(info.number)
        .apply { info.contactId?.let { setUri("tel:${info.number}") } }
        .apply { info.photoUri?.let(::loadPhoto)?.let { setIcon(IconCompat.createWithBitmap(it)) } }
        .build()

    /** A contact photo no bigger than a notification shows it: full-size ones would bloat the notification. */
    private fun loadPhoto(uri: String): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri.toUri())?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= PHOTO_SIZE) sample *= 2
        context.contentResolver.openInputStream(uri.toUri())?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }.getOrNull()

    /** A long-lived shortcut for the conversation: required for the conversation notification features. */
    private fun pushShortcut(threadId: Long, title: String, person: Person, group: Boolean): String {
        val id = MessageNotifications.shortcutId(threadId)
        val shortcut = ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(title.ifBlank { context.getString(R.string.core_messaging_conversation) })
            .setLongLived(true)
            .setLocusId(LocusIdCompat(id))
            .setIntent(MessagingLaunch.conversation(context, threadId))
            .apply { if (!group) setPerson(person) }
            .apply { person.icon?.let(::setIcon) }
            .build()
        runCatching { ShortcutManagerCompat.pushDynamicShortcut(context, shortcut) }
            .onFailure { Log.w(TAG, "Could not publish the conversation shortcut", it) }
        return id
    }

    private fun openConversation(threadId: Long): PendingIntent = PendingIntent.getActivity(
        context,
        threadId.toInt(),
        MessagingLaunch.conversation(context, threadId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun replyAction(threadId: Long): NotificationCompat.Action {
        val input = RemoteInput.Builder(MessageActionReceiver.KEY_REPLY)
            .setLabel(context.getString(R.string.core_messaging_reply_hint))
            .build()
        // Mutable: the system adds the typed reply to it.
        val intent = PendingIntent.getBroadcast(
            context,
            threadId.toInt(),
            actionIntent(MessageActionReceiver.ACTION_REPLY, threadId),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Action.Builder(
            R.drawable.core_messaging_ic_notification,
            context.getString(R.string.core_messaging_reply),
            intent,
        )
            .addRemoteInput(input)
            .setAllowGeneratedReplies(true)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()
    }

    private fun markReadAction(threadId: Long): NotificationCompat.Action {
        val intent = PendingIntent.getBroadcast(
            context,
            threadId.toInt(),
            actionIntent(MessageActionReceiver.ACTION_MARK_READ, threadId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Action.Builder(
            R.drawable.core_messaging_ic_notification,
            context.getString(R.string.core_messaging_mark_read),
            intent,
        )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()
    }

    private fun remindAction(threadId: Long, title: String, snippet: CharSequence): NotificationCompat.Action {
        val intent = PendingIntent.getBroadcast(
            context,
            threadId.toInt(),
            Intent(context, RemindLaterReceiver::class.java)
                .setAction(RemindLaterReceiver.ACTION_REMIND_LATER)
                .putExtra(MessagingLaunch.EXTRA_THREAD_ID, threadId)
                .putExtra(RemindLaterReceiver.EXTRA_TITLE, title)
                .putExtra(RemindLaterReceiver.EXTRA_DETAIL, snippet.take(RemindLaterReceiver.MAX_DETAIL).toString()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Action.Builder(
            R.drawable.core_messaging_ic_notification,
            context.getString(R.string.core_messaging_remind_later),
            intent,
        ).setShowsUserInterface(false).build()
    }

    private fun actionIntent(action: String, threadId: Long) = Intent(context, MessageActionReceiver::class.java)
        .setAction(action)
        .putExtra(MessagingLaunch.EXTRA_THREAD_ID, threadId)

    private fun post(tag: String, threadId: Long, notification: android.app.Notification) {
        try {
            NotificationManagerCompat.from(context).notify(tag, threadId.toInt(), notification)
        } catch (e: SecurityException) {
            // Notifications were switched off between the check and the post.
            Log.w(TAG, "Notification not shown", e)
        }
    }

    /** Before Android 13 notifications need no permission; from 13 on, this is false until it is granted. */
    private fun canNotify(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun channel(id: String): String {
        if (channelCreated.compareAndSet(false, true)) MessageNotifications.createChannel(context)
        return id
    }

    /**
     * Which channel a message notifies on: people and codes alert; bank and service updates are
     * quieter; offers and likely spam are silent.
     */
    private fun channelFor(address: String, body: String, fromContact: Boolean, group: Boolean): String = when {
        group || fromContact -> MessageNotifications.CHANNEL

        spamVerdict(address, body, fromContact).likelySpam -> MessageNotifications.CHANNEL_OFFERS

        else -> when (categorize(address, body, fromContact)) {
            MessageCategory.Personal, MessageCategory.OneTimeCode -> MessageNotifications.CHANNEL
            MessageCategory.Transaction, MessageCategory.Update -> MessageNotifications.CHANNEL_UPDATES
            MessageCategory.Promotion -> MessageNotifications.CHANNEL_OFFERS
        }
    }

    /** Business senders take no replies, so their notifications offer none. */
    private fun canReplyTo(address: String): Boolean = parseSender(address) !is Sender.Business

    private fun copyCodeAction(threadId: Long, code: String): NotificationCompat.Action {
        val intent = PendingIntent.getBroadcast(
            context,
            threadId.toInt(),
            actionIntent(
                MessageActionReceiver.ACTION_COPY_CODE,
                threadId,
            ).putExtra(MessageActionReceiver.EXTRA_CODE, code),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Action.Builder(
            R.drawable.core_messaging_ic_notification,
            context.getString(R.string.core_messaging_copy_code, code),
            intent,
        ).setShowsUserInterface(false).build()
    }

    private companion object {
        const val TAG = "MessageNotifier"
        const val PHOTO_SIZE = 192
        const val SELF_KEY = "self"
        const val RECENT_LOOKBACK = 40
        const val MAX_SHOWN = 8
    }
}
