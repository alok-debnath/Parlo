package io.github.alokdebnath.parlo.core.recorder

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.RecorderMode
import io.github.alokdebnath.parlo.core.model.isLive
import io.github.alokdebnath.parlo.core.telecom.CallController
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Warns when the call assistant is on but its recorder is not running, because then unanswered
 * calls fall through to the carrier's voicemail. The recorder dies with a reboot, or when
 * wireless debugging ends it, and nothing else tells the user.
 *
 * There is no polling and no service. The check runs when [start] is called (the app comes up),
 * when the assistant is switched on or off, when a call starts ringing, when the recorder
 * reports a new state, and after a reboot ([BootReceiver]). The notice is quiet, stays until the
 * recorder runs again, and once swiped away stays away until then.
 */
@Singleton
class VoicemailStatusNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val recorder: RecorderManager,
    private val settings: SettingsRepository,
    private val calls: CallController,
) {
    private val started = AtomicBoolean(false)

    @Volatile private var dismissed = false

    /** Starts watching in [scope]; later calls do nothing. */
    fun start(scope: CoroutineScope) {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            combine(
                settings.callAssistantSettings.map { it.enabled }.distinctUntilChanged(),
                calls.state.map { state -> state.calls.any { it.state == CallState.Ringing && it.isLive } }
                    .distinctUntilChanged(),
                recorder.state.map { it.availability }.distinctUntilChanged(),
            ) { enabled, ringing, availability -> Triple(enabled, ringing, availability) }
                .collect { (enabled, ringing, availability) ->
                    try {
                        evaluate(enabled, ringing, availability)
                    } catch (e: Exception) {
                        Log.w(TAG, "Could not update the voicemail notice", e)
                    }
                }
        }
    }

    /** Checks once, for a caller that has no scope of its own to [start] in. */
    suspend fun checkNow() {
        val enabled = settings.callAssistantSettings.first().enabled
        evaluate(enabled, ringing = false, recorder.state.value.availability)
    }

    /** The notice's "Turn on" button. If the recorder cannot start, the notice says to open its settings. */
    suspend fun turnOn() {
        post(context.getString(R.string.core_recorder_paused_starting), actions = false)
        val keepRunning = settings.recordingSettings.first().mode == RecorderMode.KeepRunning
        val started = withTimeoutOrNull(START_TIMEOUT_MILLIS) { recorder.ensureRunning(keepRunning) } == true
        if (started) {
            cancel()
        } else {
            post(context.getString(R.string.core_recorder_paused_failed), actions = true)
        }
    }

    /** The user swiped the notice away; leave them alone until the recorder has run again. */
    fun onDismissed() {
        dismissed = true
    }

    private suspend fun evaluate(enabled: Boolean, ringing: Boolean, availability: RecorderAvailability) {
        if (!enabled || availability == RecorderAvailability.Starting) {
            if (!enabled) clear()
            return
        }
        if (recorder.refresh()) {
            clear()
            return
        }
        if (ringing) Log.w(TAG, "A call is ringing and the recorder is not running; the carrier will answer it")
        if (!dismissed) post(pausedText(), actions = true)
    }

    /** What happens to a call nobody answers while the recorder is stopped. */
    private fun pausedText(): String = context.getString(
        if (recorder.carrierBackupOff.value) {
            R.string.core_recorder_paused_text_no_backup
        } else {
            R.string.core_recorder_paused_text
        },
    )

    private fun clear() {
        dismissed = false
        cancel()
    }

    private fun cancel() {
        NotificationManagerCompat.from(context).cancel(TAG, NOTIFICATION_ID)
    }

    /** Shown while the recorder starts by itself, on Android 11 and older where the work needs one. */
    internal fun autoStartNotification(): Notification {
        ensureChannel()
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_recorder_notification)
            .setContentTitle(context.getString(R.string.core_recorder_auto_starting))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .build()
    }

    /** The "Starting…" notice, shown by the work that starts the recorder while it runs. */
    internal fun startingNotification(): Notification =
        buildNotice(context.getString(R.string.core_recorder_paused_starting), actions = false)

    private fun post(text: String, actions: Boolean) {
        if (!canNotify()) return
        try {
            NotificationManagerCompat.from(context).notify(TAG, NOTIFICATION_ID, buildNotice(text, actions))
        } catch (_: SecurityException) {
            // Notifications were switched off between the check and the post.
        }
    }

    private fun buildNotice(text: String, actions: Boolean): Notification {
        ensureChannel()
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_recorder_notification)
            .setContentTitle(context.getString(R.string.core_recorder_paused_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setContentIntent(openRecorderSettings())
            .setDeleteIntent(broadcast(VoicemailStatusReceiver.ACTION_DISMISSED, REQUEST_DISMISS))
        if (actions) {
            builder.addAction(
                0,
                context.getString(R.string.core_recorder_paused_turn_on),
                broadcast(VoicemailStatusReceiver.ACTION_TURN_ON, REQUEST_TURN_ON),
            )
        }
        return builder.build()
    }

    private fun canNotify(): Boolean {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun broadcast(action: String, requestCode: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(context, VoicemailStatusReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Opens the app on the recorder's settings, where pairing and starting are. */
    private fun openRecorderSettings(): PendingIntent {
        // Named explicitly: a launcher alias may be disabled by the icon picker.
        val launch = Intent().setComponent(ComponentName(context.packageName, MAIN_ACTIVITY))
        launch.setAction(ACTION_SHOW_RECORDER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            0,
            launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private val channelCreated = AtomicBoolean(false)

    private fun ensureChannel() {
        if (!channelCreated.compareAndSet(false, true)) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.core_recorder_voicemail_status_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    companion object {
        const val CHANNEL = "voicemail_status"
        private const val TAG = "voicemail_status"
        internal const val NOTIFICATION_ID = 1
        private const val REQUEST_DISMISS = 1
        private const val REQUEST_TURN_ON = 2
        private const val START_TIMEOUT_MILLIS = 60_000L

        /** The action MainActivity opens the recorder's settings for. */
        const val ACTION_SHOW_RECORDER_SETTINGS = "io.github.alokdebnath.parlo.action.SHOW_RECORDER_SETTINGS"
    }
}
