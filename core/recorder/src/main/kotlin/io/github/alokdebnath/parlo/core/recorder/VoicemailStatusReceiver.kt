package io.github.alokdebnath.parlo.core.recorder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Buttons on the "Voicemail is paused" notice, the phone finishing a restart and Parlo being updated, after which the
 * recorder is certainly not running: the ways that start by themselves start it again, the others
 * tell the user if voicemail depends on it.
 */
@AndroidEntryPoint
class VoicemailStatusReceiver : BroadcastReceiver() {
    @Inject lateinit var notifier: VoicemailStatusNotifier

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_DISMISSED -> notifier.onDismissed()

            ACTION_TURN_ON -> StartRecorderWorker.enqueue(context)

            // The work starts the ways that start by themselves, then updates the notice.
            // After an update the running daemon is the old build's; the work has it hand over.
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                StartRecorderWorker.enqueue(context, quiet = true)
        }
    }

    private fun run(block: suspend () -> Unit) {
        val pending = goAsync()
        scope.launch {
            try {
                block()
            } catch (e: Exception) {
                Log.w("VoicemailStatus", "Could not update the voicemail notice", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_TURN_ON = "io.github.alokdebnath.parlo.action.VOICEMAIL_TURN_ON"
        const val ACTION_DISMISSED = "io.github.alokdebnath.parlo.action.VOICEMAIL_NOTICE_DISMISSED"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
