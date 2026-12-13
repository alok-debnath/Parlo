package io.github.alokdebnath.parlo.telecom

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.MainActivity
import io.github.alokdebnath.parlo.R
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.recording.LaunchActions
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Telecom asks the default phone app to show missed calls; without this receiver they would go
 * unnoticed. Shows one notification with Call back and Message for a single missed call, or a
 * count for several.
 */
@AndroidEntryPoint
class MissedCallReceiver : BroadcastReceiver() {
    @Inject lateinit var callerInfo: CallerInfoRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION) return
        val count = intent.getIntExtra(TelecomManager.EXTRA_NOTIFICATION_COUNT, 0)
        val manager = NotificationManagerCompat.from(context)
        if (count <= 0) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        val number = intent.getStringExtra(TelecomManager.EXTRA_NOTIFICATION_PHONE_NUMBER).orEmpty()
        val pending = goAsync()
        scope.launch {
            try {
                val name = if (number.isNotEmpty()) callerInfo.lookup(number).name ?: number else null
                show(context, manager, count, number, name)
            } finally {
                pending.finish()
            }
        }
    }

    private fun show(context: Context, manager: NotificationManagerCompat, count: Int, number: String, name: String?) {
        if (!manager.areNotificationsEnabled()) return
        CallNotifier.createChannels(context)
        val openRecents = PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            Intent(context, MainActivity::class.java).setAction(LaunchActions.SHOW_RECENTS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CallNotifier.CHANNEL_MISSED)
            .setSmallIcon(R.drawable.ic_notification_missed_call)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setAutoCancel(true)
            .setContentIntent(openRecents)
        if (count == 1 && number.isNotEmpty()) {
            builder.setContentTitle(context.getString(R.string.notification_missed_call))
                .setContentText(name ?: number)
                .addAction(
                    R.drawable.ic_notification_call,
                    context.getString(R.string.notification_call_back),
                    PendingIntent.getActivity(
                        context,
                        REQUEST_CALL_BACK,
                        Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)).setPackage(context.packageName),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
                .addAction(
                    R.drawable.ic_notification_message,
                    context.getString(R.string.notification_message),
                    PendingIntent.getActivity(
                        context,
                        REQUEST_MESSAGE,
                        Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
        } else {
            builder.setContentTitle(
                context.resources.getQuantityString(R.plurals.notification_missed_calls, count, count),
            )
        }
        @Suppress("MissingPermission") // areNotificationsEnabled() covers the permission.
        manager.notify(NOTIFICATION_ID, builder.build())
    }

    private companion object {
        const val NOTIFICATION_ID = 2
        const val REQUEST_OPEN = 10
        const val REQUEST_CALL_BACK = 11
        const val REQUEST_MESSAGE = 12
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
