package io.github.alokdebnath.parlo.core.messaging

import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** How notifications and shortcuts open the app on a conversation. */
object MessagingLaunch {
    /** Opens the Messages tab. */
    const val ACTION_SHOW_MESSAGES = "io.github.alokdebnath.parlo.action.SHOW_MESSAGES"

    /** Opens one conversation; [EXTRA_THREAD_ID] says which. */
    const val ACTION_SHOW_CONVERSATION = "io.github.alokdebnath.parlo.action.SHOW_CONVERSATION"
    const val EXTRA_THREAD_ID = "thread_id"

    /** Hands over to the app the messages are in: Parlo itself, or Messages on its own. */
    private const val ENTRY_ACTIVITY = "io.github.alokdebnath.parlo.MessagesEntryActivity"

    fun conversation(context: Context, threadId: Long): Intent = Intent(ACTION_SHOW_CONVERSATION)
        .setComponent(ComponentName(context.packageName, ENTRY_ACTIVITY))
        .putExtra(EXTRA_THREAD_ID, threadId)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
}
