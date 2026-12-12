package io.github.alokdebnath.parlo.core.recorder

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.repository.VoiceMessagesRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The "Mark as heard" button on a voice message notification. */
@AndroidEntryPoint
class VoiceMessageActionReceiver : BroadcastReceiver() {
    @Inject lateinit var messages: VoiceMessagesRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CALL_BACK) {
            callBack(context, intent)
            return
        }
        if (intent.action != ACTION_MARK_HEARD) return
        val id = intent.getLongExtra(EXTRA_MESSAGE_ID, -1)
        if (id < 0) return
        val pending = goAsync()
        scope.launch {
            try {
                messages.markHeard(id)
            } catch (e: Exception) {
                Log.w("VoiceMessageAction", "Could not mark the message as heard", e)
            } finally {
                try {
                    context.getSystemService(NotificationManager::class.java)
                        ?.cancel("voice_message", intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0))
                } catch (e: Exception) {
                    Log.w("VoiceMessageAction", "Could not dismiss the notification", e)
                }
                pending.finish()
            }
        }
    }

    /** Places the call through Telecom (a receiver may not start an activity) and clears the notification. */
    private fun callBack(context: Context, intent: Intent) {
        val number = intent.getStringExtra(EXTRA_NUMBER)?.takeIf { it.isNotBlank() } ?: return
        try {
            context.getSystemService(NotificationManager::class.java)
                ?.cancel("voice_message", intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0))
            context.getSystemService(TelecomManager::class.java)
                ?.placeCall(Uri.fromParts("tel", number, null), Bundle())
        } catch (e: SecurityException) {
            Log.w("VoiceMessageAction", "Not allowed to place the call", e)
        } catch (e: Exception) {
            Log.w("VoiceMessageAction", "Could not place the call", e)
        }
    }

    companion object {
        const val ACTION_CALL_BACK = "io.github.alokdebnath.parlo.action.CALL_BACK_VOICE_MESSAGE"
        const val EXTRA_NUMBER = "number"

        const val ACTION_MARK_HEARD = "io.github.alokdebnath.parlo.action.MARK_VOICE_MESSAGE_HEARD"
        const val EXTRA_MESSAGE_ID = "message_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
