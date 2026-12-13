package io.github.alokdebnath.parlo.core.recorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.app.ServiceCompat
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.RecorderMode
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Pairs Parlo with wireless debugging through a notification.
 *
 * The pairing code is shown in a Settings dialog that must stay open while it is entered, so
 * Parlo can't ask for it on its own screen. Instead this service posts a notification with a
 * reply field: the user pulls down the shade over the dialog and types the code there.
 */
@AndroidEntryPoint
class PairingService : Service() {
    @Inject lateinit var recorder: RecorderManager

    @Inject lateinit var settings: SettingsRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private var working = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        val code = intent?.let(RemoteInput::getResultsFromIntent)?.getCharSequence(KEY_CODE)?.toString()
        when {
            intent?.action == ACTION_CANCEL -> finish()
            code != null && !working -> pair(code)
            !working -> show(askForCode(problem = null))
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Short services get about three minutes.
        finish()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun pair(code: String) {
        working = true
        show(progress(getString(R.string.core_recorder_pairing)))
        scope.launch {
            if (!recorder.pair(code)) {
                working = false
                show(askForCode(recorder.state.value.problem))
                return@launch
            }
            show(progress(getString(R.string.core_recorder_starting)))
            val keepRunning = settings.recordingSettings.first().mode == RecorderMode.KeepRunning
            val running = recorder.startForSetup(keepRunning)
            working = false
            val problem = recorder.state.value.problem
            if (!running) {
                show(askForCode(problem))
                return@launch
            }
            val text = if (problem == RecorderProblem.UsbDebuggingOff) {
                getString(R.string.core_recorder_ready_usb_off)
            } else {
                getString(R.string.core_recorder_ready_text)
            }
            ServiceCompat.stopForeground(this@PairingService, ServiceCompat.STOP_FOREGROUND_DETACH)
            notifications.notify(
                NOTIFICATION_ID,
                base().setContentTitle(getString(R.string.core_recorder_ready_title))
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .build(),
            )
            stopSelf()
        }
    }

    private fun askForCode(problem: RecorderProblem?): Notification {
        val reply = PendingIntent.getForegroundService(
            this,
            1,
            Intent(this, PairingService::class.java),
            // Mutable, or the typed code never reaches the service.
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        val input = RemoteInput.Builder(KEY_CODE).setLabel(getString(R.string.core_recorder_pair_hint)).build()
        val action = NotificationCompat.Action.Builder(
            R.drawable.ic_recorder_notification,
            getString(R.string.core_recorder_pair_action),
            reply,
        ).addRemoteInput(input).setAllowGeneratedReplies(false).build()
        val title = if (problem == null) R.string.core_recorder_pair_title else R.string.core_recorder_failed_title
        val text = problem?.let { getString(it.message()) } ?: getString(R.string.core_recorder_pair_text)
        return base()
            .setContentTitle(getString(title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .addAction(action)
            .addAction(
                R.drawable.ic_recorder_notification,
                getString(R.string.core_recorder_cancel),
                PendingIntent.getService(
                    this,
                    2,
                    Intent(this, PairingService::class.java).setAction(ACTION_CANCEL),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
    }

    private fun progress(text: String) = base().setContentTitle(text).setProgress(0, 0, true).setOngoing(true).build()

    private fun base() = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_recorder_notification)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setOnlyAlertOnce(true)

    private fun show(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun finish() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createChannel() {
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.core_recorder_channel), NotificationManager.IMPORTANCE_HIGH)
                .apply { setSound(null, null) },
        )
    }

    companion object {
        private const val CHANNEL = "recorder_setup"
        private const val NOTIFICATION_ID = 40
        private const val KEY_CODE = "code"
        private const val ACTION_CANCEL = "cancel"

        /** Shows the "Enter the pairing code" notification. Call while Parlo is on screen. */
        fun start(context: Context) {
            context.startForegroundService(Intent(context, PairingService::class.java))
        }
    }
}

/** The explanation shown for each problem. */
fun RecorderProblem.message(): Int = when (this) {
    RecorderProblem.PairingDialogNotFound -> R.string.core_recorder_problem_dialog
    RecorderProblem.WrongCode -> R.string.core_recorder_problem_code
    RecorderProblem.WirelessDebuggingOff -> R.string.core_recorder_problem_wireless
    RecorderProblem.NotAuthorised -> R.string.core_recorder_problem_auth
    RecorderProblem.DaemonDidNotStart -> R.string.core_recorder_problem_daemon
    RecorderProblem.UsbDebuggingOff -> R.string.core_recorder_problem_usb
    RecorderProblem.RootDenied -> R.string.core_recorder_problem_root_denied
    RecorderProblem.RootTimedOut -> R.string.core_recorder_problem_root_timeout
    RecorderProblem.ShizukuNotRunning -> R.string.core_recorder_problem_shizuku_stopped
    RecorderProblem.ShizukuNoPermission -> R.string.core_recorder_problem_shizuku_permission
    RecorderProblem.ShizukuDeniedForGood -> R.string.core_recorder_problem_shizuku_denied
    RecorderProblem.NeedsComputer -> R.string.core_recorder_problem_computer
}
