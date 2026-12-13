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
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Starts the recorder for the voicemail notice's "Turn on" button. Starting can take longer than a
 * broadcast receiver may run, so the receiver only queues this expedited work.
 */
internal class StartRecorderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun notifier(): VoicemailStatusNotifier
    }

    private val notifier get() = EntryPointAccessors.fromApplication(applicationContext, Access::class.java).notifier()

    override suspend fun doWork(): Result {
        notifier.turnOn()
        return Result.success()
    }

    /** Needed to run expedited on Android 11 and older; the notice doubles as the foreground notification. */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val notification = notifier.startingNotification()
        val id = VoicemailStatusNotifier.NOTIFICATION_ID
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notification)
        }
    }

    companion object {
        private const val WORK_NAME = "voicemail_turn_on"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<StartRecorderWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
