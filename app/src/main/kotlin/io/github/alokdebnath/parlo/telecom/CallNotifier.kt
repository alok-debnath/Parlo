package io.github.alokdebnath.parlo.telecom

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.R
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.feature.incall.InCallActivity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Posts the call notifications: an incoming-call notification that opens full screen over the
 * lock screen, and an ongoing-call notification while a call is up.
 *
 * Telecom plays the ringtone and vibration itself (Parlo does not declare
 * `IN_CALL_SERVICE_RINGING`), so the incoming channel is silent.
 */
@Singleton
class CallNotifier @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    init {
        createChannels()
    }

    /** Shows the notification for the most relevant call, or removes it when there is none. */
    fun update(calls: List<OngoingCall>) {
        val call = calls.firstOrNull { it.state == CallState.Ringing } ?: calls.lastOrNull()
        if (call == null || call.state == CallState.Disconnected) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        if (!canPost()) return
        val notification = if (call.state == CallState.Ringing) incoming(call) else ongoing(call)
        @Suppress("MissingPermission") // canPost() covers the permission.
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun incoming(call: OngoingCall) = NotificationCompat.Builder(context, CHANNEL_INCOMING)
        .setSmallIcon(R.drawable.ic_notification_call)
        .setContentTitle(call.displayName())
        .setContentText(context.getString(R.string.notification_incoming_call))
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setOngoing(true)
        .setFullScreenIntent(openCallScreen(answer = false, requestCode = 1), true)
        .setContentIntent(openCallScreen(answer = false, requestCode = 1))
        .setStyle(
            NotificationCompat.CallStyle.forIncomingCall(
                person(call),
                action(CallActionReceiver.ACTION_DECLINE, call, requestCode = 2),
                openCallScreen(answer = true, requestCode = 3, callId = call.id),
            ),
        )
        .build()

    private fun ongoing(call: OngoingCall) = NotificationCompat.Builder(context, CHANNEL_ONGOING)
        .setSmallIcon(R.drawable.ic_notification_call)
        .setContentTitle(call.displayName())
        .setContentText(context.getString(call.state.notificationText()))
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setUsesChronometer(call.state == CallState.Active)
        .setContentIntent(openCallScreen(answer = false, requestCode = 1))
        .addAction(
            R.drawable.ic_notification_call_end,
            context.getString(R.string.notification_hang_up),
            action(CallActionReceiver.ACTION_HANG_UP, call, requestCode = 4),
        )
        .build()

    private fun openCallScreen(answer: Boolean, requestCode: Int, callId: String? = null): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            InCallActivity.intent(context, answerCallId = if (answer) callId else null),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun action(action: String, call: OngoingCall, requestCode: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(context, CallActionReceiver::class.java)
            .setAction(action)
            .putExtra(CallActionReceiver.EXTRA_CALL_ID, call.id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun person(call: OngoingCall) = Person.Builder()
        .setName(call.displayName())
        .setImportant(true)
        .build()

    private fun OngoingCall.displayName(): String =
        number.ifEmpty { context.getString(R.string.notification_unknown_number) }

    /** False when the user turned notifications off, or denied the permission on Android 13+. */
    private fun canPost(): Boolean = manager.areNotificationsEnabled()

    private fun createChannels() {
        val incoming = NotificationChannel(
            CHANNEL_INCOMING,
            context.getString(R.string.notification_channel_incoming),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            // Telecom already rings and vibrates.
            setSound(null, null)
            enableVibration(false)
        }
        val ongoing = NotificationChannel(
            CHANNEL_ONGOING,
            context.getString(R.string.notification_channel_ongoing),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            setSound(null, null)
            enableVibration(false)
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannels(listOf(incoming, ongoing))
    }

    private fun CallState.notificationText(): Int = when (this) {
        CallState.Dialing, CallState.Connecting -> R.string.notification_dialing
        CallState.Holding -> R.string.notification_on_hold
        else -> R.string.notification_ongoing_call
    }

    private companion object {
        const val NOTIFICATION_ID = 1
        const val CHANNEL_INCOMING = "incoming_calls"
        const val CHANNEL_ONGOING = "ongoing_calls"
    }
}
