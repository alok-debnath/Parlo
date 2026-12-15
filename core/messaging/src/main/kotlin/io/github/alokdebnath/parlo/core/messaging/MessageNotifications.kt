package io.github.alokdebnath.parlo.core.messaging

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.pm.ShortcutManagerCompat

/** The notification channel for messages, and the per-conversation notifications and shortcuts. */
object MessageNotifications {
    internal const val CHANNEL = "messages"
    internal const val CHANNEL_UPDATES = "messages_updates"
    internal const val CHANNEL_OFFERS = "messages_offers"
    internal const val CHANNEL_REMINDERS = "messages_reminders"
    internal const val TAG_REMINDER = "message_reminder"
    internal const val TAG_MESSAGE = "message"
    internal const val TAG_FAILED = "message_failed"

    /**
     * Creates the channels, so they show in the app's notification settings before the first
     * message: people and one-time codes alert; bank and service updates are quieter; offers and
     * likely spam don't make a sound.
     */
    fun createChannel(context: Context) {
        fun channel(id: String, name: Int, description: Int, importance: Int) =
            NotificationChannel(id, context.getString(name), importance).apply {
                this.description =
                    context.getString(description)
            }
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                channel(
                    CHANNEL,
                    R.string.core_messaging_channel,
                    R.string.core_messaging_channel_description,
                    NotificationManager.IMPORTANCE_HIGH,
                ),
                channel(
                    CHANNEL_UPDATES,
                    R.string.core_messaging_channel_updates,
                    R.string.core_messaging_channel_updates_description,
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
                channel(
                    CHANNEL_REMINDERS,
                    R.string.core_messaging_reminder_channel,
                    R.string.core_messaging_reminder_channel_description,
                    NotificationManager.IMPORTANCE_HIGH,
                ),
                channel(
                    CHANNEL_OFFERS,
                    R.string.core_messaging_channel_offers,
                    R.string.core_messaging_channel_offers_description,
                    NotificationManager.IMPORTANCE_LOW,
                ),
            ),
        )
    }

    internal fun shortcutId(threadId: Long) = "thread_$threadId"

    internal fun cancel(context: Context, threadId: Long) {
        NotificationManagerCompat.from(context).cancel(TAG_MESSAGE, threadId.toInt())
    }

    /** A deleted conversation: its notifications and its shortcut go too. */
    internal fun forget(context: Context, threadId: Long) {
        cancel(context, threadId)
        NotificationManagerCompat.from(context).cancel(TAG_FAILED, threadId.toInt())
        runCatching { ShortcutManagerCompat.removeLongLivedShortcuts(context, listOf(shortcutId(threadId))) }
    }
}
