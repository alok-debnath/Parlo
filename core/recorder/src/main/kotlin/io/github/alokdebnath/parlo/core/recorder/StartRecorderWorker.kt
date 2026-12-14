package io.github.alokdebnath.parlo.core.recorder

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/**
 * Starts the recorder for the voicemail notice's "Turn on" button, or quietly by itself after a
 * restart, an app update or once Shizuku is up, for the ways that need no tap ([RecorderManager.wantsAutoStart]).
 * Starting can take longer than a broadcast receiver may run, so receivers only queue this work.
 */
internal class StartRecorderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun notifier(): VoicemailStatusNotifier

        fun recorder(): RecorderManager
    }

    private val access get() = EntryPointAccessors.fromApplication(applicationContext, Access::class.java)

    private val quiet get() = inputData.getBoolean(KEY_QUIET, false)

    override suspend fun doWork(): Result {
        if (!quiet) {
            access.notifier().turnOn()
            return Result.success()
        }
        val recorder = access.recorder()
        var result = Result.success()
        if (recorder.wantsAutoStart()) {
            when (recorder.recoverInBackground()) {
                // Wireless debugging needs Wi-Fi: come back when there is some.
                BackgroundRecovery.WaitForWifi -> enqueueWhenOnWifi(applicationContext)

                // WorkManager's growing delay spaces the tries; after a few, wait for the next trigger.
                BackgroundRecovery.Failed -> if (shouldRetryRecovery(runAttemptCount)) result = Result.retry()

                BackgroundRecovery.Done -> Unit
            }
        } else {
            // A daemon left over from before an update hands over to this build's.
            recorder.refresh()
        }
        recorder.syncSecureSettings()
        // Tells the user if voicemail is down (after a restart, or a start that failed).
        access.notifier().checkNow()
        return result
    }

    /** Needed to run expedited on Android 11 and older; the notice doubles as the foreground notification. */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val notifier = access.notifier()
        val notification = if (quiet) notifier.autoStartNotification() else notifier.startingNotification()
        val id = VoicemailStatusNotifier.NOTIFICATION_ID
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notification)
        }
    }

    companion object {
        private const val WORK_NAME = "voicemail_turn_on"
        private const val AUTO_WORK_NAME = "recorder_auto_start"
        private const val WIFI_WORK_NAME = "recorder_auto_start_on_wifi"
        private const val KEY_QUIET = "quiet"
        private const val RETRY_DELAY_SECONDS = 30L

        /** [quiet]: a start nobody asked for just now, which shows nothing unless it fails. */
        fun enqueue(context: Context, quiet: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<StartRecorderWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, RETRY_DELAY_SECONDS, TimeUnit.SECONDS)
                .setInputData(workDataOf(KEY_QUIET to quiet))
                .build()
            val name = if (quiet) AUTO_WORK_NAME else WORK_NAME
            WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, request)
        }

        /** Runs the quiet start once the phone is on Wi-Fi, however long that takes; no polling, no service. */
        private fun enqueueWhenOnWifi(context: Context) {
            val wifi = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            val request = OneTimeWorkRequestBuilder<StartRecorderWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkRequest(wifi, NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, RETRY_DELAY_SECONDS, TimeUnit.SECONDS)
                .setInputData(workDataOf(KEY_QUIET to true))
                .build()
            WorkManager.getInstance(
                context,
            ).enqueueUniqueWork(WIFI_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
