package io.github.alokdebnath.parlo.core.recorder

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.RecorderMode
import kotlinx.coroutines.flow.first

/**
 * Starts the recorder for the voicemail notice's "Turn on" button, or quietly by itself after a
 * restart or once Shizuku is up, for the ways that need no tap ([RecorderManager.wantsAutoStart]).
 * Starting can take longer than a broadcast receiver may run, so receivers only queue this work.
 */
internal class StartRecorderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun notifier(): VoicemailStatusNotifier

        fun recorder(): RecorderManager

        fun settings(): SettingsRepository
    }

    private val access get() = EntryPointAccessors.fromApplication(applicationContext, Access::class.java)

    private val quiet get() = inputData.getBoolean(KEY_QUIET, false)

    override suspend fun doWork(): Result {
        if (!quiet) {
            access.notifier().turnOn()
            return Result.success()
        }
        val recorder = access.recorder()
        if (recorder.wantsAutoStart()) {
            val keepRunning = access.settings().recordingSettings.first().mode == RecorderMode.KeepRunning
            recorder.ensureRunning(keepRunning)
        }
        // Tells the user if voicemail is down (after a restart, or a start that failed).
        access.notifier().checkNow()
        return Result.success()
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
        private const val KEY_QUIET = "quiet"

        /** [quiet]: a start nobody asked for just now, which shows nothing unless it fails. */
        fun enqueue(context: Context, quiet: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<StartRecorderWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setInputData(workDataOf(KEY_QUIET to quiet))
                .build()
            val name = if (quiet) AUTO_WORK_NAME else WORK_NAME
            WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, request)
        }
    }
}
