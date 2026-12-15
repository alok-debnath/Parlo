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

    /** Named explicitly: a launcher alias may be disabled by the icon picker. */
    private const val MAIN_ACTIVITY = "io.github.alokdebnath.parlo.MainActivity"

    fun conversation(context: Context, threadId: Long): Intent = Intent(ACTION_SHOW_CONVERSATION)
        .setComponent(ComponentName(context.packageName, MAIN_ACTIVITY))
        .putExtra(EXTRA_THREAD_ID, threadId)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
}
