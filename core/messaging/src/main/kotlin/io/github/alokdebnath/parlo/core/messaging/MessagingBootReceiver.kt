package io.github.alokdebnath.parlo.core.messaging

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** After a restart or an update, alarms are gone: [MessagingMaintenance] sets scheduled messages' alarms again. */
@AndroidEntryPoint
class MessagingBootReceiver : BroadcastReceiver() {
    @Inject internal lateinit var maintenance: MessagingMaintenance

    @Inject @ApplicationScope
    internal lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        // Only the system sends these; anything else is ignored.
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        scope.launch {
            try {
                maintenance.run()
            } finally {
                pending.finish()
            }
        }
    }
}
