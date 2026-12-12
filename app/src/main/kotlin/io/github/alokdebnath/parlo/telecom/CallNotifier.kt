package io.github.alokdebnath.parlo.telecom

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.R
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.telecom.CallsState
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
class CallNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val callerInfo: CallerInfoRepository,
) {
    private val manager = NotificationManagerCompat.from(context)

    init {
        createChannels(context)
    }

    private var postedChannel: String? = null

    /**
     * Shows the notification for the most relevant call, or removes it when there is none.
     *
     * While [screenVisible], a ringing call is posted on the quiet channel so it does not pop up
     * over the call screen that already shows it.
     */
    suspend fun update(calls: CallsState, screenVisible: Boolean) {
        val call = calls.incoming ?: calls.foreground ?: calls.held
        if (call == null) {
            cancel()
            return
        }
        if (!manager.areNotificationsEnabled()) return
        val name = displayName(call)
        val ringing = call.state == CallState.Ringing
        val channel = if (ringing && !screenVisible) CHANNEL_INCOMING else CHANNEL_ONGOING
        val notification = if (ringing) incoming(call, name, channel) else ongoing(call, name)
        // A notification keeps its channel's importance until it is removed, so cancel on a switch.
        if (postedChannel != null && postedChannel != channel) manager.cancel(NOTIFICATION_ID)
        // A rejected notification must never take the call service down with it.
        @Suppress("MissingPermission") // areNotificationsEnabled() covers the permission.
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
            .onSuccess { postedChannel = channel }
            .onFailure { Log.w(TAG, "Call notification rejected", it) }
    }

    fun cancel() {
        manager.cancel(NOTIFICATION_ID)
        postedChannel = null
    }

    private suspend fun displayName(call: OngoingCall): String = when {
        call.isConference -> context.getString(R.string.notification_conference)

        else -> callerInfo.lookup(call.number).name
            ?: call.number.ifEmpty { context.getString(R.string.notification_unknown_number) }
    }

    private fun incoming(call: OngoingCall, name: String, channel: String) = NotificationCompat
        .Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification_call)
        .setContentTitle(name)
        .setContentText(context.getString(R.string.notification_incoming_call))
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setPriority(
            if (channel == CHANNEL_INCOMING) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_DEFAULT,
        )
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        // CallStyle requires a full-screen intent. On the quiet channel Android does not launch it.
        .setFullScreenIntent(openCallScreen(requestCode = 1), true)
        .setContentIntent(openCallScreen(requestCode = 1))
        .setStyle(
            NotificationCompat.CallStyle.forIncomingCall(
                Person.Builder().setName(name).setImportant(true).build(),
                action(CallActionReceiver.ACTION_DECLINE, call, requestCode = 2),
                openCallScreen(requestCode = 3, answerCallId = call.id),
            ),
        )
        .build()

    private fun ongoing(call: OngoingCall, name: String) = NotificationCompat.Builder(context, CHANNEL_ONGOING)
        .setSmallIcon(R.drawable.ic_notification_call)
        .setContentTitle(name)
        .setContentText(context.getString(call.state.notificationText()))
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setUsesChronometer(call.state == CallState.Active)
        .apply { call.connectedAtMillis?.let(::setWhen) }
        .setContentIntent(openCallScreen(requestCode = 1))
        .addAction(
            R.drawable.ic_notification_call_end,
            context.getString(R.string.notification_hang_up),
            action(CallActionReceiver.ACTION_HANG_UP, call, requestCode = 4),
        )
        .build()

    private fun openCallScreen(requestCode: Int, answerCallId: String? = null): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            InCallActivity.intent(context, answerCallId),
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

    private fun CallState.notificationText(): Int = when (this) {
        CallState.Dialing, CallState.Connecting, CallState.SelectingAccount -> R.string.notification_dialing
        CallState.Holding -> R.string.notification_on_hold
        else -> R.string.notification_ongoing_call
    }

    companion object {
        private const val NOTIFICATION_ID = 1
        private const val TAG = "CallNotifier"
        private const val CHANNEL_INCOMING = "incoming_calls"
        private const val CHANNEL_ONGOING = "ongoing_calls"
        const val CHANNEL_MISSED = "missed_calls"

        fun createChannels(context: Context) {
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
            val missed = NotificationChannel(
                CHANNEL_MISSED,
                context.getString(R.string.notification_channel_missed),
                NotificationManager.IMPORTANCE_DEFAULT,
            )
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannels(listOf(incoming, ongoing, missed))
        }
    }
}
