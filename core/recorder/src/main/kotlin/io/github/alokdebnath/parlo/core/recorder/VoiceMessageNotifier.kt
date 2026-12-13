package io.github.alokdebnath.parlo.core.recorder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.repository.VoiceMessagesRepository
import io.github.alokdebnath.parlo.core.recording.AssistanceResult
import io.github.alokdebnath.parlo.core.recording.LaunchActions
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration

/**
 * Tells the user what the call assistant did with a call: a new voice message, or a missed call it
 * answered where the caller left nothing.
 */
@Singleton
class VoiceMessageNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val messages: VoiceMessagesRepository,
    private val callerInfo: CallerInfoRepository,
) {
    suspend fun notify(result: AssistanceResult) {
        if (!canNotify()) return
        val message = result.messageId?.let { messages.get(it) }
        val number = message?.phoneNumber ?: result.number
        val name = message?.contactName ?: callerInfo.lookup(number).name
        val caller = name ?: number.ifBlank { context.getString(R.string.core_recorder_unknown_caller) }
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_recorder_notification)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_recorder_notification)
                    .setContentTitle(context.getString(R.string.core_recorder_public_title))
                    .build(),
            )
            .setContentIntent(openRecents(result.callId.hashCode()))
        val id: Int
        if (message != null) {
            id = notificationId(message.id)
            val text = context.getString(R.string.core_recorder_message_text, formatDuration(message.duration))
            builder.setContentTitle(context.getString(R.string.core_recorder_message_title, caller))
                .setContentText(text)
            if (number.isNotBlank()) {
                builder.addAction(
                    0,
                    context.getString(R.string.core_recorder_call_back),
                    PendingIntent.getBroadcast(
                        context,
                        id + 1,
                        Intent(context, VoiceMessageActionReceiver::class.java)
                            .setAction(VoiceMessageActionReceiver.ACTION_CALL_BACK)
                            .putExtra(VoiceMessageActionReceiver.EXTRA_NUMBER, number)
                            .putExtra(VoiceMessageActionReceiver.EXTRA_NOTIFICATION_ID, id),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
            }
            builder.addAction(
                0,
                context.getString(R.string.core_recorder_mark_heard),
                PendingIntent.getBroadcast(
                    context,
                    id,
                    Intent(context, VoiceMessageActionReceiver::class.java)
                        .setAction(VoiceMessageActionReceiver.ACTION_MARK_HEARD)
                        .putExtra(VoiceMessageActionReceiver.EXTRA_MESSAGE_ID, message.id)
                        .putExtra(VoiceMessageActionReceiver.EXTRA_NOTIFICATION_ID, id),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        } else {
            id = notificationId(result.callId.hashCode().toLong())
            builder.setContentTitle(context.getString(R.string.core_recorder_missed_title, caller))
                .setContentText(
                    result.problem?.let {
                        context.getString(R.string.core_recorder_missed_problem, context.getString(it.message()))
                    }
                        ?: context.getString(R.string.core_recorder_missed_text),
                )
        }
        ensureChannel()
        try {
            NotificationManagerCompat.from(context).notify(TAG, id, builder.build())
        } catch (_: SecurityException) {
            // Notifications were switched off between the check and the post.
        }
    }

    private fun canNotify(): Boolean {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Opens the app on Recents, where voice messages are listed. */
    private fun openRecents(requestCode: Int): PendingIntent {
        // Named explicitly: a launcher alias may be disabled by the icon picker.
        val launch = Intent().setComponent(ComponentName(context.packageName, MAIN_ACTIVITY))
        launch.setAction(
            LaunchActions.SHOW_RECENTS,
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            requestCode,
            launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private val channelCreated = AtomicBoolean(false)

    private fun ensureChannel() {
        if (!channelCreated.compareAndSet(false, true)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.core_recorder_voice_messages_channel),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
    }

    private fun notificationId(key: Long) = (key xor (key ushr 32)).toInt()

    companion object {
        const val CHANNEL = "voice_messages"
        private const val TAG = "voice_message"

        /** "1:05" style length for a notification. */
        internal fun formatDuration(duration: Duration): String {
            val seconds = duration.inWholeSeconds.coerceAtLeast(0)
            return "%d:%02d".format(seconds / 60, seconds % 60)
        }
    }
}
