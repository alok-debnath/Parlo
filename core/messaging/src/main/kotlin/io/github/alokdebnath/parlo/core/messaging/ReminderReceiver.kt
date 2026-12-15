package io.github.alokdebnath.parlo.core.messaging

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** A reminder's alarm. Not exported: only Parlo's own alarms reach it. */
@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject internal lateinit var reminders: MessageReminders

    @Inject @ApplicationScope
    internal lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REMIND) return
        val id = intent.getLongExtra(EXTRA_ID, -1).takeIf { it >= 0 } ?: return
        val pending = goAsync()
        scope.launch {
            try {
                reminders.fire(id)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        internal const val ACTION_REMIND = "io.github.alokdebnath.parlo.action.MESSAGE_REMINDER"
        internal const val EXTRA_ID = "id"
    }
}
