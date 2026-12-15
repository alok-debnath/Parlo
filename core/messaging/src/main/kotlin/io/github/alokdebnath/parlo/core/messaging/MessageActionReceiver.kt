package io.github.alokdebnath.parlo.core.messaging

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.util.Log
import android.widget.Toast
import androidx.core.app.RemoteInput
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Reply and Mark as read, from a message notification. */
@AndroidEntryPoint
class MessageActionReceiver : BroadcastReceiver() {
    @Inject internal lateinit var messages: MessagesRepository

    @Inject internal lateinit var sending: MessageSending

    @Inject internal lateinit var notifier: MessageNotifier

    @Inject @ApplicationScope
    internal lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val threadId = intent.getLongExtra(MessagingLaunch.EXTRA_THREAD_ID, -1)
        if (threadId < 0) return
        if (intent.action == ACTION_COPY_CODE) {
            copyCode(context, intent.getStringExtra(EXTRA_CODE) ?: return)
            return
        }
        val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_REPLY)?.toString()?.trim()
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    ACTION_REPLY -> if (!reply.isNullOrEmpty()) {
                        sending.send(threadId, messages.addressesOf(threadId), reply)
                    }

                    ACTION_MARK_READ -> Unit

                    else -> return@launch
                }
                // Either way the conversation has been seen.
                messages.markRead(threadId)
                notifier.cancel(threadId)
            } catch (e: Exception) {
                Log.w(TAG, "Notification action failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    /** Copies a one-time code; marked sensitive, so Android masks it in clipboard previews. */
    private fun copyCode(context: Context, code: String) {
        val clip = ClipData.newPlainText("code", code)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
        // Android 13+ shows its own confirmation; earlier versions get a short one.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(context, context.getString(R.string.core_messaging_code_copied), Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        internal const val ACTION_COPY_CODE = "io.github.alokdebnath.parlo.action.COPY_MESSAGE_CODE"
        internal const val EXTRA_CODE = "code"
        internal const val ACTION_REPLY = "io.github.alokdebnath.parlo.action.REPLY_MESSAGE"
        internal const val ACTION_MARK_READ = "io.github.alokdebnath.parlo.action.MARK_MESSAGES_READ"
        internal const val KEY_REPLY = "reply"
        private const val TAG = "MessageAction"
    }
}
