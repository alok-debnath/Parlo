package io.github.alokdebnath.parlo.core.messaging

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** A scheduled message's alarm went off. Not exported: only Parlo's own alarms reach it. */
@AndroidEntryPoint
class ScheduledSendReceiver : BroadcastReceiver() {
    @Inject internal lateinit var scheduler: MessageScheduler

    @Inject @ApplicationScope
    internal lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                if (intent.action == ACTION_SEND) {
                    intent.getLongExtra(EXTRA_ID, -1).takeIf { it >= 0 }?.let { scheduler.sendNow(it) }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        internal const val ACTION_SEND = "io.github.alokdebnath.parlo.action.SEND_SCHEDULED_MESSAGE"
        internal const val EXTRA_ID = "id"
    }
}
