package io.github.alokdebnath.parlo.core.messaging

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import javax.inject.Inject
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * "Remind in 1 hr" on a message notification: clears the notification, leaves the messages unread,
 * and sets a reminder an hour on. Not exported: only Parlo's own PendingIntents reach it.
 */
@AndroidEntryPoint
class RemindLaterReceiver : BroadcastReceiver() {
    @Inject internal lateinit var reminders: MessageReminders

    @Inject @ApplicationScope
    internal lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REMIND_LATER) return
        val threadId = intent.getLongExtra(MessagingLaunch.EXTRA_THREAD_ID, -1).takeIf { it >= 0 } ?: return
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val detail = intent.getStringExtra(EXTRA_DETAIL).orEmpty()
        val appContext = context.applicationContext
        val pending = goAsync()
        scope.launch {
            try {
                reminders.add(threadId, title, detail, System.currentTimeMillis() + 1.hours.inWholeMilliseconds)
                MessageNotifications.cancel(appContext, threadId)
            } catch (e: Exception) {
                Log.w(TAG, "Could not set the reminder", e)
            } finally {
                pending.finish()
            }
        }
    }

    internal companion object {
        const val ACTION_REMIND_LATER = "io.github.alokdebnath.parlo.action.REMIND_MESSAGE_LATER"
        const val EXTRA_TITLE = "title"
        const val EXTRA_DETAIL = "detail"

        /** A reminder keeps a snippet, not a whole long message. */
        const val MAX_DETAIL = 200
        private const val TAG = "RemindLater"
    }
}
